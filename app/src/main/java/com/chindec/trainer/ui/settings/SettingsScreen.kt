package com.chindec.trainer.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.AppSettings
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.domain.DecoderConfig
import com.chindec.trainer.domain.Endianness
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.components.IntField
import com.chindec.trainer.ui.components.LabeledSwitch
import com.chindec.trainer.ui.components.NumberField
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import com.chindec.trainer.ui.components.fmt
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer, onOpenInspector: () -> Unit) {
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val profilesFlow = remember { container.repo.observeProfiles() }
    val gripsFlow = remember { container.repo.observeGrips() }
    val profiles by profilesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val grips by gripsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    fun update(f: (AppSettings) -> AppSettings) {
        scope.launch { container.settings.update(f) }
    }
    fun updateDecoder(f: (DecoderConfig) -> DecoderConfig) = update { it.copy(decoder = f(it.decoder)) }

    var editProfile by remember { mutableStateOf<ProfileEntity?>(null) }
    var editGrip by remember { mutableStateOf<GripEntity?>(null) }

    ScreenScaffold(title = "Settings", topLevel = true) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard("Profiles (body weight for % BW)") {
                    profiles.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = p.id == settings.activeProfileId || (profiles.none { it.id == settings.activeProfileId } && p == profiles.first()),
                                onClick = { update { it.copy(activeProfileId = p.id) } },
                            )
                            Text("${p.name} · ${fmt(p.bodyWeightKg)} kg", Modifier.weight(1f))
                            IconButton(onClick = { editProfile = p }) { Icon(Icons.Filled.Edit, "Edit profile") }
                            if (profiles.size > 1) {
                                IconButton(onClick = { scope.launch { container.repo.deleteProfile(p) } }) {
                                    Icon(Icons.Filled.Delete, "Delete profile")
                                }
                            }
                        }
                    }
                    OutlinedButton(onClick = { editProfile = ProfileEntity(name = "", bodyWeightKg = 70.0) }) { Text("Add profile") }
                }
            }
            item {
                SectionCard("Grip types") {
                    grips.forEach { g ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${g.name} (${g.localName})")
                                Text("${g.fingers} fingers · ${g.edgeMm} mm · ${g.description}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { editGrip = g }) { Icon(Icons.Filled.Edit, "Edit grip") }
                        }
                    }
                    OutlinedButton(onClick = { editGrip = GripEntity(name = "") }) { Text("Add grip") }
                }
            }
            item {
                SectionCard("Force sensor (WH-C06 / IF_B7)") {
                    Text(
                        "Source: " + (settings.selectedDeviceAddress?.let { "selected device $it" }
                            ?: "auto – first device whose name contains \"${settings.decoder.deviceNameFilter}\""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = onOpenInspector, modifier = Modifier.fillMaxWidth()) { Text("Open raw BLE hex inspector") }
                    if (settings.selectedDeviceAddress != null) {
                        OutlinedButton(onClick = { update { it.copy(selectedDeviceAddress = null) } }) { Text("Back to auto device") }
                    }
                }
            }
            item { DecoderCard(settings.decoder, ::updateDecoder, onClearTare = container.force::clearTare) }
            item {
                SectionCard("Test analysis") {
                    val a = settings.analysis
                    NumberField("Pull start/end threshold kg", a.startThresholdKg, { v -> update { it.copy(analysis = it.analysis.copy(startThresholdKg = v)) } }, Modifier.fillMaxWidth())
                    NumberField("Ignore initial ramp s (sustained avg)", a.rampIgnoreSec, { v -> update { it.copy(analysis = it.analysis.copy(rampIgnoreSec = v)) } }, Modifier.fillMaxWidth())
                    NumberField("Hold window s (0 = until release)", a.holdWindowSec, { v -> update { it.copy(analysis = it.analysis.copy(holdWindowSec = v)) } }, Modifier.fillMaxWidth())
                    NumberField("Ignore release tail s", a.tailIgnoreSec, { v -> update { it.copy(analysis = it.analysis.copy(tailIgnoreSec = v)) } }, Modifier.fillMaxWidth())
                }
            }
            item {
                SectionCard("Cues") {
                    LabeledSwitch("Sound (beeps)", settings.soundEnabled, { v -> update { it.copy(soundEnabled = v) } })
                    LabeledSwitch("Vibration", settings.hapticsEnabled, { v -> update { it.copy(hapticsEnabled = v) } })
                    LabeledSwitch(
                        "Extra weak-side set by default",
                        settings.extraWeakSet,
                        { v -> update { it.copy(extraWeakSet = v) } },
                        supporting = "When L/R asymmetry > 10%",
                    )
                    IntField("Countdown s", settings.countdownSec, { v -> update { it.copy(countdownSec = v.coerceIn(1, 10)) } }, Modifier.fillMaxWidth(), min = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { container.cues.holdStart() }) { Text("Test beep") }
                        OutlinedButton(onClick = { container.cues.restDone() }) { Text("Test rest cue") }
                    }
                }
            }
        }
    }

    editProfile?.let { p ->
        ProfileDialog(p, onDismiss = { editProfile = null }) { name, bw ->
            scope.launch {
                if (p.id == 0L) {
                    val id = container.repo.addProfile(name, bw)
                    container.settings.update { it.copy(activeProfileId = id) }
                } else {
                    container.repo.updateProfile(p.copy(name = name, bodyWeightKg = bw))
                }
            }
            editProfile = null
        }
    }
    editGrip?.let { g ->
        GripDialog(g, onDismiss = { editGrip = null }, onArchive = if (g.id != 0L && !g.isPreset) {
            { scope.launch { container.repo.updateGrip(g.copy(archived = true)) }; editGrip = null }
        } else {
            null
        }) { updated ->
            scope.launch { if (updated.id == 0L) container.repo.addGrip(updated) else container.repo.updateGrip(updated) }
            editGrip = null
        }
    }
}

