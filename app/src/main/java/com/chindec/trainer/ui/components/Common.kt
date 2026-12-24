package com.chindec.trainer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LinkStatus
import com.chindec.trainer.ui.LocalAppActions
import com.chindec.trainer.ui.theme.ForceColors

/** Keeps the screen on while this composable is in the composition. */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    topLevel: Boolean,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    }
                },
                actions = actions,
            )
        },
        contentWindowInsets = if (topLevel) WindowInsets(0, 0, 0, 0) else WindowInsets.navigationBars,
        content = content,
    )
}

fun linkColor(status: LinkStatus): Color = when (status) {
    LinkStatus.RECEIVING -> ForceColors.good
    LinkStatus.SCANNING -> ForceColors.warn
    LinkStatus.STALE -> Color(0xFFF57C00)
    LinkStatus.IDLE -> ForceColors.idle
    else -> ForceColors.bad
}

@Composable
fun LinkStatusBar(link: LinkState, modifier: Modifier = Modifier, compact: Boolean = false) {
    val actions = LocalAppActions.current
    val color = linkColor(link.status)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(color, CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                val title = buildString {
                    append(link.status.label)
                    if (link.status == LinkStatus.RECEIVING || link.status == LinkStatus.STALE) {
                        link.deviceName?.let { append(" · ").append(it) }
                        if (link.status == LinkStatus.RECEIVING) append(" · ${fmt(link.sampleRateHz, 1)} Hz")
                        link.rssi?.let { append(" · $it dBm") }
                    }
                }
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                if (!compact) {
                    link.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            when (link.status) {
                LinkStatus.PERMISSION_MISSING -> Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = actions.requestPermissions) { Text("Grant") }
                    TextButton(onClick = actions.openAppSettings) { Text("App settings") }
                }
                LinkStatus.BLUETOOTH_OFF -> TextButton(onClick = actions.enableBluetooth) { Text("Turn on") }
                LinkStatus.SCANNING -> if (link.locationOff) {
                    TextButton(onClick = actions.openLocationSettings) { Text("Location") }
                }
                else -> {}
            }
        }
    }
}

@Composable
fun SectionCard(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
fun <T> ChipRow(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
fun NumberField(
    label: String,
    value: Double,
    onValue: (Double) -> Unit,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
) {
    var text by remember { mutableStateOf(fmtEdit(value)) }
    LaunchedEffect(value) {
        if (text.replace(',', '.').toDoubleOrNull() != value) text = fmtEdit(value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            t.replace(',', '.').toDoubleOrNull()?.let { v -> if (allowNegative || v >= 0) onValue(v) }
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
fun OptionalNumberField(label: String, value: Double?, onValue: (Double?) -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(value?.let { fmtEdit(it) } ?: "") }
    LaunchedEffect(value) {
        if (text.replace(',', '.').toDoubleOrNull() != value) text = value?.let { fmtEdit(it) } ?: ""
    }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            if (t.isBlank()) onValue(null) else t.replace(',', '.').toDoubleOrNull()?.let { if (it > 0) onValue(it) }
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
fun IntField(label: String, value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier, min: Int = 0) {
    var text by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value) { if (text.toIntOrNull() != value) text = value.toString() }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            t.toIntOrNull()?.let { if (it >= min) onValue(it) }
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onChecked: (Boolean) -> Unit, supporting: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
fun Banner(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = color.copy(alpha = 0.2f), shape = RoundedCornerShape(12.dp)) {
        Text(text, Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
    }
}
