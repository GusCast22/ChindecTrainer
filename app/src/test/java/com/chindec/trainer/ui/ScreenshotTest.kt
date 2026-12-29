package com.chindec.trainer.ui

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chindec.trainer.R
import com.chindec.trainer.data.AppSettings
import com.chindec.trainer.data.SeedData
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.Kpi
import com.chindec.trainer.domain.Look
import com.chindec.trainer.ui.components.LooksPicker
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.live.LiveActions
import com.chindec.trainer.ui.live.LiveContent
import com.chindec.trainer.ui.progress.ProgressActions
import com.chindec.trainer.ui.progress.ProgressContent
import com.chindec.trainer.ui.progress.RewardsActions
import com.chindec.trainer.ui.progress.RewardsContent
import com.chindec.trainer.ui.progress.RoutineHistoryPanel
import com.chindec.trainer.ui.report.SessionContent
import com.chindec.trainer.ui.settings.BackupPanelContent
import com.chindec.trainer.ui.settings.InspectorActions
import com.chindec.trainer.ui.settings.InspectorContent
import com.chindec.trainer.ui.settings.RemindersPanel
import com.chindec.trainer.ui.theme.ChindecTheme
import com.chindec.trainer.ui.train.RunPhase
import com.chindec.trainer.ui.train.RunnerActions
import com.chindec.trainer.ui.train.RunnerContent
import com.chindec.trainer.ui.train.TrainActions
import com.chindec.trainer.ui.train.TrainContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the main screens with sample data (English + Spanish, dark + light) into
 * app/build/outputs/roborazzi/ — uploaded by CI as the "screenshots" artifact.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = ScreenshotTest.PHONE, application = Application::class)
class ScreenshotTest {
    companion object {
        const val PHONE = "w412dp-h915dp-xhdpi"
        const val TALL = "w412dp-h1500dp-xhdpi"
        const val PHONE_ES = "es-w412dp-h915dp-xhdpi"
        const val TALL_ES = "es-w412dp-h1500dp-xhdpi"
    }

