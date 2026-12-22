package io.github.ezn24.droidcar.phone

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.SessionController
import io.github.ezn24.droidcar.aa.AndroidAutoController
import io.github.ezn24.droidcar.aa.ClusterProbe
import io.github.ezn24.droidcar.aa.ClusterVideoMirror
import io.github.ezn24.droidcar.airplay.VisibleArea
import io.github.ezn24.droidcar.audio.AudioTestPlayer
import io.github.ezn24.droidcar.input.HidNavigation
import io.github.ezn24.droidcar.input.VehicleButtonPrefs
import io.github.ezn24.droidcar.launcher.settings.DisplayPrefs
import io.github.ezn24.droidcar.launcher.settings.RamDisplayProfile
import io.github.ezn24.droidcar.util.ParkStateGate
import io.github.ezn24.droidcar.phone.ui.Defaults
import io.github.ezn24.droidcar.phone.ui.InfoRow
import io.github.ezn24.droidcar.phone.ui.PillButton
import io.github.ezn24.droidcar.phone.ui.PillTone
import io.github.ezn24.droidcar.phone.ui.SectionTitle
import io.github.ezn24.droidcar.phone.ui.SegmentedChoice
import io.github.ezn24.droidcar.phone.ui.SettingsGroup
import io.github.ezn24.droidcar.phone.ui.SettingsItem
import io.github.ezn24.droidcar.phone.ui.SettingsSwitchItem
import io.github.ezn24.droidcar.phone.ui.SurfaceCard
import io.github.ezn24.droidcar.util.ConnectionStatus
import io.github.ezn24.droidcar.util.DevOptionsPrefs
import io.github.ezn24.droidcar.util.ErrorShield
import io.github.ezn24.droidcar.util.HardwareMonitor
import io.github.ezn24.droidcar.util.IssueReport
import kotlinx.coroutines.delay

const val DEVELOPER_ROUTE = 106

