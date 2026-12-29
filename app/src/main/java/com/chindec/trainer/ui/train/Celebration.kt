package com.chindec.trainer.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.R
import com.chindec.trainer.domain.Look
import com.chindec.trainer.domain.SessionRewards
import com.chindec.trainer.ui.components.BadgeMedal
import com.chindec.trainer.ui.components.ChalkBurst
import com.chindec.trainer.ui.components.HandBadge
import com.chindec.trainer.ui.components.LookSwatch
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.StreakNumber
import com.chindec.trainer.ui.components.WeekDots
import com.chindec.trainer.ui.components.badgeDescRes
import com.chindec.trainer.ui.components.badgeNameRes
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.lookNameRes
import com.chindec.trainer.ui.components.plural
import com.chindec.trainer.ui.components.streakMessage
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily

/**
 * After saving: the streak (the one big moment), then what the session earned — records, badges,
 * looks — and, once, the offer to turn reminders on.
 */
@Composable
fun RewardsCelebration(
    rewards: SessionRewards,
    gripNames: Map<Long, String>,
    look: Look,
    remindersOn: Boolean,
    actions: RunnerActions,
    modifier: Modifier = Modifier,
) {
    val g = rewards.after
    val s = g.streak
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(168.dp), contentAlignment = Alignment.Center) {
                    ChalkBurst(Modifier.fillMaxSize())
                    StreakNumber(s.days, 128.dp)
                }
                Text(
                    plural(R.plurals.streak_label, s.days),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(
                        when {
                            rewards.streakStarted -> R.string.streak_started
                            rewards.streakKept && s.days > 1 && s.days >= s.best -> R.string.streak_best_yet
                            rewards.streakKept -> R.string.streak_kept
                            else -> R.string.session_saved
                        },
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    streakMessage(s, g.today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Panel { WeekDots(g, Modifier.fillMaxWidth()) }

            if (rewards.newRecords.isNotEmpty()) {
                Panel(title = plural(R.plurals.new_records, rewards.newRecords.size)) {
                    rewards.newRecords.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HandBadge(r.hand, size = 30.dp)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(gripNames[r.gripId].orEmpty(), style = MaterialTheme.typography.titleSmall)
                                val prev = r.previousKg
                                Text(
                                    if (prev != null) stringResource(R.string.record_previous, fmt(prev, 1)) else stringResource(R.string.record_first),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(fmt(r.kg, 1), fontFamily = NumeralFamily, fontSize = 30.sp, color = AppTheme.colors.hand(r.hand))
                            Text(
                                "kg",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 3.dp, end = 8.dp),
                            )
                            val prevKg = r.previousKg
                            if (prevKg != null) Pill("+" + fmt(r.kg - prevKg, 1), AppTheme.colors.good)
                        }
                    }
                    Text(stringResource(R.string.records_quip), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (rewards.newBadges.isNotEmpty()) {
                Panel(title = plural(R.plurals.badges_unlocked, rewards.newBadges.size)) {
                    rewards.newBadges.forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BadgeMedal(g.state(b), diameter = 52.dp, forceUnlocked = true)
                            Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(badgeNameRes(b)), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(badgeDescRes(b)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (rewards.newLooks.isNotEmpty()) {
                val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Panel(title = plural(R.plurals.new_looks, rewards.newLooks.size)) {
                    rewards.newLooks.forEach { l ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LookSwatch(
                                l,
                                dark,
                                selected = l == look,
                                unlocked = true,
                                onClick = { actions.onUseLook(l) },
                                modifier = Modifier.width(64.dp),
                                showName = false,
                            )
                            Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(lookNameRes(l)), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(R.string.look_new_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (l == look) {
                                Pill(stringResource(R.string.look_in_use), MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                FilledTonalButton(onClick = { actions.onUseLook(l) }) { Text(stringResource(R.string.action_use_look)) }
                            }
                        }
                    }
                }
            }

            if (rewards.askReminders) {
                Panel(title = stringResource(R.string.reminders_ask_title)) {
                    Text(
                        stringResource(R.string.reminders_ask_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (remindersOn) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = AppTheme.colors.good)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.reminders_on), style = MaterialTheme.typography.titleSmall)
                        }
                    } else {
                        FilledTonalButton(onClick = actions.onEnableReminders) {
                            Icon(Icons.Filled.Notifications, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_turn_on_reminders))
                        }
                    }
                }
            }
        }
        Button(
            onClick = actions.onCloseRewards,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp).height(56.dp),
        ) {
            Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
        }
    }
}