    @get:Rule val compose = createComposeRule()

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun shot(
        name: String,
        dark: Boolean = true,
        chrome: Chrome = Fixtures.chrome,
        look: Look = Look.SLATE,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ChindecTheme(darkTheme = dark, look = look) {
                CompositionLocalProvider(LocalChrome provides chrome) { content() }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun Train() {
        TrainContent(Fixtures.alex.name, Fixtures.rows(), Fixtures.summaries(), Fixtures.link, TrainActions(), Fixtures.NOW)
    }

    @Test @Config(qualifiers = TALL)
    fun train_dark() = shot("01_train") { Train() }

    @Test
    fun train_light() = shot("02_train_light", dark = false) { Train() }

    @Test
    fun train_new_user() = shot("03_train_new_user", chrome = Chrome(Fixtures.searching, listOf(Fixtures.alex, Fixtures.sam), Fixtures.sam)) {
        TrainContent(
            Fixtures.sam.name, Fixtures.rows(BaselineSet()), Fixtures.summaries(BaselineSet()), Fixtures.searching,
            TrainActions(), Fixtures.NOW,
        )
    }

    @Test @Config(qualifiers = TALL)
    fun runner_setup() {
        val state = Fixtures.runnerSetup(ctx)
        shot("04_runner_setup") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_hold() {
        val (state, live) = Fixtures.runnerHold(ctx)
        shot("05_runner_hold") { RunnerContent(state, live, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_rest() {
        val state = Fixtures.runnerRest(ctx)
        shot("06_runner_rest") { RunnerContent(state, 0.3, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_max_test() {
        val (state, live) = Fixtures.maxTestHold(ctx)
        shot("07_runner_max_test") { RunnerContent(state, live, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL)
    fun runner_summary() {
        val state = Fixtures.maxTestDone(ctx)
        shot("08_runner_summary") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_setup_warmup() {
        val state = Fixtures.runnerSetup(ctx, SeedData.WARMUP)
        shot("18_runner_setup_warmup") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    /** Straight after the warm-up routine: the session's own warm-up starts switched off. */
    @Test
    fun runner_setup_warm() {
        val state = Fixtures.runnerSetup(ctx, warmGrips = mainGrips())
        shot("19_runner_setup_warm") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = PHONE_ES)
    fun runner_setup_warm_es() {
        val state = Fixtures.runnerSetup(ctx, warmGrips = mainGrips())
        shot("29_runner_setup_warm_es", dark = false) { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    private fun mainGrips(): Set<Long> = Fixtures.grips.filter { it.presetKey in SeedData.MAIN_GRIPS }.map { it.id }.toSet()

    @Test @Config(qualifiers = TALL)
    fun runner_setup_two_fingers() {
        val state = Fixtures.runnerSetup(ctx, SeedData.STRENGTH_TWO)
        shot("12_runner_setup_two_fingers") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_hold_no_max() {
        val (state, live) = Fixtures.runnerHoldNoMax(ctx)
        shot("13_runner_hold_no_max") { RunnerContent(state, live, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_hold_light() {
        val (state, live) = Fixtures.runnerHold(ctx)
        shot("16_runner_hold_light", dark = false) { RunnerContent(state, live, Fixtures.link, RunnerActions()) }
    }

    @Test
    fun runner_countdown() {
        val (state, _) = Fixtures.runnerHold(ctx)
        val ready = state.copy(phase = RunPhase.COUNTDOWN, phaseTotalMs = 5_000L, phaseRemainingMs = 3_400L, repPeakKg = 0.0)
        shot("17_runner_countdown") { RunnerContent(ready, 0.1, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL)
    fun train_two_fingers() = shot("14_train_two_fingers") {
        val b = Fixtures.baselinesWithTwoFingers
        TrainContent(Fixtures.alex.name, Fixtures.rows(b), Fixtures.summaries(b), Fixtures.link, TrainActions(), Fixtures.NOW)
    }

    @Test @Config(qualifiers = TALL)
    fun live() {
        val (state, trace) = Fixtures.live()
        shot("09_live") {
            LiveContent(state, 0.2, trace, Fixtures.grips, Fixtures.baselines, Fixtures.BW, Fixtures.link, LiveActions())
        }
    }

    @Test @Config(qualifiers = TALL)
    fun progress() = shot("10_progress") {
        val h = Fixtures.history
        ProgressContent(Fixtures.rows(), Fixtures.grips, h.sessions, h.pulls, Fixtures.routines, ProgressActions(), Fixtures.NOW, past = Fixtures.past)
    }

    @Test @Config(qualifiers = TALL)
    fun inspector() = shot("11_inspector") {
        InspectorContent(Fixtures.link, Fixtures.packet, Fixtures.devices, AppSettings(), {}, InspectorActions())
    }

    @Composable
    private fun Backup() {
        ScreenScaffold(title = stringResource(R.string.tab_settings)) { pad ->
            Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BackupPanelContent(lastBackupAt = Fixtures.NOW - 3 * 86_400_000L, busy = false, onRestore = {}, onBackup = {})
                BackupPanelContent(lastBackupAt = 0L, busy = true, onRestore = {}, onBackup = {})
            }
        }
    }

    @Test
    fun backup() = shot("15_backup") { Backup() }

    // ---------------------------------------------------------------- rewards

    /** New badges the user hasn't looked at yet. */
    private val unseen = setOf(Badge.GAIN_10, Badge.EARLY_BIRD)

    @Composable
    private fun TrainWithStreak() {
        TrainContent(
            Fixtures.alex.name, Fixtures.rows(), Fixtures.summaries(), Fixtures.link, TrainActions(), Fixtures.NOW,
            gamification = Fixtures.gamification, newBadges = unseen.size,
        )
    }

    @Composable
    private fun ProgressWithStats() {
        val h = Fixtures.history
        ProgressContent(
            Fixtures.rows(), Fixtures.grips, h.sessions, h.pulls, Fixtures.routines, ProgressActions(), Fixtures.NOW,
            gamification = Fixtures.gamification, newBadges = unseen.size, past = Fixtures.past,
        )
    }

    @Composable
    private fun Reminders(allowed: Boolean) {
        ScreenScaffold(title = stringResource(R.string.tab_settings)) { pad ->
            Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RemindersPanel(AppSettings(), allowed = allowed, onUpdate = {}, onAllow = {})
                Panel(title = stringResource(R.string.look_title)) {
                    Text(stringResource(R.string.looks_hint), style = MaterialTheme.typography.bodySmall)
                    LooksPicker(Fixtures.gamification, Look.SLATE, onSelect = {})
                }
            }
        }
    }

    @Test @Config(qualifiers = TALL)
    fun train_streak() = shot("30_train_streak") { TrainWithStreak() }

    @Test @Config(qualifiers = TALL)
    fun progress_stats() = shot("31_progress_stats") { ProgressWithStats() }

    @Test @Config(qualifiers = TALL)
    fun rewards() = shot("32_rewards") { RewardsContent(Fixtures.gamification, Look.SLATE, unseen, RewardsActions()) }

    @Test @Config(qualifiers = TALL)
    fun celebration() {
        val state = Fixtures.maxTestRewards(ctx)
        shot("33_celebration") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL)
    fun reminders() = shot("34_reminders") { Reminders(allowed = false) }

    @Test
    fun train_sandstone_light() = shot("35_train_sandstone_light", dark = false, look = Look.SANDSTONE) { TrainWithStreak() }

    @Test
    fun train_basalt() = shot("36_train_basalt", look = Look.BASALT) { TrainWithStreak() }

    @Test
    fun progress_conglomerate_light() = shot("37_progress_conglomerate_light", dark = false, look = Look.CONGLOMERATE) {
        ProgressWithStats()
    }

    // ---------------------------------------------------------------- session report

    @Test @Config(qualifiers = TALL)
    fun runner_report() {
        val state = Fixtures.maxHoldsDone(ctx)
        shot("42_runner_report") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL_ES)
    fun runner_report_es() {
        // A heavy day: under every target, so the report says what to do about it.
        val state = Fixtures.maxHoldsDone(ctx, offKg = -2.6)
        shot("43_runner_report_es", dark = false) { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL)
    fun session() {
        val s = Fixtures.lastMaxHolds
        shot("44_session") { SessionContent(s, Fixtures.pullsOf(s), Fixtures.past, Fixtures.grips, Fixtures.routines) }
    }

    @Test @Config(qualifiers = TALL_ES)
    fun session_test_es() {
        val s = Fixtures.lastTest
        shot("45_session_test_es", dark = false) { SessionContent(s, Fixtures.pullsOf(s), Fixtures.past, Fixtures.grips, Fixtures.routines) }
    }

    @Composable
    private fun RoutineHistory(kpi: Kpi = Kpi.FORCE) {
        ScreenScaffold(title = stringResource(R.string.tab_progress)) { pad ->
            Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RoutineHistoryPanel(
                    Fixtures.past, Fixtures.history.sessions, Fixtures.routines, onOpenSession = {},
                    initialRoutineId = Fixtures.routineId(SeedData.MAX_HOLDS), initialKpi = kpi,
                )
            }
        }
    }

    @Test
    fun routine_history() = shot("46_routine_history") { RoutineHistory() }

    @Test @Config(qualifiers = PHONE_ES)
    fun routine_history_es() = shot("47_routine_history_es", dark = false) { RoutineHistory() }

    @Test @Config(qualifiers = PHONE)
    fun routine_history_accuracy() = shot("48_routine_history_accuracy") { RoutineHistory(Kpi.ACCURACY) }

    @Test @Config(qualifiers = PHONE_ES)
    fun routine_history_accuracy_es() = shot("49_routine_history_accuracy_es", dark = false) { RoutineHistory(Kpi.ACCURACY) }

    // ---------------------------------------------------------------- Spanish

    @Test @Config(qualifiers = TALL_ES)
    fun train_es() = shot("21_train_es") { Train() }

    @Test @Config(qualifiers = PHONE_ES)
    fun runner_hold_es() {
        val (state, live) = Fixtures.runnerHold(ctx)
        shot("22_runner_hold_es") { RunnerContent(state, live, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL_ES)
    fun runner_setup_es() {
        val state = Fixtures.runnerSetup(ctx, SeedData.INTERMITTENT)
        shot("23_runner_setup_es") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL_ES)
    fun live_es() {
        val (state, trace) = Fixtures.live()
        shot("24_live_es") {
            LiveContent(state, 0.2, trace, Fixtures.grips, Fixtures.baselines, Fixtures.BW, Fixtures.link, LiveActions())
        }
    }

    @Test @Config(qualifiers = TALL_ES)
    fun progress_es() = shot("25_progress_es") {
        val h = Fixtures.history
        ProgressContent(Fixtures.rows(), Fixtures.grips, h.sessions, h.pulls, Fixtures.routines, ProgressActions(), Fixtures.NOW, past = Fixtures.past)
    }

    @Test @Config(qualifiers = PHONE_ES)
    fun runner_summary_es() {
        val state = Fixtures.maxTestDone(ctx)
        shot("26_runner_summary_es") { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = PHONE_ES)
    fun backup_es() = shot("27_backup_es", dark = false) { Backup() }

    @Test @Config(qualifiers = TALL_ES)
    fun rewards_es() = shot("38_rewards_es", dark = false) { RewardsContent(Fixtures.gamification, Look.SLATE, unseen, RewardsActions()) }

    @Test @Config(qualifiers = TALL_ES)
    fun celebration_es() {
        val state = Fixtures.maxTestRewards(ctx)
        shot("39_celebration_es", dark = false) { RunnerContent(state, 0.2, Fixtures.link, RunnerActions()) }
    }

    @Test @Config(qualifiers = TALL_ES)
    fun progress_stats_es() = shot("40_progress_stats_es") { ProgressWithStats() }

    @Test @Config(qualifiers = PHONE_ES)
    fun train_streak_es() = shot("41_train_streak_es", dark = false) { TrainWithStreak() }

    @Test @Config(qualifiers = PHONE_ES)
    fun runner_rest_es() {
        val state = Fixtures.runnerRest(ctx)
        shot("28_runner_rest_es", dark = false) { RunnerContent(state, 0.3, Fixtures.link, RunnerActions()) }
    }
}
