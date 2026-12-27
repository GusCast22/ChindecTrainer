package com.chindec.trainer.ui.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LinkStatus
import com.chindec.trainer.ble.PermissionKind
import com.chindec.trainer.ble.ScanError
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.SeedData
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.RejectReason
import com.chindec.trainer.domain.SetType

@StringRes fun handRes(h: Hand): Int = if (h == Hand.LEFT) R.string.hand_left else R.string.hand_right
@StringRes fun handShortRes(h: Hand): Int = if (h == Hand.LEFT) R.string.hand_left_short else R.string.hand_right_short

@StringRes fun setTypeRes(t: SetType): Int = when (t) {
    SetType.TEST -> R.string.set_test
    SetType.WARMUP -> R.string.set_warmup
    SetType.WORK -> R.string.set_work
    SetType.EXTRA -> R.string.set_extra
}

@StringRes fun freshnessRes(f: Freshness): Int = when (f) {
    Freshness.FRESH -> R.string.fresh
    Freshness.FATIGUED -> R.string.fatigued
}

@StringRes fun painRes(p: PainStatus): Int = when (p) {
    PainStatus.GREEN -> R.string.pain_green
    PainStatus.AMBER -> R.string.pain_amber
    PainStatus.RED -> R.string.pain_red
}

@StringRes fun painAdviceRes(p: PainStatus): Int = when (p) {
    PainStatus.GREEN -> R.string.pain_green_advice
    PainStatus.AMBER -> R.string.pain_amber_advice
    PainStatus.RED -> R.string.pain_red_advice
}

@StringRes fun handSequenceRes(s: HandSequence): Int = when (s) {
    HandSequence.WEAKER_FIRST -> R.string.seq_weaker_first
    HandSequence.LEFT_FIRST -> R.string.seq_left_first
    HandSequence.RIGHT_FIRST -> R.string.seq_right_first
    HandSequence.LEFT_ONLY -> R.string.seq_left_only
    HandSequence.RIGHT_ONLY -> R.string.seq_right_only
}

@StringRes fun gripNameRes(key: String?): Int? = when (key) {
    SeedData.HALF_CRIMP -> R.string.grip_half_crimp
    SeedData.FULL_CRIMP -> R.string.grip_full_crimp
    SeedData.THREE_FINGER -> R.string.grip_three_finger
    SeedData.TWO_IM_OPEN -> R.string.grip_two_im_open
    SeedData.TWO_MR_OPEN -> R.string.grip_two_mr_open
    SeedData.TWO_IM_CRIMP -> R.string.grip_two_im_crimp
    SeedData.TWO_MR_CRIMP -> R.string.grip_two_mr_crimp
    SeedData.OPEN_HAND -> R.string.grip_open_hand
    else -> null
}

@StringRes fun gripDescRes(key: String?): Int? = when (key) {
    SeedData.HALF_CRIMP -> R.string.grip_half_crimp_desc
    SeedData.FULL_CRIMP -> R.string.grip_full_crimp_desc
    SeedData.THREE_FINGER -> R.string.grip_three_finger_desc
    SeedData.TWO_IM_OPEN -> R.string.grip_two_im_open_desc
    SeedData.TWO_MR_OPEN -> R.string.grip_two_mr_open_desc
    SeedData.TWO_IM_CRIMP -> R.string.grip_two_im_crimp_desc
    SeedData.TWO_MR_CRIMP -> R.string.grip_two_mr_crimp_desc
    SeedData.OPEN_HAND -> R.string.grip_open_hand_desc
    else -> null
}

@StringRes fun presetTitleRes(key: String?): Int? = when (key) {
    SeedData.WARMUP -> R.string.preset_warmup
    SeedData.MAX_TEST -> R.string.preset_max_test
    SeedData.MAX_TEST_TWO -> R.string.preset_max_test_two
    SeedData.MAX_HOLDS -> R.string.preset_max_holds
    SeedData.STRENGTH -> R.string.preset_strength
    SeedData.STRENGTH_TWO -> R.string.preset_strength_two
    SeedData.INTERMITTENT -> R.string.preset_intermittent
    SeedData.ENDURANCE -> R.string.preset_endurance
    SeedData.LIGHT -> R.string.preset_light
    else -> null
}

@StringRes fun presetDescRes(key: String?): Int? = when (key) {
    SeedData.WARMUP -> R.string.preset_warmup_desc
    SeedData.MAX_TEST -> R.string.preset_max_test_desc
    SeedData.MAX_TEST_TWO -> R.string.preset_max_test_two_desc
    SeedData.MAX_HOLDS -> R.string.preset_max_holds_desc
    SeedData.STRENGTH -> R.string.preset_strength_desc
    SeedData.STRENGTH_TWO -> R.string.preset_strength_two_desc
    SeedData.INTERMITTENT -> R.string.preset_intermittent_desc
    SeedData.ENDURANCE -> R.string.preset_endurance_desc
    SeedData.LIGHT -> R.string.preset_light_desc
    else -> null
}

