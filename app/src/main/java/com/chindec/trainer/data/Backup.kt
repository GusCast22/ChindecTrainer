package com.chindec.trainer.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chindec.trainer.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Every row of the database. */
data class BackupData(
    val profiles: List<ProfileEntity>,
    val grips: List<GripEntity>,
    val routines: List<RoutineEntity>,
    val steps: List<RoutineStepEntity>,
    val sessions: List<SessionEntity>,
    val pulls: List<PullEntity>,
)

@Dao
abstract class BackupDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    abstract suspend fun profiles(): List<ProfileEntity>

    @Query("SELECT * FROM grips ORDER BY id")
    abstract suspend fun grips(): List<GripEntity>

    @Query("SELECT * FROM routines ORDER BY id")
    abstract suspend fun routines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_steps ORDER BY id")
    abstract suspend fun steps(): List<RoutineStepEntity>

    @Query("SELECT * FROM sessions ORDER BY id")
    abstract suspend fun sessions(): List<SessionEntity>

    @Query("SELECT * FROM pulls ORDER BY id")
    abstract suspend fun pulls(): List<PullEntity>

    @Insert
    abstract suspend fun insertProfiles(rows: List<ProfileEntity>)

    @Insert
    abstract suspend fun insertGrips(rows: List<GripEntity>)

    @Insert
    abstract suspend fun insertRoutines(rows: List<RoutineEntity>)

    @Insert
    abstract suspend fun insertSteps(rows: List<RoutineStepEntity>)

    @Insert
    abstract suspend fun insertSessions(rows: List<SessionEntity>)

    @Insert
    abstract suspend fun insertPulls(rows: List<PullEntity>)

    @Query("DELETE FROM pulls")
    abstract suspend fun clearPulls()

    @Query("DELETE FROM sessions")
    abstract suspend fun clearSessions()

    @Query("DELETE FROM routine_steps")
    abstract suspend fun clearSteps()

    @Query("DELETE FROM routines")
    abstract suspend fun clearRoutines()

    @Query("DELETE FROM grips")
    abstract suspend fun clearGrips()

    @Query("DELETE FROM profiles")
    abstract suspend fun clearProfiles()

    /** A consistent copy of every row. */
    @Transaction
    open suspend fun snapshot(): BackupData = BackupData(profiles(), grips(), routines(), steps(), sessions(), pulls())

    /** Replaces every row with [data] in one transaction (children deleted first, parents inserted first). */
    @Transaction
    open suspend fun replaceAll(data: BackupData) {
        clearPulls()
        clearSessions()
        clearSteps()
        clearRoutines()
        clearGrips()
        clearProfiles()
        insertProfiles(data.profiles)
        insertGrips(data.grips)
        insertRoutines(data.routines)
        insertSteps(data.steps)
        insertSessions(data.sessions)
        insertPulls(data.pulls)
    }
}

/** What a backup holds, shown before restoring it. */
data class BackupInfo(
    /** When it was made; null for a plain copy of the database. */
    val createdAt: Long?,
    /** Version of the app that made it; null for a plain copy of the database. */
    val appVersion: String?,
    val profileNames: List<String>,
    val sessions: Int,
    val pulls: Int,
    val customRoutines: Int,
)

/** A backup file that was read and checked, ready for [BackupManager.restore]. */
class LoadedBackup internal constructor(
    val info: BackupInfo,
    internal val data: BackupData,
    internal val settings: Map<String, Any>,
)

class BackupException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** Not a backup of this app, or a damaged one. */
        NOT_A_BACKUP,

        /** Made by a newer version of the app: update first. */
        NEWER_VERSION,

        /** The file could not be read (e.g. a cloud file that failed to download). */
        READ_FAILED,
    }
}

