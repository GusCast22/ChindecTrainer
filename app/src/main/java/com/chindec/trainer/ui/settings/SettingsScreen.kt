package com.chindec.trainer.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.BuildConfig
import com.chindec.trainer.R
import com.chindec.trainer.data.AppSettings
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.domain.DecoderConfig
import com.chindec.trainer.domain.Endianness
import com.chindec.trainer.ui.LocalAppActions
import com.chindec.trainer.ui.LocalChrome
import com.chindec.trainer.ui.LocalNav
import com.chindec.trainer.ui.components.IntField
import com.chindec.trainer.ui.components.LabeledSwitch
import com.chindec.trainer.ui.components.LooksPicker
import com.chindec.trainer.ui.components.NumberField
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SegmentedToggle
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.gripDescription
import com.chindec.trainer.ui.components.gripName
import com.chindec.trainer.ui.components.linkDetail
import com.chindec.trainer.ui.components.linkTitle
import com.chindec.trainer.ui.components.parseNum
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(container: AppContainer) {
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val profiles by container.profiles.collectAsStateWithLifecycle()
    val active by container.activeProfile.collectAsStateWithLifecycle()
    val grips by remember { container.repo.observeAllGrips() }.collectAsStateWithLifecycle(emptyList())
    val allowed by container.notificationsAllowed.collectAsStateWithLifecycle()
    val gamification by container.gamification.collectAsStateWithLifecycle()
    val look by container.look.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    val system = LocalAppActions.current
    val link = LocalChrome.current.link
    fun update(f: (AppSettings) -> AppSettings) {
        scope.launch { container.settings.update(f) }
    }
    var editProfile by remember { mutableStateOf<ProfileEntity?>(null) }
    var newProfile by remember { mutableStateOf(false) }
    var editGrip by remember { mutableStateOf<GripEntity?>(null) }
    var newGrip by remember { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(title = stringResource(R.string.tab_settings)) { pad ->
        LazyColumn(
            Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Panel(
                    title = stringResource(R.string.users),
                    trailing = {
                        TextButton(onClick = { newProfile = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text(stringResource(R.string.action_add))
                        }
                    },
                ) {
                    Text(stringResource(R.string.users_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    profiles.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.selectProfile(p.id) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (p.id == active?.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(R.string.body_weight_value, fmt(p.bodyWeightKg, 1)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { editProfile = p }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit)) }
                        }
                    }
                }
            }
            item {
                Panel(
                    title = stringResource(R.string.grips),
                    trailing = {
                        TextButton(onClick = { newGrip = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text(stringResource(R.string.action_add))
                        }
                    },
                ) {
                    grips.forEach { g ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(gripName(g), style = MaterialTheme.typography.bodyLarge)
                                    if (g.isPreset) {
                                        Spacer(Modifier.width(6.dp))
                                        Pill(stringResource(R.string.builtin), MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    gripDescription(g).ifBlank { stringResource(R.string.grip_spec, g.fingers, g.edgeMm) },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!g.isPreset) {
                                IconButton(onClick = { editGrip = g }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit)) }
                            }
                            androidx.compose.material3.Switch(
                                checked = !g.archived,
                                onCheckedChange = { on -> scope.launch { container.repo.updateGrip(g.copy(archived = !on)) } },
                            )
                        }
                    }
                    Text(stringResource(R.string.grips_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Panel(title = stringResource(R.string.training)) {
                    LabeledSwitch(
                        stringResource(R.string.extra_weak_set),
                        settings.extraWeakSet,
                        { v -> update { it.copy(extraWeakSet = v) } },
                        description = stringResource(R.string.extra_weak_set_hint),
                    )
                    IntField(
                        stringResource(R.string.countdown),
                        settings.countdownSec,
                        { v -> update { it.copy(countdownSec = v) } },
                        Modifier.fillMaxWidth(),
                        suffix = "s",
                        min = 3,
                        max = 15,
                    )
                    NumberField(
                        stringResource(R.string.detect_threshold),
                        settings.analysis.startThresholdKg,
                        { v -> if (v > 0) update { it.copy(analysis = it.analysis.copy(startThresholdKg = v)) } },
                        Modifier.fillMaxWidth(),
                        suffix = "kg",
                    )
                    Text(stringResource(R.string.detect_threshold_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Panel(title = stringResource(R.string.cues)) {
                    LabeledSwitch(stringResource(R.string.voice), settings.voiceEnabled, { v -> update { it.copy(voiceEnabled = v) } }, description = stringResource(R.string.voice_hint))
                    LabeledSwitch(stringResource(R.string.beeps), settings.soundEnabled, { v -> update { it.copy(soundEnabled = v) } })
                    LabeledSwitch(stringResource(R.string.vibration), settings.hapticsEnabled, { v -> update { it.copy(hapticsEnabled = v) } })
                }
            }
            item { RemindersPanel(settings, allowed, { f -> update(f) }, system.requestNotifications) }
            item {
                Panel(title = stringResource(R.string.look_title)) {
                    Text(stringResource(R.string.looks_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LooksPicker(
                        gamification,
                        look,
                        onSelect = { l -> active?.id?.let { id -> scope.launch { container.rewards.setLook(id, l) } } },
                    )
                }
            }
            item { BackupPanel(container, settings.lastBackupAt) }
            item {
                Panel(title = stringResource(R.string.scale)) {
                    Text(linkTitle(link), style = MaterialTheme.typography.titleSmall)
                    linkDetail(link)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(
                        settings.selectedDeviceAddress?.let { stringResource(R.string.source_fixed, it) }
                            ?: stringResource(R.string.source_auto, settings.decoder.deviceNameFilter),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(stringResource(R.string.tare_value, fmt(settings.decoder.tareKg, 2)), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = nav.openInspector, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.open_inspector)) }
                        OutlinedButton(onClick = container.force::clearTare, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.clear_tare)) }
                    }
                    if (settings.selectedDeviceAddress != null) {
                        TextButton(onClick = { update { it.copy(selectedDeviceAddress = null) } }) { Text(stringResource(R.string.use_auto)) }
                    }
                }
            }
            item {
                Panel(
                    title = stringResource(R.string.advanced_decoding),
                    onClick = { advanced = !advanced },
                    trailing = {
                        Icon(if (advanced) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    },
                ) {
                    if (!advanced) {
                        Text(stringResource(R.string.advanced_decoding_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        DecoderFields(settings.decoder) { f -> update { it.copy(decoder = f(it.decoder)) } }
                    }
                }
            }
            item {
                Panel(title = stringResource(R.string.about)) {
                    Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.about_evidence), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.about_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (newProfile || editProfile != null) {
        val p = editProfile
        ProfileDialog(
            initial = p,
            canDelete = p != null && profiles.size > 1,
            onDismiss = { newProfile = false; editProfile = null },
            onSave = { name, bw ->
                scope.launch {
                    if (p == null) {
                        val id = container.repo.addProfile(name, bw)
                        container.settings.update { it.copy(activeProfileId = id) }
                    } else {
                        container.repo.updateProfile(p.copy(name = name, bodyWeightKg = bw))
                    }
                }
                newProfile = false
                editProfile = null
            },
            onDelete = {
                if (p != null) scope.launch { container.repo.deleteProfile(p) }
                editProfile = null
            },
        )
    }
    if (newGrip || editGrip != null) {
        val g = editGrip
        GripDialog(
            initial = g,
            onDismiss = { newGrip = false; editGrip = null },
            onSave = { ng ->
                scope.launch { if (g == null) container.repo.addGrip(ng) else container.repo.updateGrip(ng) }
                newGrip = false
                editGrip = null
            },
        )
    }
}

@Composable
private fun DecoderFields(cfg: DecoderConfig, update: ((DecoderConfig) -> DecoderConfig) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField(stringResource(R.string.dec_offset), cfg.byteOffset, { v -> update { it.copy(byteOffset = v) } }, Modifier.weight(1f), max = 64)
            IntField(stringResource(R.string.dec_length), cfg.byteLength, { v -> update { it.copy(byteLength = v) } }, Modifier.weight(1f), min = 1, max = 4)
        }
        SegmentedToggle(listOf(Endianness.BIG, Endianness.LITTLE), cfg.endianness, { e -> update { it.copy(endianness = e) } }, Modifier.fillMaxWidth()) {
            stringResource(if (it == Endianness.BIG) R.string.dec_big_endian else R.string.dec_little_endian)
        }
        LabeledSwitch(stringResource(R.string.dec_signed), cfg.signed, { v -> update { it.copy(signed = v) } })
        LabeledSwitch(
            stringResource(R.string.dec_includes_cid),
            cfg.offsetIncludesCompanyId,
            { v -> update { it.copy(offsetIncludesCompanyId = v) } },
            description = stringResource(R.string.dec_includes_cid_hint),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(stringResource(R.string.dec_divisor), cfg.divisor, { v -> update { it.copy(divisor = v) } }, Modifier.weight(1f))
            HexField(stringResource(R.string.dec_company_id), cfg.companyIdFilter, { v -> update { it.copy(companyIdFilter = v) } }, Modifier.weight(1f))
        }
        var name by remember { mutableStateOf(cfg.deviceNameFilter) }
        // Follow outside changes (Reset) without fighting the user's typing.
        LaunchedEffect(cfg.deviceNameFilter) { if (name.trim() != cfg.deviceNameFilter) name = cfg.deviceNameFilter }
        OutlinedTextField(
            value = name,
            onValueChange = { t -> name = t; update { it.copy(deviceNameFilter = t.trim()) } },
            label = { Text(stringResource(R.string.dec_name_filter)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(stringResource(R.string.dec_min_kg), cfg.minKg, { v -> update { it.copy(minKg = v) } }, Modifier.weight(1f), suffix = "kg")
            NumberField(stringResource(R.string.dec_max_kg), cfg.maxKg, { v -> update { it.copy(maxKg = v) } }, Modifier.weight(1f), suffix = "kg")
        }
        NumberField(stringResource(R.string.dec_spike), cfg.spikeThresholdKg, { v -> update { it.copy(spikeThresholdKg = v) } }, Modifier.fillMaxWidth(), suffix = "kg")
        LabeledSwitch(stringResource(R.string.dec_sentinel), cfg.rejectSentinels, { v -> update { it.copy(rejectSentinels = v) } })
        HorizontalDivider()
        TextButton(onClick = { update { DecoderConfig(tareKg = it.tareKg) } }) { Text(stringResource(R.string.dec_reset), color = AppTheme.colors.warn) }
    }
}

/** Hex company ID ("0100"), empty = any manufacturer entry. */
@Composable
private fun HexField(label: String, value: Int?, onValue: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(value?.let { "%04X".format(it) } ?: "") }
    LaunchedEffect(value) {
        val shown = if (text.isEmpty()) null else text.toIntOrNull(16)
        if (shown != value) text = value?.let { "%04X".format(it) } ?: ""
    }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t.uppercase().filter { it in "0123456789ABCDEF" }.take(4)
            if (text.isEmpty()) onValue(null) else text.toIntOrNull(16)?.let(onValue)
        },
        label = { Text(label) },
        prefix = { Text("0x") },
        singleLine = true,
        modifier = modifier,
    )
}

@Composable
private fun ProfileDialog(
    initial: ProfileEntity?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var bw by remember { mutableStateOf(initial?.bodyWeightKg?.let { fmt(it, 1) } ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val weight = parseNum(bw)
    val valid = name.isNotBlank() && weight != null && weight in 20.0..250.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_user else R.string.edit_user)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                OutlinedTextField(
                    bw,
                    { bw = it },
                    label = { Text(stringResource(R.string.body_weight)) },
                    suffix = { Text("kg") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                )
                Text(stringResource(R.string.body_weight_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (canDelete) {
                    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete_user), color = AppTheme.colors.bad) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), weight ?: 70.0) }, enabled = valid) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_user)) },
            text = { Text(stringResource(R.string.delete_user_text, initial?.name ?: "")) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun GripDialog(initial: GripEntity?, onDismiss: () -> Unit, onSave: (GripEntity) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var local by remember { mutableStateOf(initial?.localName ?: "") }
    var fingers by remember { mutableStateOf(initial?.fingers ?: 4) }
    var edge by remember { mutableStateOf(initial?.edgeMm ?: 20) }
    var desc by remember { mutableStateOf(initial?.description ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_grip else R.string.edit_grip)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                OutlinedTextField(local, { local = it }, label = { Text(stringResource(R.string.grip_alias)) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntField(stringResource(R.string.fingers), fingers, { fingers = it }, Modifier.weight(1f), min = 1, max = 5)
                    IntField(stringResource(R.string.edge), edge, { edge = it }, Modifier.weight(1f), suffix = "mm", min = 1, max = 100)
                }
                OutlinedTextField(desc, { desc = it }, label = { Text(stringResource(R.string.description)) })
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val base = initial ?: GripEntity(name = "", sortOrder = 100)
                    onSave(base.copy(name = name.trim(), localName = local.trim(), fingers = fingers, edgeMm = edge, description = desc.trim()))
                },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
