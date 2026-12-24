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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.ble.SeenDevice
import com.chindec.trainer.domain.DecodeResult
import com.chindec.trainer.domain.DecoderConfig
import com.chindec.trainer.domain.Endianness
import com.chindec.trainer.domain.ForceDecoder
import com.chindec.trainer.domain.toHex
import com.chindec.trainer.ui.components.KeepScreenOn
import com.chindec.trainer.ui.components.LinkStatusBar
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.theme.ForceColors
import kotlinx.coroutines.launch

@Composable
fun InspectorScreen(container: AppContainer, onBack: () -> Unit) {
    val link by container.force.link.collectAsStateWithLifecycle()
    val packet by container.force.lastPacket.collectAsStateWithLifecycle()
    val devices by container.scanner.devices.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val cfg = settings.decoder
    KeepScreenOn()

    fun updateDecoder(f: (DecoderConfig) -> DecoderConfig) {
        scope.launch { container.settings.update { it.copy(decoder = f(it.decoder)) } }
    }

    ScreenScaffold(title = "Raw BLE hex inspector", topLevel = false, onBack = onBack) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LinkStatusBar(link) }
            item {
                SectionCard("Source") {
                    Text(
                        settings.selectedDeviceAddress?.let { "Selected device: $it" }
                            ?: "Auto: first device whose name contains \"${cfg.deviceNameFilter}\"",
                    )
                    if (settings.selectedDeviceAddress != null) {
                        OutlinedButton(onClick = {
                            scope.launch { container.settings.update { it.copy(selectedDeviceAddress = null) } }
                        }) { Text("Use auto (IF_B7)") }
                    }
                }
            }
            val p = packet
            if (p == null) {
                item { Text("No packet from the active device yet. Switch the scale on, or pick a device below.") }
            } else {
                item {
                    SectionCard("Live packet") {
                        Text("Name: ${p.packet.name ?: "(none)"}")
                        Text("Address: ${p.packet.address}")
                        Text("RSSI: ${p.packet.rssi} dBm · rate ${fmt(link.sampleRateHz, 1)} Hz")
                        Text("Company ID: ${p.entry?.let { "0x%04X".format(it.companyId) } ?: "—"} · payload ${p.entry?.data?.size ?: 0} B")
                        when (val d = p.decode) {
                            is DecodeResult.Ok -> Text(
                                "Decoded: raw ${d.raw} → ${fmt(d.grossKg, 2)} kg gross · ${fmt(d.netKg, 2)} kg net",
                                fontWeight = FontWeight.Bold,
                                color = ForceColors.good,
                            )
                            is DecodeResult.Rejected -> Text("Rejected: ${d.reason}", fontWeight = FontWeight.Bold, color = ForceColors.bad)
                        }
                        p.entry?.data?.let { data ->
                            if (data.size > 14) {
                                val b = data[14].toInt() and 0xFF
                                Text(
                                    "Byte 14 (experimental): status nibble ${b shr 4} · unit nibble ${b and 0x0F}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                p.entry?.let { entry ->
                    item {
                        SectionCard("Payload (company ID excluded, Android indexing)") {
                            val hl = if (cfg.offsetIncludesCompanyId) cfg.byteOffset - 2 else cfg.byteOffset
                            HexGrid(entry.data, hl until hl + cfg.byteLength)
                        }
                    }
                    item {
                        SectionCard("Full AD field (2-byte company ID, little-endian, + payload)") {
                            val full = ForceDecoder.withCompanyIdHeader(entry.companyId, entry.data)
                            val hl = if (cfg.offsetIncludesCompanyId) cfg.byteOffset else cfg.byteOffset + 2
                            HexGrid(full, hl until hl + cfg.byteLength)
                        }
                    }
                    item {
                        SectionCard("Offset finder (uint16 ÷ ${fmt(cfg.divisor, 0)}): tap the row that matches the LCD") {
                            val data = entry.data
                            for (i in 0 until data.size - 1) {
                                val be = ForceDecoder.readRaw(data, i, 2, Endianness.BIG, false) ?: continue
                                val le = ForceDecoder.readRaw(data, i, 2, Endianness.LITTLE, false) ?: continue
                                val selected = !cfg.offsetIncludesCompanyId && cfg.byteOffset == i && cfg.byteLength == 2
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(if (selected) ForceColors.good.copy(alpha = 0.2f) else Color.Transparent, RoundedCornerShape(6.dp))
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("[$i]", fontFamily = FontFamily.Monospace, modifier = Modifier.width(44.dp))
                                    TextButton(onClick = {
                                        updateDecoder { it.copy(byteOffset = i, byteLength = 2, endianness = Endianness.BIG, signed = false, offsetIncludesCompanyId = false) }
                                    }) { Text("BE ${fmt(be / cfg.divisor, 2)}", fontFamily = FontFamily.Monospace) }
                                    TextButton(onClick = {
                                        updateDecoder { it.copy(byteOffset = i, byteLength = 2, endianness = Endianness.LITTLE, signed = false, offsetIncludesCompanyId = false) }
                                    }) { Text("LE ${fmt(le / cfg.divisor, 2)}", fontFamily = FontFamily.Monospace) }
                                }
                            }
                        }
                    }
                }
                p.packet.rawRecord?.let { raw ->
                    item {
                        SectionCard("Raw scan record (${raw.size} B)") {
                            Text(raw.toHex(), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
            }
            item { Text("Nearby BLE devices (tap to use as source)", style = MaterialTheme.typography.titleMedium) }
            if (devices.isEmpty()) item { Text("Nothing seen yet.", style = MaterialTheme.typography.bodySmall) }
            items(devices, key = { it.address }) { d ->
                DeviceRow(d, selected = d.address == settings.selectedDeviceAddress || d.address == link.address) {
                    scope.launch { container.settings.update { it.copy(selectedDeviceAddress = d.address) } }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(d: SeenDevice, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) ForceColors.good.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    Column(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(10.dp),
    ) {
        val isScale = d.name?.contains(DecoderConfig.WH_C06_NAME, ignoreCase = true) == true
        Text(
            (d.name ?: "(unnamed)") + if (isScale) "  ← WH-C06" else "",
            fontWeight = FontWeight.Bold,
        )
        Text(
            "${d.address} · ${d.rssi} dBm · ${d.packetCount} pkts · CID " +
                (if (d.companyIds.isEmpty()) "—" else d.companyIds.joinToString { "0x%04X".format(it) }),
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
