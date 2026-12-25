package com.chindec.trainer.data

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chindec.trainer.AppContainer
import com.chindec.trainer.BuildConfig
import com.chindec.trainer.domain.Hand
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.random.Random

/** A backup brings back exactly what was saved; anything else is refused without touching the data. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class BackupTest {
    private lateinit var app: Application
    private lateinit var c: AppContainer
    private val looper get() = shadowOf(Looper.getMainLooper())
    private var settingsAtStart: Map<String, Any> = emptyMap()

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        c = AppContainer(app)
        waitUntil("the first profile and the presets") {
            val d = runBlocking { c.db.backupDao().snapshot() }
            d.profiles.isNotEmpty() &&
                d.routines.count { it.isPreset } == SeedData.presets.size &&
                SeedData.grips.all { g -> d.grips.any { it.presetKey == g.presetKey } }
        }
        settingsAtStart = runBlocking { c.settings.exportRaw() }
    }

    @After fun tearDown() {
        // One settings store serves the whole test run: leave it as it was for the other tests.
        runBlocking { c.settings.importRaw(settingsAtStart) }
        looper.idle()
        c.appScope.cancel()
    }

    private fun waitUntil(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond()) {
            if (System.currentTimeMillis() > end) fail("timed out waiting for $what")
            looper.idle()
            Thread.sleep(5)
        }
    }

    private suspend fun backupBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        c.backup.write { out }
        return out.toByteArray()
    }

    /** Why [BackupManager.read] refused the file, or null when it accepted it. */
    private suspend fun refusal(source: () -> InputStream?): BackupException.Reason? =
        try {
            c.backup.read(source)
            null
        } catch (e: BackupException) {
            e.reason
        }

    private val staged get() = app.getDatabasePath(BackupManager.RESTORE_NAME)

    @Test fun restoreBringsBackDataAndSettings() = runBlocking {
        // ---- two users, a custom grip and routine, a test with pulls, changed settings
        val firstId = c.db.backupDao().profiles().first().id
        val samId = c.repo.addProfile("Sam", 61.5)
        val gripId = c.repo.addGrip(GripEntity(name = "Pinch block", fingers = 5, edgeMm = 0))
        c.repo.saveRoutine(
            RoutineEntity(name = "Pinch day", description = "Mine"),
            listOf(
                RoutineStepEntity(
                    routineId = 0, orderIndex = 0, gripId = gripId, setType = "WORK", sets = 3,
                    targetPctLow = 70.0, targetPctHigh = 80.0, manualMaxKg = 40.0,
                ),
            ),
        )
        val sessionId = c.repo.createSession(
            SessionEntity(profileId = samId, profileName = "Sam", type = "TEST", startedAt = 1_000L, endedAt = 2_000L, bodyWeightKg = 61.5, notes = "Good day"),
        )
        for ((i, hand) in listOf(Hand.LEFT, Hand.RIGHT).withIndex()) {
            c.repo.addPull(
                PullEntity(
                    sessionId = sessionId, gripId = gripId, gripName = "Pinch block", hand = hand.code, setType = "TEST",
                    setIndex = 1, timestamp = 1_000L + i, peakKg = 33.5 + i, avgKg = 30.25, durationSec = 6.0,
                    holdSec = 5.5, targetKg = null, sampleCount = 60, sampleRateHz = 10.0, traceSummary = "1.5;20.25;33.5",
                ),
            )
        }
        c.settings.update {
            it.copy(countdownSec = 8, voiceEnabled = false, activeProfileId = samId, decoder = it.decoder.copy(tareKg = 1.25))
        }

        val before = c.db.backupDao().snapshot()
        val bytes = backupBytes()
        val saved = c.settings.exportRaw()
        val createdAt = saved["last_backup"] as Long
        assertTrue("the backup time is remembered", createdAt > 0)
        assertFalse("the export copy is removed", app.getDatabasePath(BackupManager.EXPORT_NAME).exists())

        // ---- later changes, all undone by the restore
        c.repo.deleteSession(sessionId)
        c.repo.deleteProfile(c.db.backupDao().profiles().single { it.id == samId })
        c.repo.addProfile("Temp", 80.0)
        c.settings.update { it.copy(countdownSec = 12, voiceEnabled = true, activeProfileId = firstId) }
        val changed = c.db.backupDao().snapshot()

        val loaded = c.backup.read { ByteArrayInputStream(bytes) }
        assertFalse("the staged copy is removed", staged.exists())
        assertEquals("reading changes nothing", changed, c.db.backupDao().snapshot())
        with(loaded.info) {
            assertEquals(createdAt, this.createdAt)
            assertEquals(BuildConfig.VERSION_NAME, appVersion)
            assertEquals(before.profiles.map { it.name }, profileNames)
            assertEquals(before.sessions.size, sessions)
            assertEquals(before.pulls.size, pulls)
            assertEquals(before.routines.count { !it.isPreset }, customRoutines)
        }

        c.backup.restore(loaded)
        assertNotEquals(changed, before)
        assertEquals(before, c.db.backupDao().snapshot())
        assertEquals(saved, c.settings.exportRaw())
        val s = withTimeout(10_000) { c.settings.settings.first { it.countdownSec == 8 } }
        assertFalse(s.voiceEnabled)
        assertEquals(samId, s.activeProfileId)
        assertEquals(1.25, s.decoder.tareKg, 1e-9)
        assertEquals(createdAt, s.lastBackupAt)
        assertEquals("Sam", withTimeout(10_000) { c.activeProfile.first { it?.id == samId } }?.name)
        Unit
    }

    @Test fun refusesFilesThatAreNotBackups() = runBlocking {
        val other = "not-a-backup.db"
        app.deleteDatabase(other)
        app.openOrCreateDatabase(other, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY, text TEXT NOT NULL)")
            db.execSQL("INSERT INTO notes (text) VALUES ('hello')")
        }
        val files = mapOf(
            "empty file" to ByteArray(0),
            "text file" to "profiles,grips,sessions\n1,2,3\n".toByteArray(),
            "random bytes" to Random(7).nextBytes(8192),
            "another app's database" to app.getDatabasePath(other).readBytes(),
        )
        val before = c.db.backupDao().snapshot()
        val settingsBefore = c.settings.exportRaw()
        for ((what, bytes) in files) {
            assertEquals(what, BackupException.Reason.NOT_A_BACKUP, refusal { ByteArrayInputStream(bytes) })
            assertFalse(what, staged.exists())
        }
        assertEquals(BackupException.Reason.READ_FAILED, refusal { throw IOException("offline") })
        assertEquals(BackupException.Reason.READ_FAILED, refusal { null })
        assertEquals(before, c.db.backupDao().snapshot())
        assertEquals(settingsBefore, c.settings.exportRaw())
        Unit
    }

    @Test fun refusesBackupsFromNewerVersions() = runBlocking {
        val name = "newer.db"
        app.deleteDatabase(name)
        val file = app.getDatabasePath(name)
        file.parentFile?.mkdirs()
        file.writeBytes(backupBytes())
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = 99 }
        assertEquals(BackupException.Reason.NEWER_VERSION, refusal { file.inputStream() })
        assertFalse(staged.exists())
        Unit
    }

    @Test fun restoresADatabaseFromAnOlderVersion() = runBlocking {
        // ---- a plain v2 database (no backup details, no settings): 3 tagged grips, one user, one test.
        val name = "old-v2.db"
        app.deleteDatabase(name)
        val ids = HashMap<String, Long>()
        app.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            LegacySchemas.v1.forEach(db::execSQL)
            LegacySchemas.v1ToV2.forEach(db::execSQL)
            listOf(
                Triple(SeedData.HALF_CRIMP, "Half Crimp", 0),
                Triple(SeedData.OPEN_HAND, "Open-Hand Extension", 1),
                Triple(SeedData.THREE_FINGER, "3-Finger Drag", 2),
            ).forEach { (key, gripName, order) ->
                ids[key] = db.insertOrThrow("grips", null, ContentValues().apply {
                    put("name", gripName); put("localName", ""); put("fingers", 4); put("edgeMm", 20); put("description", "")
                    put("isPreset", 1); put("sortOrder", order); put("archived", 0); put("presetKey", key)
                })
            }
            val profile = db.insertOrThrow("profiles", null, ContentValues().apply {
                put("name", "Old phone"); put("bodyWeightKg", 72.0); put("createdAt", 1L)
            })
            ids["profile"] = profile
            val session = db.insertOrThrow("sessions", null, ContentValues().apply {
                put("profileId", profile); put("profileName", "Old phone"); put("type", "TEST"); put("startedAt", 1_000L)
                put("bodyWeightKg", 72.0); put("notes", ""); put("loadFactor", 1.0)
            })
            db.insertOrThrow("pulls", null, ContentValues().apply {
                put("sessionId", session); put("gripId", ids.getValue(SeedData.OPEN_HAND)); put("gripName", "Open-Hand Extension")
                put("hand", Hand.RIGHT.code); put("setType", "TEST"); put("setIndex", 1); put("timestamp", 1_000L)
                put("peakKg", 38.0); put("avgKg", 35.0); put("durationSec", 6.5); put("sampleCount", 65); put("sampleRateHz", 10.0)
            })
            db.version = 2
        }
        val settingsBefore = c.settings.exportRaw()

        val loaded = c.backup.read { app.getDatabasePath(name).inputStream() }
        assertNull(loaded.info.createdAt)
        assertNull(loaded.info.appVersion)
        assertEquals(listOf("Old phone"), loaded.info.profileNames)
        assertEquals(1, loaded.info.pulls)

        c.backup.restore(loaded)
        val after = c.db.backupDao().snapshot()
        assertEquals(listOf("Old phone"), after.profiles.map { it.name })
        assertTrue("migrated: the open hand is switched off", after.grips.single { it.presetKey == SeedData.OPEN_HAND }.archived)
        assertTrue("current built-in grips are added", SeedData.grips.all { g -> after.grips.any { it.presetKey == g.presetKey } })
        assertEquals("current built-in routines are added", SeedData.presets.size, after.routines.count { it.isPreset })
        val max = c.repo.baselines(ids.getValue("profile")).maxes[ids.getValue(SeedData.OPEN_HAND) to Hand.RIGHT]
        assertEquals(38.0, max!!, 1e-9)
        assertEquals("a backup without settings keeps this phone's", settingsBefore, c.settings.exportRaw())
        Unit
    }
}