@StringRes fun rejectRes(r: RejectReason): Int = when (r) {
    RejectReason.PAYLOAD_TOO_SHORT -> R.string.reject_too_short
    RejectReason.SENTINEL -> R.string.reject_sentinel
    RejectReason.ZERO_DIVISOR -> R.string.reject_zero_divisor
    RejectReason.OUT_OF_RANGE -> R.string.reject_out_of_range
    RejectReason.NO_MANUFACTURER_DATA -> R.string.reject_no_mfg
    RejectReason.SPIKE -> R.string.reject_spike
}

@Composable fun gripName(g: GripEntity): String = gripNameRes(g.presetKey)?.let { stringResource(it) } ?: g.name
@Composable fun gripDescription(g: GripEntity): String = gripDescRes(g.presetKey)?.let { stringResource(it) } ?: g.description
fun Context.gripNameOf(g: GripEntity): String = gripNameRes(g.presetKey)?.let { getString(it) } ?: g.name

/** Grip name for a pull/rep: localized via the grip list when the grip still exists. */
@Composable fun gripNameFor(gripId: Long, fallback: String, grips: List<GripEntity>): String =
    grips.firstOrNull { it.id == gripId }?.let { gripName(it) } ?: fallback

@Composable fun routineTitle(r: RoutineEntity): String = presetTitleRes(r.presetKey)?.let { stringResource(it) } ?: r.name
@Composable fun routineDescription(r: RoutineEntity): String = presetDescRes(r.presetKey)?.let { stringResource(it) } ?: r.description
fun Context.routineTitleOf(r: RoutineEntity): String = presetTitleRes(r.presetKey)?.let { getString(it) } ?: r.name

@Composable
fun rejectText(r: RejectReason, valueKg: Double?): String {
    val base = stringResource(rejectRes(r))
    return if (valueKg != null) "$base (${fmt(valueKg, 1)} kg)" else base
}

/** Short status for the top-bar pill. */
@Composable
fun linkShort(link: LinkState): String = when (link.status) {
    LinkStatus.RECEIVING -> stringResource(R.string.link_short_live, fmt(link.sampleRateHz, 0))
    LinkStatus.SCANNING -> stringResource(R.string.link_short_searching)
    LinkStatus.STALE -> stringResource(R.string.link_short_stale)
    LinkStatus.IDLE -> stringResource(R.string.link_short_paused)
    else -> stringResource(R.string.link_short_off)
}

@Composable
fun linkTitle(link: LinkState): String = stringResource(
    when (link.status) {
        LinkStatus.NO_BLUETOOTH -> R.string.link_no_bluetooth
        LinkStatus.PERMISSION_MISSING -> R.string.link_permission
        LinkStatus.BLUETOOTH_OFF -> R.string.link_bt_off
        LinkStatus.IDLE -> R.string.link_paused
        LinkStatus.SCANNING -> R.string.link_scanning
        LinkStatus.RECEIVING -> R.string.link_receiving
        LinkStatus.STALE -> R.string.link_stale
        LinkStatus.ERROR -> R.string.link_error
    },
)

/** One-line explanation / next step, or null when everything is fine. */
@Composable
fun linkDetail(link: LinkState): String? = when (link.status) {
    LinkStatus.NO_BLUETOOTH -> stringResource(R.string.link_no_bluetooth_detail)
    LinkStatus.PERMISSION_MISSING -> {
        val parts = link.missing.map {
            stringResource(if (it == PermissionKind.NEARBY_DEVICES) R.string.perm_nearby else R.string.perm_location)
        }
        stringResource(R.string.link_permission_detail, parts.joinToString(" + "))
    }
    LinkStatus.BLUETOOTH_OFF -> stringResource(R.string.link_bt_off_detail)
    LinkStatus.IDLE -> stringResource(R.string.link_paused_detail)
    LinkStatus.SCANNING -> buildString {
        append(stringResource(R.string.link_scanning_detail, link.target))
        if (link.locationOff) append(' ').append(stringResource(R.string.link_location_off))
    }
    LinkStatus.RECEIVING -> link.reject?.let { stringResource(R.string.link_rejected, rejectText(it, link.rejectValueKg)) }
    LinkStatus.STALE -> stringResource(R.string.link_stale_detail, (link.secondsSincePacket ?: 0L).toInt())
    LinkStatus.ERROR -> stringResource(
        when (link.scanError) {
            ScanError.TOO_FREQUENT, ScanError.RESTARTING, null -> R.string.scan_error_retrying
            ScanError.REGISTRATION_FAILED, ScanError.INTERNAL, ScanError.OUT_OF_RESOURCES, ScanError.NOT_READY ->
                R.string.scan_error_toggle_bt
            ScanError.UNSUPPORTED -> R.string.scan_error_unsupported
            ScanError.PERMISSION_DENIED -> R.string.scan_error_permission
            ScanError.ALREADY_STARTED, ScanError.OTHER -> R.string.scan_error_retrying
        },
    )
}