@Composable
fun DeveloperPage(
    model: PhoneUiModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var hw by remember { mutableStateOf(HardwareMonitor.snapshot(context)) }
    val triggers by VehicleButtonPrefs.events.collectAsState()
    val errors by ErrorShield.history.collectAsState()
    val connStatus by ConnectionStatus.state.collectAsState()
    val cluster by ClusterProbe.state.collectAsState()

    var selectedProfile by remember { mutableStateOf(RamDisplayProfile.selected(context)) }
    val detectedProfile = remember { RamDisplayProfile.lastDetected(context) }
    var safeInsets by remember(selectedProfile) { mutableStateOf(RamDisplayProfile.safeInsets(context, selectedProfile)) }
    var uconnectHardening by remember { mutableStateOf(DevOptionsPrefs.uconnectHardening(context)) }
    var callRecover by remember { mutableStateOf(DevOptionsPrefs.callVoiceAutoRecover(context)) }
    var autoReconnect by remember { mutableStateOf(DevOptionsPrefs.autoReconnect(context)) }
    var thermalThrottle by remember { mutableStateOf(DevOptionsPrefs.thermalThrottle(context)) }
    var powerPreset by remember { mutableStateOf(DevOptionsPrefs.powerPreset(context)) }
    var fpsCap by remember { mutableIntStateOf(DevOptionsPrefs.fpsCap(context)) }
    var hidRaw by remember { mutableStateOf(DisplayPrefs.hidRawLog(context)) }
    var clusterMirrorExp by remember { mutableStateOf(DevOptionsPrefs.experimentalClusterMirror(context)) }
    var parkedPipExp by remember { mutableStateOf(DevOptionsPrefs.experimentalParkedPip(context)) }
    var useMetricUnits by remember { mutableStateOf(DevOptionsPrefs.telemetryMetric(context)) }
    var parkedPipApp by remember { mutableStateOf(DevOptionsPrefs.experimentalParkedPipApp(context)) }

    // Audio A/B Test Suite state
    var rateA by remember { mutableIntStateOf(44_100) }
    var rateB by remember { mutableIntStateOf(48_000) }
    var bufFrames by remember { mutableIntStateOf(DevOptionsPrefs.audioBufferFrames(context)) }
    var signal by remember { mutableStateOf(AudioTestPlayer.Signal.TONE_1000) }
    var playingSlot by remember { mutableStateOf<String?>(null) }
    var audioHistory by remember { mutableStateOf(DevOptionsPrefs.audioHistory(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            hw = HardwareMonitor.snapshot(context)
            delay(1_000L)
        }
    }
    DisposableEffect(Unit) {
        onDispose { AudioTestPlayer.stop() }
    }

    SubpageScaffold(title = "Developer & Test Suite", onBack = onBack) {
        // ---- Connection & Auto-Reconnect ----
        item { SectionTitle("Connection Status & Auto-Reconnect") }
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("State", connStatus.phase)
                    InfoRow("Last Disconnect", "${connStatus.lastDisconnectReason} (${connStatus.formattedTime})")
                    if (connStatus.lastDisconnectDetail.isNotBlank()) {
                        InfoRow("Detail", connStatus.lastDisconnectDetail)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = "Reconnect Now",
                            onClick = {
                                SessionController.startConnection(context)
                                model.snack("Starting connection…")
                            },
                            tone = PillTone.Primary,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = "Clear Status",
                            onClick = { ConnectionStatus.clear() },
                            tone = PillTone.Outlined,
                        )
                    }
                }
            }
        }

        // ---- Call Audio Mode A/B & Optional No-Shizuku Mode ----
        item { SectionTitle("Call Audio (Mode A / B) & No-Shizuku") }
        item { CallAndShizukuDevSection(model) }

        // ---- Wired USB Connection Sniffer & Probe ----
        item { SectionTitle("Wired USB Connection Sniffer") }
        item { WiredUsbSnifferSection(model) }

        // ---- Cluster Map, HUD Turn-by-Turn & Truck Telemetry ----
        item { SectionTitle("Cluster Map, HUD & Truck Telemetry") }
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("AA Session", if (cluster.aaConnected) "Connected" else "Waiting for AA")
                    InfoRow("Cluster Video Sink", if (cluster.clusterVideoAdvertised) cluster.clusterVideoDetail else "None advertised yet")
                    InfoRow(
                        "HUD / NavStatus",
                        if (cluster.navStatusAvailable) {
                            "Available • ${cluster.navImageOptions} • ${cluster.navMinIntervalMs}ms"
                        } else {
                            "Not advertised yet"
                        },
                    )
                    InfoRow("Last Probe Result", cluster.lastHudAction)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = "Probe Cluster",
                            onClick = { model.snack(AndroidAutoController.sendTestClusterMapPing()) },
                            tone = PillTone.Tonal,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = "Send Test HUD",
                            onClick = { model.snack(AndroidAutoController.sendTestHudManeuver()) },
                            tone = PillTone.Primary,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = "Clear HUD",
                            onClick = { model.snack(AndroidAutoController.clearTestHud()) },
                            tone = PillTone.Outlined,
                        )
                    }
                    if (cluster.availableSensors.isNotEmpty()) {
                        Text(
                            "Truck Sensors (${cluster.availableSensors.size}): ${cluster.availableSensors.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (cluster.telemetry.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                                .padding(Defaults.SpaceMedium),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Live Truck Telemetry", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            cluster.telemetry.forEach { (k, v) ->
                                Text("$k: $v", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    } else {
                        Text(
                            "Connect over Android Auto to inspect advertised cluster displays, HUD channels, and live truck sensor data (speed, fuel, doors, tires, HVAC, lights).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // ---- Experimental Lab: Cluster Mirror, Parked-Only PiP & Audio Suite ----
        item { SectionTitle("Experimental Features & Studio Audio") }
        item {
            val parkState = ParkStateGate.evaluate(cluster)
            val previewBmp =
                remember(cluster, useMetricUnits) {
                    ClusterVideoMirror.renderClusterBitmap(cluster, width = 800, height = 300, useMetric = useMetricUnits).asImageBitmap()
                }
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Live Cluster Video Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Image(
                        bitmap = previewBmp,
                        contentDescription = "Live cluster display mirror preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(8f / 3f).clip(RoundedCornerShape(Defaults.CornerMedium)),
                    )
                    InfoRow(
                        "Cluster Mirror",
                        if (cluster.clusterMirrorActive) "Streaming ${cluster.clusterResolution} (${cluster.clusterFramesSent} frames)" else if (cluster.clusterVideoAdvertised) "Sink detected — reconnect with toggle ON" else "Standby (waiting for cluster sink)",
                    )
                    InfoRow(
                        "Park Safety Gate",
                        parkState.label + (parkedPipApp?.let { " · App: $it" } ?: ""),
                    )
                    Text(
                        "Parked-only PiP uses genuine live vehicle sensors (parking brake, gear, and speed) with no override or spoof.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = "Audio Suite & EQ",
                            onClick = { model.route = AUDIO_SUITE_ROUTE },
                            tone = PillTone.Primary,
                            modifier = Modifier.weight(1f),
                            height = 48.dp,
                        )
                        PillButton(
                            text = "1/2/3-Panel Editor",
                            onClick = { model.route = VERTICAL_LAYOUT_ROUTE },
                            tone = PillTone.Tonal,
                            modifier = Modifier.weight(1f),
                            height = 48.dp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Defaults.SpaceSmall))
            SettingsGroup(
                listOf(
                    { s ->
                        SettingsSwitchItem(
                            title = "Cluster video mirroring (experimental)",
                            subtitle = "Stream dedicated live gauges to head-unit cluster sinks (displayType != 0)",
                            checked = clusterMirrorExp,
                            onToggle = {
                                clusterMirrorExp = it
                                DevOptionsPrefs.setExperimentalClusterMirror(context, it)
                                model.snack(if (it) "Cluster mirror enabled for next AA connect" else "Cluster mirror disabled")
                            },
                            icon = R.drawable.ic_menu_display,
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "Parked-only entertainment PiP",
                            subtitle = "Strictly locked while moving or not in Park (sensor-gated)",
                            checked = parkedPipExp,
                            onToggle = {
                                parkedPipExp = it
                                DevOptionsPrefs.setExperimentalParkedPip(context, it)
                            },
                            icon = R.drawable.ic_car,
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "Metric telemetry units",
                            subtitle = if (useMetricUnits) "km/h · °C · km" else "MPH · °F · mi · PSI",
                            checked = useMetricUnits,
                            onToggle = {
                                useMetricUnits = it
                                DevOptionsPrefs.setTelemetryMetric(context, it)
                            },
                            icon = R.drawable.ic_speed,
                            shape = s,
                        )
                    },
                ),
            )
        }

        // ---- Ram Display Profiles & Safe-Area Adjuster ----
        item { SectionTitle("Ram Uconnect 5 Display & Safe Area") }
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val profiles = RamDisplayProfile.entries
                    SegmentedChoice(
                        options = profiles.map { it.shortLabel },
                        selected = profiles.indexOf(selectedProfile),
                        onSelect = { idx ->
                            val picked = profiles[idx]
                            selectedProfile = picked
                            RamDisplayProfile.setSelected(context, picked)
                            safeInsets = RamDisplayProfile.safeInsets(context, picked)
                            model.snack("Display profile: ${picked.shortLabel} (applies next connect)")
                        },
                    )
                    val active = if (selectedProfile == RamDisplayProfile.AUTO) detectedProfile else selectedProfile
                    InfoRow("Mode", if (selectedProfile == RamDisplayProfile.AUTO) "Auto (last: ${detectedProfile.shortLabel})" else "Forced override")
                    InfoRow("Target Spec", "${active.widthPx}×${active.heightPx} @ ${active.baseDpi} DPI")
                    InfoRow("Orientation", if (active.portrait) "Portrait (Vertical)" else "Landscape (Horizontal)")
                    InfoRow("Keyboard Target", "${active.portraitTargetDp.toInt()} dp logical width")

                    Text("Safe Area Margins (% of screen, 0–20%)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    InsetStepper("Top margin", safeInsets.top) { next ->
                        safeInsets = safeInsets.copy(top = next)
                        RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets)
                    }
                    InsetStepper("Bottom margin", safeInsets.bottom) { next ->
                        safeInsets = safeInsets.copy(bottom = next)
                        RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets)
                    }
                    InsetStepper("Left margin", safeInsets.left) { next ->
                        safeInsets = safeInsets.copy(left = next)
                        RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets)
                    }
                    InsetStepper("Right margin", safeInsets.right) { next ->
                        safeInsets = safeInsets.copy(right = next)
                        RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets)
                    }
                    PillButton(
                        text = "Open Vertical Layout Editor",
                        onClick = { model.route = VERTICAL_LAYOUT_ROUTE },
                        tone = PillTone.Primary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PillButton(
                        text = "Reset Safe Area to 0%",
                        onClick = {
                            safeInsets = VisibleArea.Insets()
                            RamDisplayProfile.resetSafeInsets(context, selectedProfile)
                            model.snack("Safe area reset for ${active.shortLabel}")
                        },
                        tone = PillTone.Outlined,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // ---- Performance, Battery Saver & Stability ----
        item { SectionTitle("Performance, Stability & Toggles") }
        item {
            val presets = DevOptionsPrefs.PowerPreset.entries
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Power Preset (defaults to High)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = presets.map { it.label },
                        selected = presets.indexOf(powerPreset),
                        onSelect = { idx ->
                            val picked = presets[idx]
                            powerPreset = picked
                            fpsCap = picked.maxFps
                            DevOptionsPrefs.setPowerPreset(context, picked)
                            model.snack("Power preset: ${picked.label} (${picked.maxFps} fps)")
                        },
                    )
                    Text(powerPreset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val fpsOptions = listOf(24, 30, 45, 60)
                    Text("Target FPS Cap", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = fpsOptions.map { "$it fps" },
                        selected = fpsOptions.indexOf(fpsCap).coerceAtLeast(3),
                        onSelect = { idx ->
                            fpsCap = fpsOptions[idx]
                            DevOptionsPrefs.setFpsCap(context, fpsCap)
                        },
                    )
                }
            }
            Spacer(Modifier.height(Defaults.SpaceSmall))
            SettingsGroup(
                listOf(
                    { s ->
                        SettingsSwitchItem(
                            title = "Auto-reconnect on drop",
                            subtitle = "Retry up to 5 times automatically when link drops",
                            checked = autoReconnect,
                            onToggle = {
                                autoReconnect = it
                                DevOptionsPrefs.setAutoReconnect(context, it)
                            },
                            icon = R.drawable.ic_bluetooth,
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "Uconnect 5 session hardening",
                            subtitle = "Post-voice/call keyframe recovery & route settle",
                            checked = uconnectHardening,
                            onToggle = {
                                uconnectHardening = it
                                DevOptionsPrefs.setUconnectHardening(context, it)
                            },
                            icon = R.drawable.ic_car,
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "Call & voice auto-recovery",
                            subtitle = "Refresh video keyframe after phone calls or VR end",
                            checked = callRecover,
                            onToggle = {
                                callRecover = it
                                DevOptionsPrefs.setCallVoiceAutoRecover(context, it)
                            },
                            icon = R.drawable.ic_refresh,
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "Optional thermal FPS throttling",
                            subtitle = "Off by default — only enable if you want auto FPS cuts",
                            checked = thermalThrottle,
                            onToggle = {
                                thermalThrottle = it
                                DevOptionsPrefs.setThermalThrottle(context, it)
                            },
                            icon = R.drawable.ic_pulse,
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "HID raw report logging",
                            subtitle = "Log raw steering-wheel & knob bytes for mapping",
                            checked = hidRaw,
                            onToggle = {
                                hidRaw = it
                                DisplayPrefs.setHidRawLog(context, it)
                                HidNavigation.rawLogEnabled = it
                            },
                            icon = R.drawable.ic_terminal,
                            shape = s,
                        )
                    },
                ),
            )
        }

        // ---- Hardware Monitor (memory / threads / battery) ----
        item { SectionTitle("Hardware Monitor (Memory & Threads)") }
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("JVM Heap", "${hw.jvmUsedMb} / ${hw.jvmMaxMb} MB (${hw.jvmPercent}%)")
                    LinearProgressIndicator(
                        progress = { hw.jvmPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                    )
                    InfoRow("Native Heap", "${hw.nativeUsedMb} MB")
                    InfoRow("System RAM", "${hw.sysAvailMb} / ${hw.sysTotalMb} MB" + if (hw.lowMemory) " (LOW!)" else "")
                    InfoRow("Threads / Peak", "${hw.activeThreads} active • ${hw.peakThreads} peak • ${hw.cpuCores} cores")
                    InfoRow("Battery", "${hw.batteryPercent}%")
                    InfoRow("Last OOM / Trim", hw.lastMemoryWarning)
                }
            }
        }

        // ---- Audio A/B Test Suite ----
        item { SectionTitle("Audio A/B Test Suite") }
        item {
            val signals = AudioTestPlayer.Signal.entries
            val buffers = listOf(352, 512, 1024)
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sample Rate A vs B", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = "A: ${rateA / 1000.0} kHz",
                            onClick = { rateA = if (rateA == 44_100) 48_000 else 44_100 },
                            tone = PillTone.Tonal,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = "B: ${rateB / 1000.0} kHz",
                            onClick = { rateB = if (rateB == 48_000) 44_100 else 48_000 },
                            tone = PillTone.Tonal,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text("Buffer Frame Size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = buffers.map { "$it frames" },
                        selected = buffers.indexOf(bufFrames).coerceAtLeast(0),
                        onSelect = { idx ->
                            bufFrames = buffers[idx]
                            DevOptionsPrefs.setAudioBufferFrames(context, bufFrames)
                        },
                    )
                    Text("Test Signal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = listOf("440Hz", "1kHz", "Sweep", "L/R"),
                        selected = signals.indexOf(signal),
                        onSelect = { idx -> signal = signals[idx] },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = if (playingSlot == "A") "Playing A…" else "Play A",
                            onClick = {
                                playingSlot = "A"
                                AudioTestPlayer.playAsync(AudioTestPlayer.Config(rateA, bufFrames, signal)) {
                                    playingSlot = null
                                }
                            },
                            tone = PillTone.Primary,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = if (playingSlot == "B") "Playing B…" else "Play B",
                            onClick = {
                                playingSlot = "B"
                                AudioTestPlayer.playAsync(AudioTestPlayer.Config(rateB, bufFrames, signal)) {
                                    playingSlot = null
                                }
                            },
                            tone = PillTone.Primary,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = "Stop",
                            onClick = {
                                AudioTestPlayer.stop()
                                playingSlot = null
                            },
                            tone = PillTone.Outlined,
                        )
                    }
                    Text("Does the active test sound cleaner like A or B?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Sounds like A", "Sounds like B", "Same", "Glitchy").forEach { verdict ->
                            PillButton(
                                text = verdict.removePrefix("Sounds like "),
                                onClick = {
                                    val entry = "A=${rateA}Hz vs B=${rateB}Hz (${bufFrames}f ${signal.label}) -> $verdict"
                                    DevOptionsPrefs.recordAudioVerdict(context, entry)
                                    audioHistory = DevOptionsPrefs.audioHistory(context)
                                    model.snack("Recorded: $verdict")
                                },
                                tone = PillTone.Tonal,
                                modifier = Modifier.weight(1f),
                                height = 48.dp,
                            )
                        }
                    }
                    if (audioHistory.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                                .padding(Defaults.SpaceMedium),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Recorded Results (${audioHistory.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            audioHistory.take(5).forEach { line ->
                                Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            PillButton(
                                text = "Clear Results",
                                onClick = {
                                    DevOptionsPrefs.clearAudioHistory(context)
                                    audioHistory = emptyList()
                                },
                                tone = PillTone.Outlined,
                                height = 48.dp,
                            )
                        }
                    }
                }
            }
        }

        // ---- Car Trigger Event Listener ----
        item { SectionTitle("Car Trigger Event Listener") }
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Press any steering wheel, media, phone, voice, or knob button in the truck to see its live raw event here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = "Configure Buttons",
                            onClick = { model.route = VEHICLE_BUTTONS_ROUTE },
                            tone = PillTone.Primary,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = "Clear",
                            onClick = { VehicleButtonPrefs.clearEvents() },
                            tone = PillTone.Outlined,
                        )
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(Defaults.CornerMedium))
                            .padding(Defaults.SpaceMedium),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (triggers.isEmpty()) {
                            Text(
                                "Waiting for car trigger events…",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            triggers.take(12).forEach { ev ->
                                Text(
                                    "${ev.formattedTime} [${ev.source}] ${ev.buttonLabel} (${ev.rawDetail}) -> ${ev.actionLabel}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- Log Export & Error Shield ----
        item { SectionTitle("Log Utilities & Error Shield") }
        item {
            SettingsGroup(
                listOf(
                    { s ->
                        SettingsItem(
                            title = "Export current session log",
                            subtitle = "Save to Download/DroidCar/",
                            icon = R.drawable.ic_export,
                            shape = s,
                            onClick = model.onExportLog,
                        )
                    },
                    { s ->
                        SettingsItem(
                            title = "Export all logs",
                            subtitle = "Includes previous connection rounds",
                            icon = R.drawable.ic_doc,
                            shape = s,
                            onClick = model.onExportAllLogs,
                        )
                    },
                    { s ->
                        SettingsItem(
                            title = "Save private developer snapshot",
                            subtitle = "Writes hardware, display, cluster, audio results & errors privately",
                            icon = R.drawable.ic_terminal,
                            shape = s,
                            onClick = {
                                val report =
                                    buildString {
                                        appendLine(hw.toSummaryLine())
                                        appendLine("DisplayProfile: selected=$selectedProfile detected=$detectedProfile safeInsets=$safeInsets")
                                        appendLine("PowerPreset=$powerPreset FpsCap=$fpsCap ThermalThrottle=$thermalThrottle AutoReconnect=$autoReconnect")
                                        appendLine("Cluster: $cluster")
                                        appendLine("AudioHistory:")
                                        audioHistory.forEach { appendLine("  - $it") }
                                        appendLine("CapturedErrors: ${errors.size}")
                                        errors.take(5).forEach { appendLine(it.toReportText()) }
                                    }
                                val file =
                                    IssueReport.writeTempReport(
                                        context,
                                        IssueReport.Kind.BUG,
                                        IssueReport.Fields(
                                            protocol = "CarPlay/AA",
                                            car = "Developer Test Snapshot",
                                            logText = report,
                                        ),
                                    )
                                model.snack("Saved private snapshot: ${file.name}")
                            },
                        )
                    },
                    { s ->
                        SettingsItem(
                            title = "Test anti-crash error shield",
                            subtitle = "${errors.size} captured event(s) this session",
                            icon = R.drawable.ic_info_circle,
                            shape = s,
                            onClick = {
                                ErrorShield.capture(
                                    source = "DeveloperSelfTest",
                                    throwable = IllegalStateException("Test error captured safely — app stayed alive."),
                                    fatal = false,
                                    showDialog = true,
                                )
                            },
                        )
                    },
                ),
            )
        }
    }
}

@Composable
private fun InsetStepper(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$label: $value%",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        PillButton(
            text = "−",
            onClick = { onChange((value - 1).coerceIn(0, 20)) },
            tone = PillTone.Outlined,
            height = 48.dp,
        )
        PillButton(
            text = "+",
            onClick = { onChange((value + 1).coerceIn(0, 20)) },
            tone = PillTone.Tonal,
            height = 48.dp,
        )
    }
}
