package com.chindec.trainer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chindec.trainer.domain.AnalysisParams
import com.chindec.trainer.domain.DecoderConfig
import com.chindec.trainer.domain.Endianness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AppSettings(
    val decoder: DecoderConfig = DecoderConfig(),
    val analysis: AnalysisParams = AnalysisParams(),
    val activeProfileId: Long = 0L,
    /** null = auto (match by device name filter). */
    val selectedDeviceAddress: String? = null,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    /** Spoken cues (text-to-speech): next hand, grip and target. */
    val voiceEnabled: Boolean = true,
    val countdownSec: Int = 5,
    val extraWeakSet: Boolean = true,
    /** When the last backup was saved (0 = never). */
    val lastBackupAt: Long = 0L,
    /** A notification on the last day to keep a streak. */
    val streakReminders: Boolean = true,
    /** A notification when a badge unlocks on a rest day, and a recap on Sundays. */
    val rewardNotifications: Boolean = true,
    /** Local hour of the daily check. */
    val reminderHour: Int = 18,
    /** Each user's look ([com.chindec.trainer.domain.Look] key), by user id. */
    val looks: Map<Long, String> = emptyMap(),
    /** Badges each user has seen, by user id. */
    val seenBadges: Map<Long, Set<String>> = emptyMap(),
    /** The app already offered to turn notifications on after a session. */
    val askedNotifications: Boolean = false,
)

/** Maps stored as plain strings, so backups (primitives only) carry them. */
internal object SettingsCodec {
    fun encodeLooks(m: Map<Long, String>): String =
        m.entries.filter { it.value.isNotBlank() }.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" }

    fun decodeLooks(s: String?): Map<Long, String> = entries(s).mapNotNull { (id, v) ->
        v.trim().takeIf { it.isNotEmpty() }?.let { id to it }
    }.toMap()

    fun encodeSeen(m: Map<Long, Set<String>>): String =
        m.entries.filter { it.value.isNotEmpty() }.sortedBy { it.key }
            .joinToString(";") { e -> "${e.key}=${e.value.sorted().joinToString(",")}" }

    fun decodeSeen(s: String?): Map<Long, Set<String>> = entries(s).mapNotNull { (id, v) ->
        val keys = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (keys.isEmpty()) null else id to keys
    }.toMap()

