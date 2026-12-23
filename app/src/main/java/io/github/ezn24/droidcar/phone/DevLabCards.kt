package io.github.ezn24.droidcar.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.aa.transport.UsbProbeSniffer
import io.github.ezn24.droidcar.audio.AudioGain
import io.github.ezn24.droidcar.phone.ui.Defaults
import io.github.ezn24.droidcar.phone.ui.InfoRow
import io.github.ezn24.droidcar.phone.ui.PillButton
import io.github.ezn24.droidcar.phone.ui.PillTone
import io.github.ezn24.droidcar.phone.ui.SegmentedChoice
import io.github.ezn24.droidcar.phone.ui.SettingsGroup
import io.github.ezn24.droidcar.phone.ui.SettingsSliderItem
import io.github.ezn24.droidcar.phone.ui.SettingsSwitchItem
import io.github.ezn24.droidcar.phone.ui.SurfaceCard
import io.github.ezn24.droidcar.util.DevOptionsPrefs
import io.github.ezn24.droidcar.util.IssueReport
import kotlin.math.roundToInt

/**
 * Developer & Test Suite card for comparing Call Audio Mode A (Projection) vs Mode B (Native BT HFP)
 * and toggling optional No-Shizuku mode.
 */
@Composable
fun CallAndShizukuDevSection(model: PhoneUiModel) {
    val context = LocalContext.current
    var callMode by remember { mutableStateOf(DevOptionsPrefs.callAudioMode(context)) }
    var micGainDb by remember { mutableStateOf(AudioGain.micGainDb) }
    var callHistory by remember { mutableStateOf(DevOptionsPrefs.callVerdictHistory(context)) }
    var noShizuku by remember { mutableStateOf(DevOptionsPrefs.noShizukuMode(context)) }
    var benchServer by remember { mutableStateOf(DevOptionsPrefs.benchServerEnabled(context)) }
    val isModeB = callMode == DevOptionsPrefs.CallAudioMode.MODE_B_BT_HFP

    Column(verticalArrangement = Arrangement.spacedBy(Defaults.SpaceSmall)) {
        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Call Audio Method (A / B)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val modes = DevOptionsPrefs.CallAudioMode.entries
                SegmentedChoice(
                    options = modes.map { it.shortLabel },
                    selected = modes.indexOf(callMode),
                    onSelect = { idx ->
                        val picked = modes[idx]
                        callMode = picked
                        DevOptionsPrefs.setCallAudioMode(context, picked)
                        model.snack("Call audio: ${picked.label}")
                    },
                    modifier = Modifier.testTag("call_mode_ab_selector"),
                )
                InfoRow("Active", callMode.label)
                Text(
                    callMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Android Auto already leaves calls on car Bluetooth. This toggle switches CarPlay calls & AA mic takeover during calls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A cleaner", "B cleaner", "Same", "Issue").forEach { verdict ->
                        PillButton(
                            text = verdict,
                            onClick = {
                                val entry = "${callMode.shortLabel} active -> $verdict"
                                DevOptionsPrefs.recordCallVerdict(context, entry)
                                callHistory = DevOptionsPrefs.callVerdictHistory(context)
                                model.snack("Saved call verdict: $verdict")
                            },
                            tone = PillTone.Tonal,
                            modifier = Modifier.weight(1f).testTag("call_verdict_${verdict.lowercase().replace(" ", "_")}"),
                            height = 48.dp,
                        )
                    }
                }
                if (callHistory.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                            .padding(Defaults.SpaceMedium),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Call A/B Results (${callHistory.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        callHistory.take(4).forEach { line ->
                            Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PillButton(
                            text = "Clear Call Results",
                            onClick = {
                                DevOptionsPrefs.clearCallVerdictHistory(context)
                                callHistory = emptyList()
                            },
                            tone = PillTone.Outlined,
                            height = 48.dp,
                            modifier = Modifier.testTag("clear_call_verdicts_button"),
                        )
                    }
                }
            }
        }

        SettingsSliderItem(
            title = "Call Microphone Gain",
            subtitle =
                if (isModeB) {
                    "Disabled in Mode B — calls use the car's native Bluetooth HFP microphone"
                } else {
                    "Boost car mic uplink (0 to +18 dB) with soft-knee limiter"
                },
            icon = if (isModeB) R.drawable.ic_call_mic_off else R.drawable.ic_call_mic,
            value = micGainDb,
            range = AudioGain.MIC_GAIN_MIN_DB..AudioGain.MIC_GAIN_MAX_DB,
            steps = 0,
            valueText = if (micGainDb < 0.25f) "0 dB" else "+${(micGainDb * 2f).roundToInt() / 2f} dB",
            enabled = !isModeB,
            onChange = { next ->
                val snapped = (next * 2f).roundToInt() / 2f
                micGainDb = snapped
                AudioGain.setMicGainDb(context, snapped)
            },
            modifier = Modifier.fillMaxWidth().testTag("dev_call_mic_gain_slider"),
        )

        SettingsGroup(
            listOf(
                { s ->
                    SettingsSwitchItem(
                        title = "Optional No-Shizuku mode",
                        subtitle =
                            if (noShizuku) {
                                "Enabled — allows AA handshake, USB probe, telemetry & MediaProjection audio without Shizuku (no hidden virtual display/touch)"
                            } else {
                                "Disabled — Shizuku required for full app projection, touch injection & silent audio capture"
                            },
                        checked = noShizuku,
                        onToggle = {
                            noShizuku = it
                            DevOptionsPrefs.setNoShizukuMode(context, it)
                            model.snack(if (it) "No-Shizuku mode enabled" else "Shizuku required again")
                        },
                        icon = R.drawable.ic_shizuku_shield,
                        shape = s,
                        modifier = Modifier.testTag("no_shizuku_mode_switch"),
                    )
                },
                { s ->
                    SettingsSwitchItem(
                        title = "Local ADB bench server",
                        subtitle = "Open @aare_hu abstract socket for desktop head-unit testing on next AA connect (off by default)",
                        checked = benchServer,
                        onToggle = {
                            benchServer = it
                            DevOptionsPrefs.setBenchServerEnabled(context, it)
                            model.snack(if (it) "ADB bench server enabled (next AA connect)" else "ADB bench server disabled")
                        },
                        icon = R.drawable.ic_terminal,
                        shape = s,
                        modifier = Modifier.testTag("dev_bench_server_switch"),
                    )
                },
            ),
        )
    }
}

