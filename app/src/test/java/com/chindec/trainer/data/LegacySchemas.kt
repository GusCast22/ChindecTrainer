package com.chindec.trainer.data

/** Database schemas of earlier app versions, to build old databases in tests. */
internal object LegacySchemas {
    /** The schema Room generated for v1 (version 1.0.0 of the app). */
    val v1 = listOf(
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

    /** What MIGRATION_1_2 adds: the v2 schema (v3 only changed data). */
    val v1ToV2 = listOf(
        "ALTER TABLE grips ADD COLUMN presetKey TEXT",
        "ALTER TABLE routines ADD COLUMN presetKey TEXT",
        "ALTER TABLE routine_steps ADD COLUMN repsPerSet INTEGER NOT NULL DEFAULT 1",
        "ALTER TABLE routine_steps ADD COLUMN repRestSec INTEGER NOT NULL DEFAULT 3",
    )
}