    private fun entries(s: String?): List<Pair<Long, String>> =
        s.orEmpty().split(';').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) return@mapNotNull null
            val id = part.substring(0, i).trim().toLongOrNull() ?: return@mapNotNull null
            id to part.substring(i + 1)
        }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context, scope: CoroutineScope) {
    private val store = context.applicationContext.dataStore

    val settings: StateFlow<AppSettings> = store.data
        .map { read(it) }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** The stored settings only (no default placeholder before they load). */
    val stored: Flow<AppSettings> = store.data.map { read(it) }

    /** The stored settings now. */
    suspend fun current(): AppSettings = read(store.data.first())

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs -> write(prefs, transform(read(prefs))) }
    }

    /** Every stored setting by key name, for a backup. */
    suspend fun exportRaw(): Map<String, Any> = store.data.first().asMap().mapKeys { it.key.name }

    /** Replaces all settings with values from [exportRaw] (a restored backup). */
    suspend fun importRaw(values: Map<String, Any>) {
        store.edit { p ->
            p.clear()
            for ((name, value) in values) {
                when (value) {
                    is Boolean -> p[booleanPreferencesKey(name)] = value
                    is Int -> p[intPreferencesKey(name)] = value
                    is Long -> p[longPreferencesKey(name)] = value
                    is Double -> p[doublePreferencesKey(name)] = value
                    is Float -> p[floatPreferencesKey(name)] = value
                    is String -> p[stringPreferencesKey(name)] = value
                }
            }
        }
    }

    private object K {
        val offset = intPreferencesKey("dec_offset")
        val length = intPreferencesKey("dec_length")
        val bigEndian = booleanPreferencesKey("dec_big_endian")
        val signed = booleanPreferencesKey("dec_signed")
        val divisor = doublePreferencesKey("dec_divisor")
        val tare = doublePreferencesKey("dec_tare")
        val inclCid = booleanPreferencesKey("dec_incl_company_id")
        val cid = intPreferencesKey("dec_company_id") // -1 = any
        val name = stringPreferencesKey("dec_name_filter")
        val minKg = doublePreferencesKey("dec_min_kg")
        val maxKg = doublePreferencesKey("dec_max_kg")
        val sentinel = booleanPreferencesKey("dec_reject_sentinel")
        val spike = doublePreferencesKey("dec_spike_kg")
        val threshold = doublePreferencesKey("an_threshold")
        val rampIgnore = doublePreferencesKey("an_ramp_ignore")
        val holdWindow = doublePreferencesKey("an_hold_window")
        val tailIgnore = doublePreferencesKey("an_tail_ignore")
        val profile = longPreferencesKey("active_profile")
        val device = stringPreferencesKey("device_address")
        val sound = booleanPreferencesKey("sound")
        val haptics = booleanPreferencesKey("haptics")
        val voice = booleanPreferencesKey("voice")
        val countdown = intPreferencesKey("countdown")
        val extraWeak = booleanPreferencesKey("extra_weak_set")
        val lastBackup = longPreferencesKey("last_backup")
        val streakReminders = booleanPreferencesKey("streak_reminders")
        val rewardNotifications = booleanPreferencesKey("reward_notifications")
        val reminderHour = intPreferencesKey("reminder_hour")
        val looks = stringPreferencesKey("looks")
        val seenBadges = stringPreferencesKey("seen_badges")
        val askedNotifications = booleanPreferencesKey("asked_notifications")
    }

    private fun read(p: Preferences): AppSettings {
        val d = DecoderConfig()
        val a = AnalysisParams()
        val s = AppSettings()
        return AppSettings(
            decoder = DecoderConfig(
                byteOffset = p[K.offset] ?: d.byteOffset,
                byteLength = p[K.length] ?: d.byteLength,
                endianness = if (p[K.bigEndian] ?: true) Endianness.BIG else Endianness.LITTLE,
                signed = p[K.signed] ?: d.signed,
                divisor = p[K.divisor] ?: d.divisor,
                tareKg = p[K.tare] ?: d.tareKg,
                offsetIncludesCompanyId = p[K.inclCid] ?: d.offsetIncludesCompanyId,
                companyIdFilter = (p[K.cid] ?: d.companyIdFilter ?: -1).takeIf { it >= 0 },
                deviceNameFilter = p[K.name] ?: d.deviceNameFilter,
                minKg = p[K.minKg] ?: d.minKg,
                maxKg = p[K.maxKg] ?: d.maxKg,
                rejectSentinels = p[K.sentinel] ?: d.rejectSentinels,
                spikeThresholdKg = p[K.spike] ?: d.spikeThresholdKg,
            ),
            analysis = AnalysisParams(
                startThresholdKg = p[K.threshold] ?: a.startThresholdKg,
                rampIgnoreSec = p[K.rampIgnore] ?: a.rampIgnoreSec,
                holdWindowSec = p[K.holdWindow] ?: a.holdWindowSec,
                tailIgnoreSec = p[K.tailIgnore] ?: a.tailIgnoreSec,
            ),
            activeProfileId = p[K.profile] ?: s.activeProfileId,
            selectedDeviceAddress = p[K.device]?.takeIf { it.isNotBlank() },
            soundEnabled = p[K.sound] ?: s.soundEnabled,
            hapticsEnabled = p[K.haptics] ?: s.hapticsEnabled,
            voiceEnabled = p[K.voice] ?: s.voiceEnabled,
            countdownSec = p[K.countdown] ?: s.countdownSec,
            extraWeakSet = p[K.extraWeak] ?: s.extraWeakSet,
            lastBackupAt = p[K.lastBackup] ?: s.lastBackupAt,
            streakReminders = p[K.streakReminders] ?: s.streakReminders,
            rewardNotifications = p[K.rewardNotifications] ?: s.rewardNotifications,
            reminderHour = (p[K.reminderHour] ?: s.reminderHour).coerceIn(0, 23),
            looks = SettingsCodec.decodeLooks(p[K.looks]),
            seenBadges = SettingsCodec.decodeSeen(p[K.seenBadges]),
            askedNotifications = p[K.askedNotifications] ?: s.askedNotifications,
        )
    }

    private fun write(p: MutablePreferences, s: AppSettings) {
        val d = s.decoder
        p[K.offset] = d.byteOffset
        p[K.length] = d.byteLength
        p[K.bigEndian] = d.endianness == Endianness.BIG
        p[K.signed] = d.signed
        p[K.divisor] = d.divisor
        p[K.tare] = d.tareKg
        p[K.inclCid] = d.offsetIncludesCompanyId
        p[K.cid] = d.companyIdFilter ?: -1
        p[K.name] = d.deviceNameFilter
        p[K.minKg] = d.minKg
        p[K.maxKg] = d.maxKg
        p[K.sentinel] = d.rejectSentinels
        p[K.spike] = d.spikeThresholdKg
        p[K.threshold] = s.analysis.startThresholdKg
        p[K.rampIgnore] = s.analysis.rampIgnoreSec
        p[K.holdWindow] = s.analysis.holdWindowSec
        p[K.tailIgnore] = s.analysis.tailIgnoreSec
        p[K.profile] = s.activeProfileId
        p[K.device] = s.selectedDeviceAddress ?: ""
        p[K.sound] = s.soundEnabled
        p[K.haptics] = s.hapticsEnabled
        p[K.voice] = s.voiceEnabled
        p[K.countdown] = s.countdownSec
        p[K.extraWeak] = s.extraWeakSet
        p[K.lastBackup] = s.lastBackupAt
        p[K.streakReminders] = s.streakReminders
        p[K.rewardNotifications] = s.rewardNotifications
        p[K.reminderHour] = s.reminderHour
        p[K.looks] = SettingsCodec.encodeLooks(s.looks)
        p[K.seenBadges] = SettingsCodec.encodeSeen(s.seenBadges)
        p[K.askedNotifications] = s.askedNotifications
    }
}
