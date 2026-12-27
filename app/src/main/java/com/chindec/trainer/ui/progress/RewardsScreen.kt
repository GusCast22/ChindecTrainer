package com.chindec.trainer.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.BadgeGroup
import com.chindec.trainer.domain.BadgeState
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Look
import com.chindec.trainer.ui.components.BadgeGrid
import com.chindec.trainer.ui.components.BadgeMedal
import com.chindec.trainer.ui.components.LooksPicker
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.StreakNumber
import com.chindec.trainer.ui.components.WeekDots
import com.chindec.trainer.ui.components.badgeDescRes
import com.chindec.trainer.ui.components.badgeGroupRes
import com.chindec.trainer.ui.components.badgeNameRes
import com.chindec.trainer.ui.components.badgeProgress
import com.chindec.trainer.ui.components.fmtShortDate
import com.chindec.trainer.ui.components.lookNameRes
import com.chindec.trainer.ui.components.plural
import com.chindec.trainer.ui.components.streakMessage
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.launch

class RewardsActions(
    val onBack: () -> Unit = {},
    val onSelectLook: (Look) -> Unit = {},
)

@Composable
fun RewardsScreen(container: AppContainer, onBack: () -> Unit) {
    val g by container.gamification.collectAsStateWithLifecycle()
    val profile by container.activeProfile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val look by container.look.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val pid = profile?.id
    // The "new" marks as they were on opening: looking at this screen counts as seeing them all.
    var newOnOpen by remember(pid) { mutableStateOf<Set<Badge>?>(null) }
    LaunchedEffect(pid, g) {
        val id = pid ?: return@LaunchedEffect
        val now = g ?: return@LaunchedEffect
        if (newOnOpen == null) {
            val seen = settings.seenBadges[id].orEmpty()
            newOnOpen = now.unlocked.filterTo(HashSet()) { it.key !in seen }
        }
        container.rewards.markSeen(id, now.unlocked)
    }
    RewardsContent(
        g = g,
        look = look,
        newBadges = newOnOpen.orEmpty(),
        actions = RewardsActions(
            onBack = onBack,
            onSelectLook = { l -> if (pid != null) scope.launch { container.rewards.setLook(pid, l) } },
        ),
    )
}

@Composable
fun RewardsContent(g: Gamification?, look: Look, newBadges: Set<Badge>, actions: RewardsActions) {
    var open by remember { mutableStateOf<Badge?>(null) }
    ScreenScaffold(title = stringResource(R.string.rewards_title), topLevel = false, onBack = actions.onBack) { pad ->
        if (g != null) {
            LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { StreakSummary(g) }
                item {
                    Panel(title = stringResource(R.string.looks_title)) {
                        Text(
                            stringResource(R.string.looks_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LooksPicker(g, look, actions.onSelectLook)
                    }
                }
                items(BadgeGroup.entries.toList(), key = { it.name }) { group ->
                    val states = g.badges.filter { it.badge.group == group }
                    Panel(
                        title = stringResource(badgeGroupRes(group)),
                        trailing = {
                            Text(
                                "${states.count { it.unlocked }} / ${states.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    ) {
                        BadgeGrid(states, isNew = { it in newBadges }, onClick = { open = it })
                    }
                }
            }
        }
    }
    val shown = open
    if (g != null && shown != null) BadgeDialog(g.state(shown)) { open = null }
}

@Composable
private fun StreakSummary(g: Gamification) {
    val s = g.streak
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StreakNumber(s.days, 64.dp, color = if (s.alive) AppTheme.colors.brand else MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(plural(R.plurals.streak_label, s.days), style = MaterialTheme.typography.titleMedium)
                if (s.best > 0) {
                    Text(
                        plural(R.plurals.streak_best_days, s.best),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Pill(stringResource(R.string.badges_count, g.unlocked.size, g.badges.size), MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(streakMessage(s, g.today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        WeekDots(g, Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.streak_rule),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BadgeDialog(state: BadgeState, onDismiss: () -> Unit) {
    val b = state.badge
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { BadgeMedal(state, diameter = 72.dp) },
        title = { Text(stringResource(badgeNameRes(b)), textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(badgeDescRes(b)), textAlign = TextAlign.Center)
                val at = state.unlockedAt
                Text(
                    when {
                        at != null -> stringResource(R.string.badge_earned_on, fmtShortDate(at))
                        b.binary -> stringResource(R.string.badge_locked)
                        else -> badgeProgress(state)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                val look = Look.entries.firstOrNull { it.unlockedBy == b }
                if (look != null) {
                    Text(
                        stringResource(R.string.badge_unlocks_look, stringResource(lookNameRes(look))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
