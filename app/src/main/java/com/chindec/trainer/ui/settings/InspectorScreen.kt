package com.chindec.trainer.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LivePacket
import com.chindec.trainer.ble.SeenDevice
import com.chindec.trainer.data.AppSettings
import com.chindec.trainer.domain.DecodeResult
import com.chindec.trainer.domain.DecoderConfig
import com.chindec.trainer.domain.Endianness
import com.chindec.trainer.domain.ForceDecoder
import com.chindec.trainer.domain.toHex
import com.chindec.trainer.ui.components.ConnectionBanner
import com.chindec.trainer.ui.components.KeepScreenOn
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.linkTitle
import com.chindec.trainer.ui.components.rejectText
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.launch

class InspectorActions(
    val updateDecoder: ((DecoderConfig) -> DecoderConfig) -> Unit = {},
    val selectDevice: (String?) -> Unit = {},
)

@Composable
fun InspectorScreen(container: AppContainer, onBack: () -> Unit) {
    val link by container.force.link.collectAsStateWithLifecycle()
    val packet by container.force.lastPacket.collectAsStateWithLifecycle()
    val devices by container.scanner.devices.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    KeepScreenOn()
    InspectorContent(
        link = link,
        packet = packet,
        devices = devices,
        settings = settings,
        onBack = onBack,
        actions = InspectorActions(
            updateDecoder = { f -> scope.launch { container.settings.update { it.copy(decoder = f(it.decoder)) } } },
            selectDevice = { a -> scope.launch { container.settings.update { it.copy(selectedDeviceAddress = a) } } },
        ),
    )
}

