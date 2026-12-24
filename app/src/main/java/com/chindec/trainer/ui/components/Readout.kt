package com.chindec.trainer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.domain.StrengthMath

private val tabular = TextStyle(fontFeatureSettings = "tnum")

/** Huge kg number + % body weight, readable at arm's length on the floor. */
@Composable
fun BigForceReadout(
    kg: Double?,
    bodyWeightKg: Double?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    size: TextUnit = 96.sp,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = fmt(kg, 1),
                fontSize = size,
                fontWeight = FontWeight.Black,
                color = color,
                style = tabular,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text("kg", fontSize = 28.sp, modifier = Modifier.padding(bottom = 18.dp), color = color)
        }
        val pct = if (kg != null && bodyWeightKg != null) StrengthMath.pctBodyWeight(kg, bodyWeightKg) else null
        Text(
            text = "${fmt(pct, 0)} % BW",
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = tabular,
        )
    }
}

@Composable
fun MetricPair(label: String, kg: Double?, bodyWeightKg: Double?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${fmt(kg, 1)} kg", fontSize = 30.sp, fontWeight = FontWeight.Black, style = tabular)
        val pct = if (kg != null && bodyWeightKg != null) StrengthMath.pctBodyWeight(kg, bodyWeightKg) else null
        Text("${fmt(pct, 0)} % BW", style = MaterialTheme.typography.titleMedium)
    }
}
