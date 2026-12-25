package com.chindec.trainer.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProfileEntity::class,
        GripEntity::class,
        RoutineEntity::class,
        RoutineStepEntity::class,
        SessionEntity::class,
        PullEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun gripDao(): GripDao
    abstract fun routineDao(): RoutineDao
    abstract fun sessionDao(): SessionDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "chindec.db"

        fun build(
            context: Context,
            name: String = NAME,
            journalMode: RoomDatabase.JournalMode = RoomDatabase.JournalMode.AUTOMATIC,
        ): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .setJournalMode(journalMode)
                .build()

        /**
         * v2 → v3 (data only): the 4-finger open hand is no longer a default grip. It is switched off
         * once, here, so the user can switch it back on in Settings; its history stays.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE grips SET archived = 1, sortOrder = 50 WHERE presetKey = ? AND isPreset = 1",
                    arrayOf<Any>(SeedData.OPEN_HAND),
                )
            }
        }

        /** v1 → v2: preset keys on grips/routines, reps per set + rep rest on routine steps. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE grips ADD COLUMN presetKey TEXT")
                db.execSQL("ALTER TABLE routines ADD COLUMN presetKey TEXT")
                db.execSQL("ALTER TABLE routine_steps ADD COLUMN repsPerSet INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE routine_steps ADD COLUMN repRestSec INTEGER NOT NULL DEFAULT 3")
                // Tag the three built-in grips seeded by v1 (by name, falling back to seed order).
                listOf(
                    Triple(SeedData.HALF_CRIMP, "Half Crimp", 0),
                    Triple(SeedData.OPEN_HAND, "Open-Hand Extension", 1),
                    Triple(SeedData.THREE_FINGER, "3-Finger Drag", 2),
                ).forEach { (key, name, order) ->
                    db.execSQL(
                        "UPDATE grips SET presetKey = ? WHERE id = (SELECT id FROM grips WHERE isPreset = 1 " +
                            "AND presetKey IS NULL AND (name = ? OR sortOrder = ?) ORDER BY (name = ?) DESC, id LIMIT 1)",
                        arrayOf<Any>(key, name, order, name),
                    )
                }
            }
        }
    }
}
