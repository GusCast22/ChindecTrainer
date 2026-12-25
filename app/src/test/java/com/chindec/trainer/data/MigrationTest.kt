package com.chindec.trainer.data

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chindec.trainer.domain.Hand
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Upgrading keeps the user's data, retires old defaults and brings in the current presets. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"
    private var room: AppDatabase? = null

    @Before fun clean() {
        context.deleteDatabase(name)
    }

    @After fun close() {
        room?.close()
        context.deleteDatabase(name)
    }

    /** The schema Room generated for v1 (version 1.0.0 of the app). */
    private val v1Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `bodyWeightKg` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `grips` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `localName` TEXT NOT NULL, `fingers` INTEGER NOT NULL, `edgeMm` INTEGER NOT NULL, `description` TEXT NOT NULL, `isPreset` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `archived` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `routines` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `isPreset` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `routine_steps` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `routineId` INTEGER NOT NULL, `orderIndex` INTEGER NOT NULL, `gripId` INTEGER NOT NULL, `setType` TEXT NOT NULL, `sets` INTEGER NOT NULL, `targetPctLow` REAL NOT NULL, `targetPctHigh` REAL NOT NULL, `progressionPct` TEXT NOT NULL, `manualMaxKg` REAL, `rampSec` REAL NOT NULL, `holdSec` REAL NOT NULL, `restSec` INTEGER NOT NULL, `switchSec` INTEGER NOT NULL, `handSequence` TEXT NOT NULL, FOREIGN KEY(`routineId`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_routine_steps_routineId` ON `routine_steps` (`routineId`)",
        "CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, `profileName` TEXT NOT NULL, `type` TEXT NOT NULL, `routineId` INTEGER, `routineName` TEXT, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `bodyWeightKg` REAL NOT NULL, `freshness` TEXT, `painStatus` TEXT, `notes` TEXT NOT NULL, `loadFactor` REAL NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_sessions_profileId` ON `sessions` (`profileId`)",
        "CREATE TABLE IF NOT EXISTS `pulls` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `gripId` INTEGER NOT NULL, `gripName` TEXT NOT NULL, `hand` TEXT NOT NULL, `setType` TEXT NOT NULL, `setIndex` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `peakKg` REAL NOT NULL, `avgKg` REAL NOT NULL, `durationSec` REAL NOT NULL, `rampSec` REAL, `holdSec` REAL, `targetKg` REAL, `targetPctLow` REAL, `targetPctHigh` REAL, `timeInZonePct` REAL, `sampleCount` INTEGER NOT NULL, `sampleRateHz` REAL NOT NULL, `traceSummary` TEXT, FOREIGN KEY(`sessionId`) REFERENCES `sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_pulls_sessionId` ON `pulls` (`sessionId`)",
        "CREATE INDEX IF NOT EXISTS `index_pulls_gripId` ON `pulls` (`gripId`)",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'v1-schema')",
    )

    /** What MIGRATION_1_2 adds: the v2 schema. */
    private val v1ToV2 = listOf(
        "ALTER TABLE grips ADD COLUMN presetKey TEXT",
        "ALTER TABLE routines ADD COLUMN presetKey TEXT",
        "ALTER TABLE routine_steps ADD COLUMN repsPerSet INTEGER NOT NULL DEFAULT 1",
        "ALTER TABLE routine_steps ADD COLUMN repRestSec INTEGER NOT NULL DEFAULT 3",
    )

    private fun SQLiteDatabase.insertGrip(name: String, isPreset: Boolean, sortOrder: Int, presetKey: String? = null): Long =
        insertOrThrow("grips", null, ContentValues().apply {
            put("name", name); put("localName", ""); put("fingers", 4); put("edgeMm", 20); put("description", "")
            put("isPreset", if (isPreset) 1 else 0); put("sortOrder", sortOrder); put("archived", 0)
            if (presetKey != null) put("presetKey", presetKey)
        })

    private fun SQLiteDatabase.insertRoutine(
        name: String,
        steps: List<RoutineStepEntity>,
        isPreset: Boolean = true,
        presetKey: String? = null,
    ): Long {
        val id = insertOrThrow("routines", null, ContentValues().apply {
            put("name", name); put("description", ""); put("isPreset", if (isPreset) 1 else 0); put("createdAt", 1L)
            if (presetKey != null) put("presetKey", presetKey)
        })
        steps.forEachIndexed { i, s ->
            insertOrThrow("routine_steps", null, ContentValues().apply {
                put("routineId", id); put("orderIndex", i); put("gripId", s.gripId); put("setType", s.setType)
                put("sets", s.sets); put("targetPctLow", s.targetPctLow); put("targetPctHigh", s.targetPctHigh)
                put("progressionPct", s.progressionPct); putNull("manualMaxKg"); put("rampSec", s.rampSec)
                put("holdSec", s.holdSec); put("restSec", s.restSec); put("switchSec", s.switchSec)
                put("handSequence", s.handSequence)
            })
        }
        return id
    }

    private fun step(gripId: Long, setType: String = "WORK", sets: Int = 3) = RoutineStepEntity(
        routineId = 0, orderIndex = 0, gripId = gripId, setType = setType, sets = sets, targetPctLow = 80.0,
        targetPctHigh = 85.0, rampSec = 1.5, holdSec = 7.0, restSec = 75, switchSec = 45, handSequence = "WEAKER_FIRST",
    )

    private fun SQLiteDatabase.insertPull(sessionId: Long, gripId: Long, hand: Hand, peak: Double, t: Long) {
        insertOrThrow("pulls", null, ContentValues().apply {
            put("sessionId", sessionId); put("gripId", gripId); put("gripName", "Half Crimp"); put("hand", hand.code)
            put("setType", "TEST"); put("setIndex", 1); put("timestamp", t); put("peakKg", peak); put("avgKg", peak - 3)
            put("durationSec", 6.5); put("sampleCount", 65); put("sampleRateHz", 10.0)
        })
    }

    @Test fun v1DatabaseUpgradesToPresetsAndKeepsHistory() = runBlocking {
        // ---- a v1 install: 3 built-in grips + 1 custom, the old default (untouched and an edited copy), history.
        val ids = HashMap<String, Long>()
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            v1Schema.forEach(db::execSQL)
            ids[SeedData.HALF_CRIMP] = db.insertGrip("Half Crimp", true, 0)
            ids[SeedData.OPEN_HAND] = db.insertGrip("Open-Hand Extension", true, 1)
            ids[SeedData.THREE_FINGER] = db.insertGrip("3-Finger Drag", true, 2)
            ids["custom"] = db.insertGrip("Pinch block", false, 100)
            val legacy = SeedData.legacyV1Steps(ids)!!
            ids["legacy"] = db.insertRoutine(SeedData.LEGACY_V1_NAME, legacy)
            ids["edited"] = db.insertRoutine("My edited default", legacy.mapIndexed { i, s -> if (i == 3) s.copy(sets = 6) else s })
            val profile = db.insertOrThrow("profiles", null, ContentValues().apply {
                put("name", "Climber"); put("bodyWeightKg", 70.0); put("createdAt", 1L)
            })
            ids["profile"] = profile
            val session = db.insertOrThrow("sessions", null, ContentValues().apply {
                put("profileId", profile); put("profileName", "Climber"); put("type", "TEST"); put("startedAt", 1_000L)
                put("bodyWeightKg", 70.0); put("notes", ""); put("loadFactor", 1.0)
            })
            db.insertPull(session, ids[SeedData.HALF_CRIMP]!!, Hand.LEFT, 41.0, 1_000L)
            db.insertPull(session, ids[SeedData.HALF_CRIMP]!!, Hand.RIGHT, 44.0, 2_000L)
            db.version = 1
        }

        // ---- open with the current app: migrations + preset sync.
        val database = AppDatabase.build(context, name).also { room = it }
        val repo = TrainingRepository(database)
        repo.syncPresets()
        repo.syncPresets() // idempotent

        val grips = database.gripDao().getAll()
        assertEquals("no duplicate grips", SeedData.grips.size + 2, grips.size) // + retired open hand + custom
        assertEquals(SeedData.HALF_CRIMP, grips.first { it.id == ids[SeedData.HALF_CRIMP] }.presetKey)
        assertEquals(SeedData.OPEN_HAND, grips.first { it.id == ids[SeedData.OPEN_HAND] }.presetKey)
        assertEquals(SeedData.THREE_FINGER, grips.first { it.id == ids[SeedData.THREE_FINGER] }.presetKey)
        assertTrue("open hand is switched off", grips.first { it.id == ids[SeedData.OPEN_HAND] }.archived)
        assertNull(grips.first { it.id == ids["custom"] }.presetKey)
        assertEquals(SeedData.grips.map { it.presetKey } + null, grips.filter { !it.archived }.map { it.presetKey })

        val routines = database.routineDao().getAll()
        assertNull("untouched v1 default is replaced", routines.firstOrNull { it.id == ids["legacy"] })
        val edited = routines.first { it.id == ids["edited"] }
        assertFalse("an edited v1 default becomes a custom routine", edited.isPreset)
        val editedSteps = database.routineDao().steps(edited.id)
        assertEquals(6, editedSteps.size)
        assertEquals(6, editedSteps.sortedBy { it.orderIndex }[3].sets)
        assertTrue(editedSteps.all { it.repsPerSet == 1 && it.repRestSec == 3 })

        val presets = routines.filter { it.isPreset }
        assertEquals(SeedData.presetOrder.toSet(), presets.map { it.presetKey }.toSet())
        assertEquals(SeedData.presets.size, presets.size)
        assertTrue("the edited copy keeps its open-hand steps", editedSteps.any { it.gripId == ids[SeedData.OPEN_HAND] })
        val intermittent = presets.first { it.presetKey == SeedData.INTERMITTENT }
        val iSteps = database.routineDao().steps(intermittent.id)
        assertEquals(6, iSteps.single().repsPerSet)
        assertEquals(6, iSteps.single().repRestSec)
        assertEquals(ids[SeedData.HALF_CRIMP], iSteps.single().gripId)

        // History is untouched and still drives the maxes.
        assertEquals(2, database.sessionDao().getAllPulls().size)
        val maxes = repo.baselines(ids["profile"]!!).maxes
        assertEquals(41.0, maxes[ids[SeedData.HALF_CRIMP]!! to Hand.LEFT]!!, 1e-9)
        assertEquals(44.0, maxes[ids[SeedData.HALF_CRIMP]!! to Hand.RIGHT]!!, 1e-9)
        Unit
    }

    @Test fun v2DatabaseRetiresOpenHandAndTheWarmupPreset() = runBlocking {
        // ---- a v2 install: 3 tagged built-in grips, the standalone warm-up and an older strength preset,
        // a custom routine on the open hand and a max test on it.
        val ids = HashMap<String, Long>()
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            v1Schema.forEach(db::execSQL)
            v1ToV2.forEach(db::execSQL)
            ids[SeedData.HALF_CRIMP] = db.insertGrip("Half Crimp", true, 0, SeedData.HALF_CRIMP)
            ids[SeedData.OPEN_HAND] = db.insertGrip("Open-Hand Extension", true, 1, SeedData.OPEN_HAND)
            ids[SeedData.THREE_FINGER] = db.insertGrip("3-Finger Drag", true, 2, SeedData.THREE_FINGER)
            val hc = ids.getValue(SeedData.HALF_CRIMP)
            val oh = ids.getValue(SeedData.OPEN_HAND)
            val tf = ids.getValue(SeedData.THREE_FINGER)
            ids["warmup"] = db.insertRoutine(
                "Specific warm-up", listOf(hc, oh, tf).map { step(it, "WARMUP") }, presetKey = SeedData.RETIRED_WARMUP,
            )
            ids["strength"] = db.insertRoutine(
                "Strength 80–85% · 3 grips", listOf(step(hc, sets = 4), step(oh), step(tf)), presetKey = SeedData.STRENGTH,
            )
            ids["mine"] = db.insertRoutine("Open hand day", listOf(step(oh)), isPreset = false)
            val profile = db.insertOrThrow("profiles", null, ContentValues().apply {
                put("name", "Climber"); put("bodyWeightKg", 70.0); put("createdAt", 1L)
            })
            ids["profile"] = profile
            val session = db.insertOrThrow("sessions", null, ContentValues().apply {
                put("profileId", profile); put("profileName", "Climber"); put("type", "TEST"); put("startedAt", 1_000L)
                put("bodyWeightKg", 70.0); put("notes", ""); put("loadFactor", 1.0)
            })
            db.insertPull(session, oh, Hand.LEFT, 36.0, 1_000L)
            db.version = 2
        }

        val database = AppDatabase.build(context, name).also { room = it }
        val repo = TrainingRepository(database)
        repo.syncPresets()
        repo.syncPresets()

        val grips = database.gripDao().getAll()
        assertEquals(SeedData.grips.size + 1, grips.size)
        val openHand = grips.single { it.presetKey == SeedData.OPEN_HAND }
        assertEquals(ids[SeedData.OPEN_HAND], openHand.id)
        assertTrue(openHand.archived)
        assertTrue("still a built-in grip, just switched off", openHand.isPreset)
        assertEquals("built-in grip details follow the definitions", "Half crimp (4 fingers)", grips.single { it.presetKey == SeedData.HALF_CRIMP }.name)
        assertEquals(SeedData.grips.map { it.presetKey }, grips.filter { !it.archived }.map { it.presetKey })

        val routines = database.routineDao().getAll()
        assertNull("the standalone warm-up is gone", routines.firstOrNull { it.id == ids["warmup"] })
        assertTrue(database.routineDao().steps(ids.getValue("warmup")).isEmpty())
        val strength = routines.single { it.presetKey == SeedData.STRENGTH }
        assertEquals("preset keeps its id", ids["strength"], strength.id)
        val gripIds = grips.mapNotNull { g -> g.presetKey?.let { it to g.id } }.toMap()
        assertTrue(sameSteps(database.routineDao().steps(strength.id), SeedData.presetSteps(SeedData.preset(SeedData.STRENGTH)!!, gripIds)!!))
        assertEquals(SeedData.presets.size, routines.count { it.isPreset })
        val mine = routines.single { it.id == ids["mine"] }
        assertFalse(mine.isPreset)
        assertEquals(ids[SeedData.OPEN_HAND], database.routineDao().steps(mine.id).single().gripId)

        // History and the open-hand max are kept.
        assertEquals(36.0, repo.baselines(ids.getValue("profile")).maxes[ids.getValue(SeedData.OPEN_HAND) to Hand.LEFT]!!, 1e-9)

        // The user's grip switches survive later launches.
        database.gripDao().update(openHand.copy(archived = false))
        val mr = grips.single { it.presetKey == SeedData.TWO_MR_CRIMP }
        database.gripDao().update(mr.copy(archived = true))
        repo.syncPresets()
        val after = database.gripDao().getAll()
        assertFalse(after.single { it.presetKey == SeedData.OPEN_HAND }.archived)
        assertTrue(after.single { it.presetKey == SeedData.TWO_MR_CRIMP }.archived)
        Unit
    }

    @Test fun freshInstallSeedsGripsAndPresets() = runBlocking {
        val database = AppDatabase.build(context, name).also { room = it }
        val repo = TrainingRepository(database)
        repo.syncPresets()
        val grips = database.gripDao().getAll()
        assertEquals(SeedData.grips.map { it.presetKey }, grips.map { it.presetKey })
        assertTrue(grips.none { it.archived })
        assertEquals(SeedData.presets.size, database.routineDao().getAll().count { it.isPreset })
        Unit
    }
}