@Composable
private fun DecoderCard(d: DecoderConfig, update: ((DecoderConfig) -> DecoderConfig) -> Unit, onClearTare: () -> Unit) {
    SectionCard("Packet decoding") {
        Text(
            "Default WH-C06: bytes 10–11 of the Manufacturer Data payload (after the 2-byte company ID 0x0100), unsigned big-endian ÷ 100 = kg.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField("Byte offset", d.byteOffset, { v -> update { it.copy(byteOffset = v) } }, Modifier.weight(1f))
            IntField("Length (1–4)", d.byteLength, { v -> update { it.copy(byteLength = v.coerceIn(1, 4)) } }, Modifier.weight(1f), min = 1)
        }
        ChipRow(Endianness.entries.toList(), d.endianness, label = { if (it == Endianness.BIG) "Big-endian" else "Little-endian" }, onSelect = { e -> update { it.copy(endianness = e) } })
        LabeledSwitch("Signed value", d.signed, { v -> update { it.copy(signed = v) } })
        LabeledSwitch(
            "Offset counts the 2-byte company ID",
            d.offsetIncludesCompanyId,
            { v -> update { it.copy(offsetIncludesCompanyId = v) } },
            supporting = "Off = Android getManufacturerSpecificData() payload indexing",
        )
        NumberField("Divisor (raw ÷ divisor = kg)", d.divisor, { v -> if (v != 0.0) update { it.copy(divisor = v) } }, Modifier.fillMaxWidth())
        var cidText by remember { mutableStateOf(d.companyIdFilter?.let { "%04X".format(it) } ?: "") }
        LaunchedEffect(d.companyIdFilter) {
            val parsed = cidText.trim().removePrefix("0x").removePrefix("0X").let { if (it.isEmpty()) null else it.toIntOrNull(16) }
            if (parsed != d.companyIdFilter) cidText = d.companyIdFilter?.let { "%04X".format(it) } ?: ""
        }
        OutlinedTextField(
            value = cidText,
            onValueChange = { t ->
                cidText = t
                val clean = t.trim().removePrefix("0x").removePrefix("0X")
                if (clean.isEmpty()) update { it.copy(companyIdFilter = null) }
                else clean.toIntOrNull(16)?.let { id -> if (id in 0..0xFFFF) update { it.copy(companyIdFilter = id) } }
            },
            label = { Text("Preferred company ID (hex, blank = first entry)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        var nameText by remember { mutableStateOf(d.deviceNameFilter) }
        LaunchedEffect(d.deviceNameFilter) { if (nameText != d.deviceNameFilter) nameText = d.deviceNameFilter }
        OutlinedTextField(
            value = nameText,
            onValueChange = { t -> nameText = t; update { it.copy(deviceNameFilter = t) } },
            label = { Text("Auto-select device name contains") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Min kg", d.minKg, { v -> update { it.copy(minKg = v) } }, Modifier.weight(1f), allowNegative = true)
            NumberField("Max kg", d.maxKg, { v -> update { it.copy(maxKg = v) } }, Modifier.weight(1f))
        }
        NumberField("Spike filter kg (0 = off)", d.spikeThresholdKg, { v -> update { it.copy(spikeThresholdKg = v) } }, Modifier.fillMaxWidth())
        LabeledSwitch("Reject sentinel values (0xFFFF…)", d.rejectSentinels, { v -> update { it.copy(rejectSentinels = v) } })
        NumberField("Tare / zero offset kg", d.tareKg, { v -> update { it.copy(tareKg = v) } }, Modifier.fillMaxWidth(), allowNegative = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClearTare) { Text("Clear tare") }
            OutlinedButton(onClick = { update { DecoderConfig(tareKg = it.tareKg) } }) { Text("Reset WH-C06 defaults") }
        }
    }
}

@Composable
private fun ProfileDialog(p: ProfileEntity, onDismiss: () -> Unit, onSave: (String, Double) -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var bw by remember { mutableStateOf(p.bodyWeightKg) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (p.id == 0L) "New profile" else "Edit profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                NumberField("Body weight kg", bw, { bw = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.ifBlank { "Climber" }, bw) }, enabled = bw > 0) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GripDialog(g: GripEntity, onDismiss: () -> Unit, onArchive: (() -> Unit)?, onSave: (GripEntity) -> Unit) {
    var name by remember { mutableStateOf(g.name) }
    var local by remember { mutableStateOf(g.localName) }
    var desc by remember { mutableStateOf(g.description) }
    var fingers by remember { mutableStateOf(g.fingers) }
    var edge by remember { mutableStateOf(g.edgeMm) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (g.id == 0L) "New grip" else "Edit grip") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(local, { local = it }, label = { Text("Local name") }, singleLine = true)
                OutlinedTextField(desc, { desc = it }, label = { Text("Description") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntField("Fingers", fingers, { fingers = it }, Modifier.weight(1f), min = 1)
                    IntField("Edge mm", edge, { edge = it }, Modifier.weight(1f), min = 1)
                }
                if (onArchive != null) TextButton(onClick = onArchive) { Text("Remove grip") }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(g.copy(name = name.trim(), localName = local.trim(), description = desc.trim(), fingers = fingers, edgeMm = edge)) },
                enabled = name.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
