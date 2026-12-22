package io.github.ezn24.droidcar.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.audio.AudioEnhancer
import io.github.ezn24.droidcar.audio.AudioGain
import io.github.ezn24.droidcar.audio.AudioTestPlayer
import io.github.ezn24.droidcar.phone.ui.Defaults
import io.github.ezn24.droidcar.phone.ui.PillButton
import io.github.ezn24.droidcar.phone.ui.PillTone
import io.github.ezn24.droidcar.phone.ui.SectionTitle
import io.github.ezn24.droidcar.phone.ui.SettingsGroup
import io.github.ezn24.droidcar.phone.ui.SettingsSliderItem
import io.github.ezn24.droidcar.phone.ui.SettingsSwitchItem
import io.github.ezn24.droidcar.phone.ui.SurfaceCard
import io.github.ezn24.droidcar.util.DevOptionsPrefs
import kotlin.math.roundToInt

const val AUDIO_SUITE_ROUTE = 108

/**
 * Built-in real-time PCM audio enhancement suite applied to both CarPlay and Android Auto streams.
 */
@Composable
fun AudioSuitePage(
    model: PhoneUiModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(AudioEnhancer.settings()) }
    var micGainDb by remember { mutableStateOf(AudioGain.micGainDb) }
    val isModeB =
        remember {
            DevOptionsPrefs.callAudioMode(context) == DevOptionsPrefs.CallAudioMode.MODE_B_BT_HFP
        }
    var testingTone by remember { mutableStateOf(false) }

    fun save(next: AudioEnhancer.Settings) {
        cfg = next
        AudioEnhancer.update(context, next)
    }

    DisposableEffect(Unit) {
        onDispose { AudioTestPlayer.stop() }
    }

    SubpageScaffold(title = "Audio Enhancement Suite", onBack = onBack) {
        item {
            PageNote("Real-time 10-band EQ, bass boost, amplifier preamp, vocal clarity, and surround tuning applied directly to your CarPlay & Android Auto audio stream.")
        }

        // Master enable switch
        item {
            SettingsGroup(
                listOf { s ->
                    SettingsSwitchItem(
                        title = "Enable Audio Enhancement",
                        subtitle = if (cfg.enabled) "Active · ${AudioEnhancer.sampleRate / 1000.0} kHz DSP" else "Bypassed (bit-perfect passthrough)",
                        checked = cfg.enabled,
                        onToggle = { save(cfg.copy(enabled = it)) },
                        icon = R.drawable.ic_music,
                        shape = s,
                    )
                },
            )
        }

        // Preset strip
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SectionTitle("Sound Presets")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AudioEnhancer.Preset.entries.forEach { preset ->
                    val active = cfg.presetId == preset.id
                    Surface(
                        shape = RoundedCornerShape(Defaults.CornerLarge),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier
                                .height(48.dp)
                                .testTag("audio_preset_${preset.id}")
                                .clip(RoundedCornerShape(Defaults.CornerLarge))
                                .clickable {
                                    AudioEnhancer.applyPreset(context, preset)
                                    cfg = AudioEnhancer.settings()
                                },
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text(preset.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Live Frequency Response Curve
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Defaults.SpaceLarge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Live Frequency Response", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        val limiterActive = cfg.enabled && (cfg.preampDb > 0.5f || cfg.bassBoost > 25 || cfg.eqDb.any { it > 2f })
                        Text(
                            if (limiterActive) "Soft Limiter ON" else "Unity Headroom",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (limiterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    EqCurvePreview(cfg)
                }
            }
        }

        // 10-Band Frequency Faders (31 Hz – 16 kHz)
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SectionTitle("10-Band EQ Faders (Hz / kHz)")
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AudioEnhancer.BAND_LABELS.forEachIndexed { i, label ->
                        val db = cfg.eqDb.getOrElse(i) { 0f }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(50.dp),
                        ) {
                            Text(
                                text = "%+.0f".format(db),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (db != 0f && cfg.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            VerticalFaderSlider(
                                value = db,
                                range = AudioEnhancer.EQ_MIN_DB..AudioEnhancer.EQ_MAX_DB,
                                enabled = cfg.enabled,
                                onValueChange = { nextDb ->
                                    val nextBands = cfg.eqDb.toMutableList()
                                    nextBands[i] = nextDb
                                    save(cfg.copy(presetId = AudioEnhancer.Preset.CUSTOM.id, eqDb = nextBands))
                                },
                                modifier = Modifier.testTag("audio_eq_band_$i"),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Power, Bass, Vocal & Surround Tuning
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SectionTitle("Amplifier, Bass & Surround Tuning")
            SettingsGroup(
                listOf(
                    { s ->
                        SettingsSliderItem(
                            title = "Amplifier / Preamp Gain",
                            subtitle = "Boosts signal before encoding with soft-knee clip protection",
                            icon = R.drawable.ic_speed,
                            value = cfg.preampDb,
                            range = AudioEnhancer.PREAMP_MIN_DB..AudioEnhancer.PREAMP_MAX_DB,
                            steps = 35,
                            valueText = "%+.1f dB".format(cfg.preampDb),
                            onChange = { save(cfg.copy(presetId = AudioEnhancer.Preset.CUSTOM.id, preampDb = (it * 2f).roundToInt() / 2f)) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Bass Boost",
                            subtitle = "Punchy low-shelf boost centered at 85 Hz",
                            icon = R.drawable.ic_pulse,
                            value = cfg.bassBoost.toFloat(),
                            range = 0f..100f,
                            steps = 0,
                            valueText = "${cfg.bassBoost}%",
                            onChange = { save(cfg.copy(presetId = AudioEnhancer.Preset.CUSTOM.id, bassBoost = it.roundToInt())) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Vocal Boost & Clarity",
                            subtitle = "Presence lift at 2.4 kHz for voices, lyrics & podcasts",
                            icon = R.drawable.ic_call_mic,
                            value = cfg.vocalBoost.toFloat(),
                            range = 0f..100f,
                            steps = 0,
                            valueText = "${cfg.vocalBoost}%",
                            onChange = { save(cfg.copy(presetId = AudioEnhancer.Preset.CUSTOM.id, vocalBoost = it.roundToInt())) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Surround Sound / Stereo Width",
                            subtitle = "Mid/Side expansion with subtle cabin crossfeed ambience",
                            icon = R.drawable.ic_layers,
                            value = cfg.surround.toFloat(),
                            range = 0f..100f,
                            steps = 0,
                            valueText = "${cfg.surround}%",
                            onChange = { save(cfg.copy(presetId = AudioEnhancer.Preset.CUSTOM.id, surround = it.roundToInt())) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Balance (Left / Right)",
                            subtitle = "Fine-tune stereo center for driver-side seating",
                            icon = R.drawable.ic_swap,
                            value = cfg.balance.toFloat(),
                            range = -100f..100f,
                            steps = 0,
                            valueText =
                                when {
                                    cfg.balance == 0 -> "Center"
                                    cfg.balance < 0 -> "L ${-cfg.balance}%"
                                    else -> "R ${cfg.balance}%"
                                },
                            onChange = { save(cfg.copy(balance = it.roundToInt())) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Soundstage Depth (Front / Rear Tilt)",
                            subtitle = "Tonal brightness tilt for warmer rear or crisper front feel",
                            icon = R.drawable.ic_car,
                            value = cfg.faderDepth.toFloat(),
                            range = -100f..100f,
                            steps = 0,
                            valueText =
                                when {
                                    cfg.faderDepth == 0 -> "Neutral"
                                    cfg.faderDepth < 0 -> "Warm ${-cfg.faderDepth}%"
                                    else -> "Front +${cfg.faderDepth}%"
                                },
                            onChange = { save(cfg.copy(faderDepth = it.roundToInt())) },
                            shape = s,
                        )
                    },
                ),
            )
        }

        // Call Microphone Gain (greyed out when Mode B native Bluetooth HFP is enabled)
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SectionTitle("Call Microphone")
            SettingsSliderItem(
                title = "Call Microphone Gain",
                subtitle =
                    if (isModeB) {
                        "Disabled in Mode B — calls use the car's native Bluetooth HFP microphone"
                    } else {
                        "Boost car mic uplink with soft-knee limiter (higher boost also lifts road noise)"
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
                modifier = Modifier.fillMaxWidth().testTag("audio_suite_call_mic_gain_slider"),
            )
        }

        // Actions
        item {
            Spacer(Modifier.height(Defaults.SpaceLarge))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    text = "Reset Flat",
                    onClick = {
                        AudioEnhancer.resetFlat(context)
                        cfg = AudioEnhancer.settings()
                        model.snack("EQ and tuning reset to flat")
                    },
                    tone = PillTone.Outlined,
                    modifier = Modifier.weight(1f).testTag("audio_reset_flat_button"),
                    height = 48.dp,
                )
                PillButton(
                    text = if (testingTone) "Stop Tone" else "Test Sweep",
                    onClick = {
                        if (testingTone) {
                            AudioTestPlayer.stop()
                            testingTone = false
                        } else {
                            testingTone = true
                            AudioTestPlayer.playAsync(
                                AudioTestPlayer.Config(48_000, 352, AudioTestPlayer.Signal.SWEEP),
                            ) { testingTone = false }
                        }
                    },
                    tone = PillTone.Primary,
                    modifier = Modifier.weight(1f).testTag("audio_test_sweep_button"),
                    height = 48.dp,
                )
            }
        }
    }
}

@Composable
private fun EqCurvePreview(cfg: AudioEnhancer.Settings) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val alpha = if (cfg.enabled) 1f else 0.35f
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(Defaults.CornerMedium))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val padX = 16.dp.toPx()
        val padY = 12.dp.toPx()
        val usableW = (w - padX * 2).coerceAtLeast(1f)
        val usableH = (h - padY * 2).coerceAtLeast(1f)

        // Horizontal grid lines (-12, 0, +12 dB)
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val y = padY + usableH * frac
            drawLine(grid.copy(alpha = if (frac == 0.5f) 0.7f else 0.3f), Offset(padX, y), Offset(w - padX, y), strokeWidth = 1.5f)
        }

        val count = AudioEnhancer.BAND_FREQS_HZ.size
        val points =
            (0 until count).map { i ->
                val x = padX + usableW * (i / (count - 1f))
                val db = AudioEnhancer.curveDbAt(cfg, i)
                val y = (midY - (db / 16f) * (usableH / 2f)).coerceIn(padY, h - padY)
                Offset(x, y)
            }

        val strokePath = Path()
        val fillPath = Path()
        strokePath.moveTo(points.first().x, points.first().y)
        fillPath.moveTo(points.first().x, h - padY)
        fillPath.lineTo(points.first().x, points.first().y)
        for (i in 0 until points.lastIndex) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val cx = (p0.x + p1.x) / 2f
            strokePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            fillPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
        }
        fillPath.lineTo(points.last().x, h - padY)
        fillPath.close()

        drawPath(
            fillPath,
            brush =
                Brush.verticalGradient(
                    colors = listOf(primary.copy(alpha = 0.28f * alpha), primary.copy(alpha = 0.02f * alpha)),
                    startY = padY,
                    endY = h - padY,
                ),
        )
        drawPath(
            strokePath,
            color = primary.copy(alpha = alpha),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
        points.forEach { pt ->
            drawCircle(primary.copy(alpha = alpha), radius = 3.5.dp.toPx(), center = pt)
        }
    }
}

@Composable
private fun VerticalFaderSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value,
        onValueChange = { onValueChange((it * 2f).roundToInt() / 2f) },
        valueRange = range,
        enabled = enabled,
        colors =
            SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        modifier =
            modifier
                .graphicsLayer {
                    rotationZ = -90f
                }.layout { measurable, constraints ->
                    val placeable =
                        measurable.measure(
                            Constraints(
                                minWidth = 148.dp.roundToPx(),
                                maxWidth = 148.dp.roundToPx(),
                                minHeight = 48.dp.roundToPx(),
                                maxHeight = constraints.maxHeight,
                            ),
                        )
                    layout(placeable.height, placeable.width) {
                        placeable.place(
                            x = -(placeable.width - placeable.height) / 2,
                            y = (placeable.width - placeable.height) / 2,
                        )
                    }
                },
    )
}
