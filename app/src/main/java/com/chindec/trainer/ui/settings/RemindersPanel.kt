package com.chindec.trainer.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.chindec.trainer.R
import com.chindec.trainer.data.AppSettings
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.BannerKind
import com.chindec.trainer.ui.components.LabeledSwitch
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.SegmentedToggle
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Hours offered for the daily reminder. */
val REMINDER_HOURS = listOf(9, 13, 18, 20)

@Composable
fun RemindersPanel(
    settings: AppSettings,
    allowed: Boolean,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onAllow: () -> Unit,
) {
    Panel(title = stringResource(R.string.reminders)) {
        val any = settings.streakReminders || settings.rewardNotifications
        if (!allowed && any) {
            Banner(
                text = stringResource(R.string.notifications_off_text),
                title = stringResource(R.string.notifications_off_title),
                kind = BannerKind.WARN,
                actionLabel = stringResource(R.string.action_allow),
                onAction = onAllow,
            )
        }
        LabeledSwitch(
            stringResource(R.string.streak_reminders),
            settings.streakReminders,
            { v -> onUpdate { it.copy(streakReminders = v) } },
            description = stringResource(R.string.streak_reminders_hint),
        )
        LabeledSwitch(
            stringResource(R.string.reward_notifications),
            settings.rewardNotifications,
            { v -> onUpdate { it.copy(rewardNotifications = v) } },
            description = stringResource(R.string.reward_notifications_hint),
        )
        if (any) {
            Text(stringResource(R.string.reminder_time), style = MaterialTheme.typography.titleSmall)
            val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
            val format = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            SegmentedToggle(
                REMINDER_HOURS,
                settings.reminderHour.takeIf { it in REMINDER_HOURS } ?: REMINDER_HOURS[2],
                { h -> onUpdate { it.copy(reminderHour = h) } },
                Modifier.fillMaxWidth(),
            ) { h -> format.format(LocalTime.of(h, 0)) }
        }
    }
}