/**
 * A backup is a copy of the database (same tables, version and migrations as the app's own) plus
 * the settings and a few details in two extra tables. A later app version restores an older
 * backup by migrating it exactly like an installed database.
 *
 * Restoring is two steps: [read] checks a file and loads it, without touching this phone's data;
 * [restore] then replaces every user, grip, routine, session and setting with it.
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val repo: TrainingRepository,
) {
    private val lock = Mutex()

    /** Writes a backup of all data and settings to the stream [target] opens (and closes it). */
    suspend fun write(target: () -> OutputStream?): BackupInfo = lock.withLock {
        withContext(Dispatchers.IO) {
            context.deleteDatabase(EXPORT_NAME)
            try {
                val data = db.backupDao().snapshot()
                val values = settings.exportRaw()
                val createdAt = System.currentTimeMillis()
                val copy = openCopy(EXPORT_NAME)
                try {
                    copy.backupDao().replaceAll(data)
                    writeDetails(copy.openHelper.writableDatabase, createdAt, values)
                } finally {
                    // Rollback journal: once closed, everything is in the one file.
                    copy.close()
                }
                val out = target() ?: throw IOException("no output stream")
                out.use { o -> context.getDatabasePath(EXPORT_NAME).inputStream().use { it.copyTo(o) } }
                settings.update { it.copy(lastBackupAt = createdAt) }
                info(data, createdAt, BuildConfig.VERSION_NAME)
            } finally {
                context.deleteDatabase(EXPORT_NAME)
            }
        }
    }

    /**
     * Reads and checks the backup in the stream [source] opens. Nothing on this phone changes.
     * @throws BackupException when the file is not a backup this version can restore.
     */
    suspend fun read(source: () -> InputStream?): LoadedBackup = lock.withLock {
        withContext(Dispatchers.IO) {
            context.deleteDatabase(RESTORE_NAME)
            val file = context.getDatabasePath(RESTORE_NAME)
            try {
                try {
                    file.parentFile?.mkdirs()
                    val input = source() ?: throw IOException("no input stream")
                    input.use { i -> file.outputStream().use { i.copyTo(it) } }
                } catch (e: IOException) {
                    throw BackupException(BackupException.Reason.READ_FAILED, e)
                } catch (e: SecurityException) {
                    throw BackupException(BackupException.Reason.READ_FAILED, e)
                }
                checkFile(file)
                // Room checks the tables and migrates an older backup.
                val copy = openCopy(RESTORE_NAME)
                try {
                    val data = copy.backupDao().snapshot()
                    if (data.profiles.isEmpty()) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
                    val sql = copy.openHelper.writableDatabase
                    val details = readDetails(sql)
                    LoadedBackup(info(data, details[KEY_CREATED]?.toLongOrNull(), details[KEY_APP_VERSION]), data, readSettings(sql))
                } finally {
                    copy.close()
                }
            } catch (e: BackupException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Room refuses databases that are not ours (other columns, damaged file…).
                throw BackupException(BackupException.Reason.NOT_A_BACKUP, e)
            } finally {
                context.deleteDatabase(RESTORE_NAME)
            }
        }
    }

    /** Replaces all data and settings on this phone with [backup]. */
    suspend fun restore(backup: LoadedBackup) {
        lock.withLock {
            withContext(Dispatchers.IO) {
                db.backupDao().replaceAll(backup.data)
                if (backup.settings.isNotEmpty()) settings.importRaw(backup.settings)
                backup.info.createdAt?.let { at -> settings.update { it.copy(lastBackupAt = at) } }
                // An older backup may predate the current built-in grips and routines.
                repo.syncPresets()
            }
        }
    }

    private fun openCopy(name: String): AppDatabase = AppDatabase.build(context, name, RoomDatabase.JournalMode.TRUNCATE)

    /** An SQLite file with this app's tables, from this version of the app or an older one. */
    private fun checkFile(file: File) {
        val header = ByteArray(SQLITE_HEADER.size)
        val read = file.inputStream().use { it.read(header) }
        if (read != header.size || !header.contentEquals(SQLITE_HEADER)) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            val tables = sqlite.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                buildSet<String> { while (c.moveToNext()) add(c.getString(0)) }
            }
            if (!tables.containsAll(REQUIRED_TABLES) || sqlite.version < 1) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
            if (sqlite.version > db.openHelper.readableDatabase.version) throw BackupException(BackupException.Reason.NEWER_VERSION)
        } finally {
            sqlite.close()
        }
    }

    private fun writeDetails(sql: SupportSQLiteDatabase, createdAt: Long, values: Map<String, Any>) {
        sql.execSQL("CREATE TABLE $DETAILS_TABLE (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
        sql.execSQL("CREATE TABLE $SETTINGS_TABLE (name TEXT PRIMARY KEY NOT NULL, type TEXT NOT NULL, value TEXT NOT NULL)")
        for ((key, value) in listOf(KEY_CREATED to createdAt.toString(), KEY_APP_VERSION to BuildConfig.VERSION_NAME)) {
            sql.execSQL("INSERT INTO $DETAILS_TABLE (key, value) VALUES (?, ?)", arrayOf<Any?>(key, value))
        }
        for ((name, value) in values) {
            val type = when (value) {
                is Boolean -> "boolean"
                is Int -> "int"
                is Long -> "long"
                is Double -> "double"
                is Float -> "float"
                is String -> "string"
                else -> continue
            }
            sql.execSQL("INSERT INTO $SETTINGS_TABLE (name, type, value) VALUES (?, ?, ?)", arrayOf<Any?>(name, type, value.toString()))
        }
    }

    private fun tableNames(sql: SupportSQLiteDatabase): Set<String> =
        sql.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
            buildSet<String> { while (c.moveToNext()) add(c.getString(0)) }
        }

    private fun readDetails(sql: SupportSQLiteDatabase): Map<String, String> {
        if (DETAILS_TABLE !in tableNames(sql)) return emptyMap()
        return sql.query("SELECT key, value FROM $DETAILS_TABLE").use { c ->
            buildMap<String, String> { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }
    }

    private fun readSettings(sql: SupportSQLiteDatabase): Map<String, Any> {
        if (SETTINGS_TABLE !in tableNames(sql)) return emptyMap()
        return sql.query("SELECT name, type, value FROM $SETTINGS_TABLE").use { c ->
            buildMap<String, Any> {
                while (c.moveToNext()) {
                    val text: String = c.getString(2)
                    val value: Any? = when (c.getString(1)) {
                        "boolean" -> text.toBooleanStrictOrNull()
                        "int" -> text.toIntOrNull()
                        "long" -> text.toLongOrNull()
                        "double" -> text.toDoubleOrNull()
                        "float" -> text.toFloatOrNull()
                        "string" -> text
                        else -> null
                    }
                    if (value != null) put(c.getString(0), value)
                }
            }
        }
    }

    private fun info(data: BackupData, createdAt: Long?, appVersion: String?) = BackupInfo(
        createdAt = createdAt,
        appVersion = appVersion,
        profileNames = data.profiles.map { it.name },
        sessions = data.sessions.size,
        pulls = data.pulls.size,
        customRoutines = data.routines.count { !it.isPreset },
    )

    companion object {
        internal const val EXPORT_NAME = "backup-export.db"
        internal const val RESTORE_NAME = "backup-restore.db"
        private const val DETAILS_TABLE = "backup_details"
        private const val SETTINGS_TABLE = "backup_settings"
        private const val KEY_CREATED = "created_at"
        private const val KEY_APP_VERSION = "app_version"
        private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        private val REQUIRED_TABLES = setOf("room_master_table", "profiles", "grips", "routines", "routine_steps", "sessions", "pulls")
    }
}