@Composable
fun InspectorContent(
    link: LinkState,
    packet: LivePacket?,
    devices: List<SeenDevice>,
    settings: AppSettings,
    onBack: () -> Unit,
    actions: InspectorActions,
) {
    val cfg = settings.decoder
    ScreenScaffold(title = stringResource(R.string.inspector_title), topLevel = false, onBack = onBack, showProfile = false) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ConnectionBanner(link) }
            item {
                Panel(title = stringResource(R.string.source)) {
                    Text(linkTitle(link) + " · " + stringResource(R.string.rate_hz, fmt(link.sampleRateHz, 1)), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        settings.selectedDeviceAddress?.let { stringResource(R.string.source_fixed, it) }
                            ?: stringResource(R.string.source_auto, cfg.deviceNameFilter),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (settings.selectedDeviceAddress != null) {
                        OutlinedButton(onClick = { actions.selectDevice(null) }) { Text(stringResource(R.string.use_auto)) }
                    }
                }
            }
            if (packet == null) {
                item { Text(stringResource(R.string.inspector_no_packet), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item { PacketPanel(packet) }
                packet.entry?.let { entry ->
                    item {
                        Panel(title = stringResource(R.string.payload_android)) {
                            val hl = if (cfg.offsetIncludesCompanyId) cfg.byteOffset - 2 else cfg.byteOffset
                            HexGrid(entry.data, hl until hl + cfg.byteLength)
                        }
                    }
                    item {
                        Panel(title = stringResource(R.string.payload_full)) {
                            val full = ForceDecoder.withCompanyIdHeader(entry.companyId, entry.data)
                            val hl = if (cfg.offsetIncludesCompanyId) cfg.byteOffset else cfg.byteOffset + 2
                            HexGrid(full, hl until hl + cfg.byteLength)
                        }
                    }
                    item {
                        Panel(title = stringResource(R.string.offset_finder, fmt(cfg.divisor, 0))) {
                            Text(stringResource(R.string.offset_finder_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val data = entry.data
                            for (i in 0 until data.size - 1) {
                                val be = ForceDecoder.readRaw(data, i, 2, Endianness.BIG, false) ?: continue
                                val le = ForceDecoder.readRaw(data, i, 2, Endianness.LITTLE, false) ?: continue
                                val selected = !cfg.offsetIncludesCompanyId && cfg.byteOffset == i && cfg.byteLength == 2
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(if (selected) AppTheme.colors.good.copy(alpha = 0.2f) else Color.Transparent, RoundedCornerShape(6.dp)),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("[$i]", fontFamily = FontFamily.Monospace, modifier = Modifier.width(44.dp))
                                    TextButton(onClick = {
                                        actions.updateDecoder { it.copy(byteOffset = i, byteLength = 2, endianness = Endianness.BIG, signed = false, offsetIncludesCompanyId = false) }
                                    }) { Text("BE " + fmt(be / cfg.divisor, 2), fontFamily = FontFamily.Monospace) }
                                    TextButton(onClick = {
                                        actions.updateDecoder { it.copy(byteOffset = i, byteLength = 2, endianness = Endianness.LITTLE, signed = false, offsetIncludesCompanyId = false) }
                                    }) { Text("LE " + fmt(le / cfg.divisor, 2), fontFamily = FontFamily.Monospace) }
                                }
                            }
                        }
                    }
                }
                packet.packet.rawRecord?.let { raw ->
                    item {
                        Panel(title = stringResource(R.string.raw_record, raw.size)) {
                            Text(raw.toHex(), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
            }
            item { Text(stringResource(R.string.nearby_devices), style = MaterialTheme.typography.titleMedium) }
            if (devices.isEmpty()) item { Text(stringResource(R.string.nothing_seen), style = MaterialTheme.typography.bodySmall) }
            items(devices, key = { it.address }) { d ->
                DeviceRow(d, selected = d.address == settings.selectedDeviceAddress || d.address == link.address) { actions.selectDevice(d.address) }
            }
        }
    }
}

@Composable
private fun PacketPanel(p: LivePacket) {
    Panel(title = stringResource(R.string.live_packet)) {
        Text(stringResource(R.string.packet_name, p.packet.name ?: "–"), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.packet_address, p.packet.address), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        Text(stringResource(R.string.packet_rssi, p.packet.rssi), style = MaterialTheme.typography.bodySmall)
        Text(
            stringResource(
                R.string.packet_cid,
                p.entry?.let { "0x%04X".format(it.companyId) } ?: "–",
                p.entry?.data?.size ?: 0,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        when (val d = p.decode) {
            is DecodeResult.Ok -> Text(
                stringResource(R.string.decoded_ok, d.raw.toString(), fmt(d.grossKg, 2), fmt(d.netKg, 2)),
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.good,
            )
            is DecodeResult.Rejected -> Text(
                stringResource(R.string.decoded_rejected, rejectText(d.reason, d.valueKg)),
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.bad,
            )
        }
        p.entry?.data?.let { data ->
            if (data.size > 14) {
                val b = data[14].toInt() and 0xFF
                Text(stringResource(R.string.byte14, b shr 4, b and 0x0F), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DeviceRow(d: SeenDevice, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) AppTheme.colors.good.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer
    Column(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(12.dp),
    ) {
        val isScale = d.name?.contains(DecoderConfig.WH_C06_NAME, ignoreCase = true) == true
        Text((d.name ?: stringResource(R.string.unnamed)) + if (isScale) "  ← WH-C06" else "", fontWeight = FontWeight.Bold)
        Text(
            "${d.address} · ${d.rssi} dBm · ${d.packetCount} pkts · CID " +
                (if (d.companyIds.isEmpty()) "–" else d.companyIds.joinToString { "0x%04X".format(it) }),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** Hex bytes in rows of 8 with their indices; [highlight] marks the decoded field. */
@Composable
private fun HexGrid(bytes: ByteArray, highlight: IntRange) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        bytes.toList().chunked(8).forEachIndexed { row, chunk ->
            Row {
                Text(
                    "%02d:".format(row * 8),
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(36.dp),
                )
                chunk.forEachIndexed { col, b ->
                    val index = row * 8 + col
                    val hit = index in highlight
                    Column(
                        Modifier.width(36.dp)
                            .background(if (hit) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.Transparent, RoundedCornerShape(4.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("%02X".format(b.toInt() and 0xFF), fontFamily = FontFamily.Monospace, fontWeight = if (hit) FontWeight.Bold else FontWeight.Normal)
                        Text("$index", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
