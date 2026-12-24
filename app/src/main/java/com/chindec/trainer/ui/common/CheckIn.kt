package com.chindec.trainer.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.chindec.trainer.R
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.BannerKind
import com.chindec.trainer.ui.components.SegmentedToggle
import com.chindec.trainer.ui.components.freshnessRes
import com.chindec.trainer.ui.components.painAdviceRes
import com.chindec.trainer.ui.components.painRes
import com.chindec.trainer.ui.theme.AppTheme

/** Post-session check-in: condition, finger pain (traffic light) and notes. */
@Stable
class CheckInState(freshness: Freshness? = null, pain: PainStatus? = null, notes: String = "") {
    var freshness by mutableStateOf(freshness)
    var pain by mutableStateOf(pain)
    var notes by mutableStateOf(notes)
}

@Composable
fun CheckInFields(state: CheckInState, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.checkin_condition), style = MaterialTheme.typography.labelLarge)
        SegmentedToggle(
            options = listOf(Freshness.FRESH, Freshness.FATIGUED),
            selected = state.freshness ?: Freshness.FRESH,
            onSelect = { state.freshness = it },
            modifier = Modifier.fillMaxWidth(),
        ) { stringResource(freshnessRes(it)) }
        Text(stringResource(R.string.checkin_pain), style = MaterialTheme.typography.labelLarge)
        val colors = AppTheme.colors
        SegmentedToggle(
            options = listOf(PainStatus.GREEN, PainStatus.AMBER, PainStatus.RED),
            selected = state.pain ?: PainStatus.GREEN,
            onSelect = { state.pain = it },
            modifier = Modifier.fillMaxWidth(),
            color = { p ->
                when (p) {
                    PainStatus.GREEN -> colors.good
                    PainStatus.AMBER -> colors.warn
                    PainStatus.RED -> colors.bad
                }
            },
        ) { stringResource(painRes(it)) }
        val pain = state.pain ?: PainStatus.GREEN
        Banner(
            stringResource(painAdviceRes(pain)),
            kind = when (pain) {
                PainStatus.GREEN -> BannerKind.GOOD
                PainStatus.AMBER -> BannerKind.WARN
                PainStatus.RED -> BannerKind.BAD
            },
        )
        OutlinedTextField(
            value = state.notes,
            onValueChange = { state.notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
    }
}
