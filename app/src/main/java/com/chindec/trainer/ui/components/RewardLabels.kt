package com.chindec.trainer.ui.components

import androidx.annotation.StringRes
import com.chindec.trainer.R
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.BadgeGroup
import com.chindec.trainer.domain.Look

@StringRes
fun badgeNameRes(b: Badge): Int = when (b) {
    Badge.STREAK_7 -> R.string.badge_streak_7
    Badge.STREAK_30 -> R.string.badge_streak_30
    Badge.STREAK_100 -> R.string.badge_streak_100
    Badge.STREAK_365 -> R.string.badge_streak_365
    Badge.FIRST_SESSION -> R.string.badge_first_session
    Badge.SESSIONS_10 -> R.string.badge_sessions_10
    Badge.SESSIONS_50 -> R.string.badge_sessions_50
    Badge.SESSIONS_100 -> R.string.badge_sessions_100
    Badge.TUT_10M -> R.string.badge_tut_10m
    Badge.TUT_1H -> R.string.badge_tut_1h
    Badge.TUT_5H -> R.string.badge_tut_5h
    Badge.PULLS_1000 -> R.string.badge_pulls_1000
    Badge.FIRST_TEST -> R.string.badge_first_test
    Badge.MAIN_GRIPS -> R.string.badge_main_grips
    Badge.TWO_FINGERS -> R.string.badge_two_fingers
    Badge.GAIN_5 -> R.string.badge_gain_5
    Badge.GAIN_10 -> R.string.badge_gain_10
    Badge.GAIN_20 -> R.string.badge_gain_20
    Badge.BW_50 -> R.string.badge_bw_50
    Badge.BW_75 -> R.string.badge_bw_75
    Badge.BW_100 -> R.string.badge_bw_100
    Badge.BALANCED -> R.string.badge_balanced
    Badge.ON_TARGET -> R.string.badge_on_target
    Badge.WARMUPS_10 -> R.string.badge_warmups_10
    Badge.EARLY_BIRD -> R.string.badge_early_bird
}

@StringRes
fun badgeDescRes(b: Badge): Int = when (b) {
    Badge.STREAK_7 -> R.string.badge_streak_7_desc
    Badge.STREAK_30 -> R.string.badge_streak_30_desc
    Badge.STREAK_100 -> R.string.badge_streak_100_desc
    Badge.STREAK_365 -> R.string.badge_streak_365_desc
    Badge.FIRST_SESSION -> R.string.badge_first_session_desc
    Badge.SESSIONS_10 -> R.string.badge_sessions_10_desc
    Badge.SESSIONS_50 -> R.string.badge_sessions_50_desc
    Badge.SESSIONS_100 -> R.string.badge_sessions_100_desc
    Badge.TUT_10M -> R.string.badge_tut_10m_desc
    Badge.TUT_1H -> R.string.badge_tut_1h_desc
    Badge.TUT_5H -> R.string.badge_tut_5h_desc
    Badge.PULLS_1000 -> R.string.badge_pulls_1000_desc
    Badge.FIRST_TEST -> R.string.badge_first_test_desc
    Badge.MAIN_GRIPS -> R.string.badge_main_grips_desc
    Badge.TWO_FINGERS -> R.string.badge_two_fingers_desc
    Badge.GAIN_5 -> R.string.badge_gain_5_desc
    Badge.GAIN_10 -> R.string.badge_gain_10_desc
    Badge.GAIN_20 -> R.string.badge_gain_20_desc
    Badge.BW_50 -> R.string.badge_bw_50_desc
    Badge.BW_75 -> R.string.badge_bw_75_desc
    Badge.BW_100 -> R.string.badge_bw_100_desc
    Badge.BALANCED -> R.string.badge_balanced_desc
    Badge.ON_TARGET -> R.string.badge_on_target_desc
    Badge.WARMUPS_10 -> R.string.badge_warmups_10_desc
    Badge.EARLY_BIRD -> R.string.badge_early_bird_desc
}

@StringRes
fun badgeGroupRes(g: BadgeGroup): Int = when (g) {
    BadgeGroup.STREAK -> R.string.badge_group_streak
    BadgeGroup.SESSIONS -> R.string.badge_group_sessions
    BadgeGroup.VOLUME -> R.string.badge_group_volume
    BadgeGroup.STRENGTH -> R.string.badge_group_strength
    BadgeGroup.HABITS -> R.string.badge_group_habits
}

@StringRes
fun lookNameRes(l: Look): Int = when (l) {
    Look.SLATE -> R.string.look_slate
    Look.GRANITE -> R.string.look_granite
    Look.SANDSTONE -> R.string.look_sandstone
    Look.LIMESTONE -> R.string.look_limestone
    Look.CONGLOMERATE -> R.string.look_conglomerate
    Look.BASALT -> R.string.look_basalt
    Look.QUARTZITE -> R.string.look_quartzite
}