/**
 * Wired USB & Android Auto handshake sniffer / probe card.
 * Scans USB accessories & host devices and captures passive AAP frame headers + full discovery metadata.
 */
@Composable
fun WiredUsbSnifferSection(model: PhoneUiModel) {
    val context = LocalContext.current
    val probe by UsbProbeSniffer.state.collectAsState()
    var probeOnly by remember { mutableStateOf(DevOptionsPrefs.usbProbeOnly(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(Defaults.SpaceSmall)) {
        SettingsGroup(
            listOf { s ->
                SettingsSwitchItem(
                    title = "USB probe-only mode",
                    subtitle = "On wired USB plug-in, run handshake & discovery sniffing without starting virtual displays",
                    checked = probeOnly,
                    onToggle = {
                        probeOnly = it
                        DevOptionsPrefs.setUsbProbeOnly(context, it)
                        model.snack(if (it) "USB probe-only mode ON" else "USB probe-only mode OFF")
                    },
                    icon = R.drawable.ic_terminal,
                    shape = s,
                    modifier = Modifier.testTag("usb_probe_only_switch"),
                )
            },
        )

        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Transport", probe.activeTransport)
                InfoRow("Stage", probe.handshakeStage)
                if (probe.certOffered.isNotBlank()) {
                    InfoRow(
                        "Cert Offered",
                        "${probe.certOffered} (${if (probe.certGoogleIssued) "Google-issued" else "Self-signed"})",
                    )
                }
                if (probe.certRefusal.isNotBlank()) {
                    InfoRow("Cert Refusal", probe.certRefusal)
                }
                InfoRow(
                    "Frames (RX / TX)",
                    "${probe.totalFramesRx} (${probe.totalBytesRx}B) / ${probe.totalFramesTx} (${probe.totalBytesTx}B)",
                )
                if (probe.headUnitSummary.isNotBlank()) {
                    InfoRow("Head Unit", probe.headUnitSummary)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        text = "Scan USB",
                        onClick = {
                            val snap = UsbProbeSniffer.scanUsb(context)
                            model.snack("Found ${snap.accessories.size} accessory, ${snap.devices.size} device(s)")
                        },
                        tone = PillTone.Primary,
                        modifier = Modifier.weight(1f).testTag("usb_scan_button"),
                        height = 48.dp,
                    )
                    PillButton(
                        text = "Copy",
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("DroidCar USB Probe", UsbProbeSniffer.formatReport()))
                            model.snack("USB probe report copied")
                        },
                        tone = PillTone.Tonal,
                        height = 48.dp,
                        modifier = Modifier.testTag("usb_copy_report_button"),
                    )
                    PillButton(
                        text = "Save",
                        onClick = {
                            val file =
                                IssueReport.writeTempReport(
                                    context,
                                    IssueReport.Kind.BUG,
                                    IssueReport.Fields(
                                        protocol = "Android Auto (USB Probe)",
                                        car = probe.headUnitSummary.ifBlank { "Unknown USB Head Unit" },
                                        logText = UsbProbeSniffer.formatReport(),
                                    ),
                                )
                            model.snack("Saved probe: ${file.name}")
                        },
                        tone = PillTone.Outlined,
                        height = 48.dp,
                        modifier = Modifier.testTag("usb_save_report_button"),
                    )
                }

                if (probe.accessories.isNotEmpty() || probe.devices.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                            .padding(Defaults.SpaceMedium),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (probe.accessories.isNotEmpty()) {
                            Text("USB Accessories (AOA)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            probe.accessories.forEach { acc ->
                                Text(
                                    "• '${acc.manufacturer}' / '${acc.model}' v${acc.version} [AA=${acc.matchesAaFilter}]" +
                                        if (acc.description.isNotBlank()) " desc='${acc.description}'" else "",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        if (probe.devices.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text("USB Devices (Host Mode)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            probe.devices.forEach { dev ->
                                Text(
                                    "• ${dev.vendorIdHex}:${dev.productIdHex} ${dev.manufacturer} ${dev.product} cls=${dev.deviceClass}/${dev.deviceSubclass}/${dev.deviceProtocol} (${dev.interfaceSummary})",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (probe.channels.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                            .padding(Defaults.SpaceMedium),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("Advertised Services (${probe.channels.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        probe.channels.forEach { ch ->
                            Text(
                                "ch=${ch.id} [${ch.kind}] ${ch.detail}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                        .padding(Defaults.SpaceMedium),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("Live Frame & Event Capture", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    if (probe.frames.isEmpty() && probe.notes.isEmpty()) {
                        Text(
                            "Plug in a wired head unit or tap Scan USB to probe AOA strings, cert checks, service discovery, and frame headers.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        probe.notes.take(5).forEach { note ->
                            Text(
                                note,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        probe.frames.takeLast(14).reversed().forEach { fr ->
                            Text(
                                fr.format(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                PillButton(
                    text = "Clear Capture",
                    onClick = { UsbProbeSniffer.clear() },
                    tone = PillTone.Outlined,
                    modifier = Modifier.fillMaxWidth().testTag("usb_clear_button"),
                    height = 48.dp,
                )
            }
        }
    }
}
