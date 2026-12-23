package io.github.ezn24.droidcar.phone

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.aa.ClusterProbe
import io.github.ezn24.droidcar.airplay.VisibleArea
import io.github.ezn24.droidcar.launcher.AssistiveDot
import io.github.ezn24.droidcar.launcher.DockPrefs
import io.github.ezn24.droidcar.launcher.VirtualLauncher
import io.github.ezn24.droidcar.launcher.settings.DisplayPrefs
import io.github.ezn24.droidcar.launcher.settings.RamDisplayProfile
import io.github.ezn24.droidcar.phone.ui.Defaults
import io.github.ezn24.droidcar.phone.ui.PillButton
import io.github.ezn24.droidcar.phone.ui.PillTone
import io.github.ezn24.droidcar.phone.ui.SectionTitle
import io.github.ezn24.droidcar.phone.ui.SegmentedChoice
import io.github.ezn24.droidcar.phone.ui.SettingsGroup
import io.github.ezn24.droidcar.phone.ui.SettingsSegmentItem
import io.github.ezn24.droidcar.phone.ui.SettingsSliderItem
import io.github.ezn24.droidcar.phone.ui.SettingsSwitchItem
import io.github.ezn24.droidcar.phone.ui.SurfaceCard
import io.github.ezn24.droidcar.ui.WallpaperStore
import io.github.ezn24.droidcar.util.DevOptionsPrefs
import io.github.ezn24.droidcar.util.ParkStateGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

const val VERTICAL_LAYOUT_ROUTE = 107

/**
 * Interactive layout editor tailored for vertical (portrait) head-unit screens such as
 * Ram 12" (1200x1920) and Ram 14.5" (1600x2560), supporting opt-in 1, 2, or 3 stacked panels.
 */
@Composable
fun VerticalLayoutEditorPage(
    model: PhoneUiModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settingsPrefs = remember { context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    val cluster by ClusterProbe.state.collectAsState()
    val useMetric = remember { DevOptionsPrefs.telemetryMetric(context) }

    val portraitProfiles = remember { listOf(RamDisplayProfile.AUTO, RamDisplayProfile.RAM_12, RamDisplayProfile.RAM_14_5) }
    var selectedProfile by remember {
        mutableStateOf(
            RamDisplayProfile.selected(context).let { if (it in portraitProfiles) it else RamDisplayProfile.RAM_12 },
        )
    }
    var panelCount by remember { mutableIntStateOf(DisplayPrefs.verticalPanelCount(context)) }
    var thirdPercent by remember { mutableFloatStateOf(DisplayPrefs.verticalThirdPanelPercent(context).toFloat()) }
    var thirdContent by remember { mutableStateOf(DisplayPrefs.verticalThirdPanelContent(context)) }
    var mapShare by remember { mutableIntStateOf(DisplayPrefs.verticalMapShare(context)) }
    var swapped by remember { mutableStateOf(settingsPrefs.getBoolean("dashboardPanesSwapped", false)) }
    var floatingDock by remember { mutableStateOf(DockPrefs.floating(context)) }
    var dockScale by remember { mutableFloatStateOf(DisplayPrefs.verticalDockScale(context).toFloat()) }
    var gapPercent by remember { mutableFloatStateOf(DisplayPrefs.verticalGapPercent(context).toFloat()) }
    var cornerPercent by remember { mutableFloatStateOf(DisplayPrefs.verticalCornerPercent(context).toFloat()) }
    var safeInsets by remember(selectedProfile) { mutableStateOf(RamDisplayProfile.safeInsets(context, selectedProfile)) }
    var dotEnabled by remember { mutableStateOf(AssistiveDot.enabled(context)) }

    val previewProfile =
        remember(selectedProfile) {
            when (selectedProfile) {
                RamDisplayProfile.RAM_12 -> RamDisplayProfile.RAM_12
                RamDisplayProfile.RAM_14_5 -> RamDisplayProfile.RAM_14_5
                else -> RamDisplayProfile.lastDetected(context).takeIf { it.portrait } ?: RamDisplayProfile.RAM_14_5
            }
        }
    val effectiveMapPercent = if (mapShare == 0) 62 else mapShare

    val night = WallpaperStore.isNight(context)
    val density = LocalDensity.current
    var wallpaper by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(night) {
        val slot = if (night) WallpaperStore.Slot.DARK else WallpaperStore.Slot.LIGHT
        val app = context.applicationContext
        val max = with(density) { 480.dp.roundToPx() }
        wallpaper =
            withContext(Dispatchers.IO) {
                runCatching { WallpaperStore.decodeSource(app, slot, WallpaperStore.source(app, slot), max) }
                    .getOrNull()
                    ?.asImageBitmap()
            }
    }

    val thirdChoices =
        remember {
            listOf(
                DisplayPrefs.THIRD_PANEL_TELEMETRY to "Car Info",
                DisplayPrefs.THIRD_PANEL_TPMS to "TPMS",
                DisplayPrefs.THIRD_PANEL_MEDIA_MINI to "Mini Media",
                DisplayPrefs.THIRD_PANEL_PARKED_PIP to "Parked PiP",
            )
        }

    SubpageScaffold(title = "Vertical Layout Editor", onBack = onBack) {
        item {
            PageNote("Choose 1, 2, or 3 stacked panels for your portrait screen and drag the divider to tune proportions.")
        }

        // ---- Target vertical screen selector + Panel Count ----
        item {
            SectionTitle("Screen Profile & Panel Count")
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(Defaults.SpaceMedium),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SegmentedChoice(
                        options = listOf("Auto", "12\" Portrait", "14.5\" Portrait"),
                        selected = portraitProfiles.indexOf(selectedProfile).coerceAtLeast(0),
                        onSelect = { idx ->
                            val picked = portraitProfiles[idx]
                            selectedProfile = picked
                            RamDisplayProfile.setSelected(context, picked)
                            safeInsets = RamDisplayProfile.safeInsets(context, picked)
                        },
                    )
                    Text(
                        "Layout Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SegmentedChoice(
                        options = listOf("1 Panel", "2 Panels", "3 Panels"),
                        selected = (panelCount - 1).coerceIn(0, 2),
                        onSelect = { idx ->
                            panelCount = idx + 1
                            DisplayPrefs.setVerticalPanelCount(context, panelCount)
                        },
                    )
                    Text(
                        when (panelCount) {
                            1 -> "Full-screen Map/Focus above the dock"
                            3 -> "Map + Media + Live Car Info / TPMS / Parked PiP panel"
                            else -> "Classic Map + Media split"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ---- Interactive Portrait Preview ----
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            VerticalCanvasPreview(
                profile = previewProfile,
                panelCount = panelCount,
                thirdPercent = thirdPercent.roundToInt(),
                thirdContent = thirdContent,
                cluster = cluster,
                useMetric = useMetric,
                mapPercent = effectiveMapPercent,
                isAuto = mapShare == 0,
                swapped = swapped,
                floatingDock = floatingDock,
                dockScalePercent = dockScale.roundToInt(),
                gapPercent = gapPercent.roundToInt(),
                cornerPercent = cornerPercent.roundToInt(),
                safeInsets = safeInsets,
                wallpaper = wallpaper,
                dotPercent = AssistiveDot.sizePercent(context).takeIf { dotEnabled },
                night = night,
                onDragSplit = { nextPercent ->
                    val clamped = nextPercent.coerceIn(DisplayPrefs.VERTICAL_MAP_SHARE_MIN, DisplayPrefs.VERTICAL_MAP_SHARE_MAX)
                    mapShare = clamped
                },
                onDragFinished = {
                    if (mapShare != 0) {
                        DisplayPrefs.setVerticalMapShare(context, mapShare)
                    }
                },
            )
        }

        // ---- 3rd Panel Settings (when opted in) ----
        if (panelCount == 3) {
            item {
                Spacer(Modifier.height(Defaults.SpaceMedium))
                SectionTitle("3rd Panel Configuration")
                SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Defaults.SpaceMedium), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("3rd Panel Content", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        SegmentedChoice(
                            options = thirdChoices.map { it.second },
                            selected = thirdChoices.indexOfFirst { it.first == thirdContent }.coerceAtLeast(0),
                            onSelect = { idx ->
                                thirdContent = thirdChoices[idx].first
                                DisplayPrefs.setVerticalThirdPanelContent(context, thirdContent)
                            },
                        )
                    }
                }
                Spacer(Modifier.height(Defaults.SpaceSmall))
                SettingsGroup(
                    listOf { s ->
                        SettingsSliderItem(
                            title = "3rd Panel Height",
                            subtitle = "Space reserved above the dock for the bottom widget strip",
                            icon = R.drawable.ic_layers,
                            value = thirdPercent,
                            range = DisplayPrefs.VERTICAL_THIRD_PERCENT_MIN.toFloat()..DisplayPrefs.VERTICAL_THIRD_PERCENT_MAX.toFloat(),
                            steps = (DisplayPrefs.VERTICAL_THIRD_PERCENT_MAX - DisplayPrefs.VERTICAL_THIRD_PERCENT_MIN) / 1 - 1,
                            valueText = "${thirdPercent.roundToInt()}%",
                            onChange = { thirdPercent = it },
                            onFinished = { DisplayPrefs.setVerticalThirdPanelPercent(context, thirdPercent.roundToInt()) },
                            shape = s,
                        )
                    },
                )
            }
        }

        // ---- Quick Split Presets & Swap (2 & 3 panel modes) ----
        if (panelCount >= 2) {
            item {
                Spacer(Modifier.height(Defaults.SpaceMedium))
                SectionTitle("Quick Split Presets")
                val presets = listOf(0 to "Auto", 50 to "50/50", 60 to "60/40", 65 to "65/35", 75 to "75/25", 40 to "40/60")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { (value, label) ->
                        val active = mapShare == value
                        Surface(
                            shape = RoundedCornerShape(Defaults.CornerLarge),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier =
                                Modifier
                                    .height(48.dp)
                                    .testTag("vertical_preset_${value}")
                                    .clip(RoundedCornerShape(Defaults.CornerLarge))
                                    .clickable {
                                        mapShare = value
                                        DisplayPrefs.setVerticalMapShare(context, value)
                                    },
                        ) {
                            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Defaults.SpaceSmall))
                PillButton(
                    text = if (swapped) "Media on Top (Swap)" else "Map on Top (Swap)",
                    onClick = {
                        swapped = !swapped
                        VirtualLauncher.setDashboardPanesSwapped(context, swapped)
                    },
                    tone = PillTone.Tonal,
                    icon = R.drawable.ic_swap,
                    modifier = Modifier.fillMaxWidth().testTag("vertical_swap_panes_button"),
                    height = 48.dp,
                )
            }
        }

        // ---- Split, Dock & Card Controls ----
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SectionTitle("Pane & Dock Tuning")
            SettingsGroup(
                listOf(
                    { s ->
                        SettingsSliderItem(
                            title = "Map Height Share",
                            subtitle = if (panelCount == 1) "Full height in 1-panel mode" else if (mapShare == 0) "Auto (drag preview or slide)" else "Custom vertical split",
                            icon = R.drawable.ic_menu_map,
                            value = effectiveMapPercent.toFloat(),
                            range = DisplayPrefs.VERTICAL_MAP_SHARE_MIN.toFloat()..DisplayPrefs.VERTICAL_MAP_SHARE_MAX.toFloat(),
                            steps = (DisplayPrefs.VERTICAL_MAP_SHARE_MAX - DisplayPrefs.VERTICAL_MAP_SHARE_MIN) / 5 - 1,
                            valueText = if (panelCount == 1) "100%" else if (mapShare == 0) "Auto" else "$mapShare / ${100 - mapShare}",
                            onChange = {
                                if (panelCount >= 2) mapShare = it.roundToInt()
                            },
                            onFinished = {
                                if (panelCount >= 2) DisplayPrefs.setVerticalMapShare(context, mapShare)
                            },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSegmentItem(
                            title = "Dock Style",
                            subtitle = "Floating pill over wallpaper or full edge-to-edge bar",
                            options = listOf("Bar", "Floating"),
                            selected = if (floatingDock) 1 else 0,
                            onSelect = { idx ->
                                floatingDock = idx == 1
                                DockPrefs.setFloating(context, floatingDock)
                            },
                            shape = s,
                            icon = R.drawable.ic_menu_dock,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Dock Size",
                            subtitle = "Bottom bar height on portrait screens",
                            icon = R.drawable.ic_dock_dashboard,
                            value = dockScale,
                            range = DisplayPrefs.VERTICAL_DOCK_SCALE_MIN.toFloat()..DisplayPrefs.VERTICAL_DOCK_SCALE_MAX.toFloat(),
                            steps = (DisplayPrefs.VERTICAL_DOCK_SCALE_MAX - DisplayPrefs.VERTICAL_DOCK_SCALE_MIN) / 5 - 1,
                            valueText = "${dockScale.roundToInt()}%",
                            onChange = { dockScale = it },
                            onFinished = { DisplayPrefs.setVerticalDockScale(context, dockScale.roundToInt()) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Card Spacing & Margins",
                            subtitle = "Gap between panels and screen edges",
                            icon = R.drawable.ic_layers,
                            value = gapPercent,
                            range = DisplayPrefs.VERTICAL_GAP_MIN.toFloat()..DisplayPrefs.VERTICAL_GAP_MAX.toFloat(),
                            steps = (DisplayPrefs.VERTICAL_GAP_MAX - DisplayPrefs.VERTICAL_GAP_MIN) / 10 - 1,
                            valueText = "${gapPercent.roundToInt()}%",
                            onChange = { gapPercent = it },
                            onFinished = { DisplayPrefs.setVerticalGapPercent(context, gapPercent.roundToInt()) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Corner Radius",
                            subtitle = "Roundness of dashboard panels",
                            icon = R.drawable.ic_menu_display,
                            value = cornerPercent,
                            range = DisplayPrefs.VERTICAL_CORNER_MIN.toFloat()..DisplayPrefs.VERTICAL_CORNER_MAX.toFloat(),
                            steps = 17,
                            valueText = "${cornerPercent.roundToInt()}%",
                            onChange = { cornerPercent = it },
                            onFinished = { DisplayPrefs.setVerticalCornerPercent(context, cornerPercent.roundToInt()) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSwitchItem(
                            title = "Show Assistive Dot in Preview",
                            checked = dotEnabled,
                            onToggle = {
                                dotEnabled = it
                                AssistiveDot.setEnabled(context, it)
                            },
                            icon = R.drawable.ic_dot,
                            shape = s,
                        )
                    },
                ),
            )
        }

        // ---- Safe Area Margins ----
        item {
            Spacer(Modifier.height(Defaults.SpaceMedium))
            SectionTitle("Safe Area Margins (${previewProfile.shortLabel})")
            PageNote("Keep content clear of Uconnect status bars, HVAC controls, or curved screen edges (0–20%).")
            SettingsGroup(
                listOf(
                    { s ->
                        SettingsSliderItem(
                            title = "Top Margin",
                            value = safeInsets.top.toFloat(),
                            range = 0f..20f,
                            steps = 19,
                            valueText = "${safeInsets.top}%",
                            onChange = { safeInsets = safeInsets.copy(top = it.roundToInt()) },
                            onFinished = { RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Bottom Margin",
                            value = safeInsets.bottom.toFloat(),
                            range = 0f..20f,
                            steps = 19,
                            valueText = "${safeInsets.bottom}%",
                            onChange = { safeInsets = safeInsets.copy(bottom = it.roundToInt()) },
                            onFinished = { RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Left Margin",
                            value = safeInsets.left.toFloat(),
                            range = 0f..20f,
                            steps = 19,
                            valueText = "${safeInsets.left}%",
                            onChange = { safeInsets = safeInsets.copy(left = it.roundToInt()) },
                            onFinished = { RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets) },
                            shape = s,
                        )
                    },
                    { s ->
                        SettingsSliderItem(
                            title = "Right Margin",
                            value = safeInsets.right.toFloat(),
                            range = 0f..20f,
                            steps = 19,
                            valueText = "${safeInsets.right}%",
                            onChange = { safeInsets = safeInsets.copy(right = it.roundToInt()) },
                            onFinished = { RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets) },
                            shape = s,
                        )
                    },
                ),
            )
        }

        // ---- Apply / Reset Actions ----
        item {
            Spacer(Modifier.height(Defaults.SpaceLarge))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    text = "Reset Defaults",
                    onClick = {
                        DisplayPrefs.resetVerticalLayout(context)
                        panelCount = DisplayPrefs.VERTICAL_PANEL_COUNT_DEFAULT
                        thirdPercent = DisplayPrefs.VERTICAL_THIRD_PERCENT_DEFAULT.toFloat()
                        thirdContent = DisplayPrefs.THIRD_PANEL_TELEMETRY
                        mapShare = DisplayPrefs.VERTICAL_MAP_SHARE_DEFAULT
                        dockScale = DisplayPrefs.VERTICAL_DOCK_SCALE_DEFAULT.toFloat()
                        gapPercent = DisplayPrefs.VERTICAL_GAP_DEFAULT.toFloat()
                        cornerPercent = DisplayPrefs.VERTICAL_CORNER_DEFAULT.toFloat()
                        safeInsets = VisibleArea.Insets()
                        RamDisplayProfile.resetSafeInsets(context, selectedProfile)
                        swapped = false
                        VirtualLauncher.setDashboardPanesSwapped(context, false)
                        model.snack("Vertical layout reset to defaults")
                    },
                    tone = PillTone.Outlined,
                    modifier = Modifier.weight(1f).testTag("vertical_reset_button"),
                    height = 48.dp,
                )
                PillButton(
                    text = "Apply Live",
                    onClick = {
                        DisplayPrefs.setVerticalPanelCount(context, panelCount)
                        DisplayPrefs.setVerticalThirdPanelPercent(context, thirdPercent.roundToInt())
                        DisplayPrefs.setVerticalThirdPanelContent(context, thirdContent)
                        DisplayPrefs.setVerticalMapShare(context, mapShare)
                        DisplayPrefs.setVerticalDockScale(context, dockScale.roundToInt())
                        DisplayPrefs.setVerticalGapPercent(context, gapPercent.roundToInt())
                        DisplayPrefs.setVerticalCornerPercent(context, cornerPercent.roundToInt())
                        RamDisplayProfile.setSafeInsets(context, selectedProfile, safeInsets)
                        if (VirtualLauncher.streamWidthPx > 0) {
                            VirtualLauncher.requestRelayout("vertical layout editor")
                            model.snack("Applied live layout to car screen")
                        } else {
                            model.snack("Vertical layout saved for next connection")
                        }
                    },
                    tone = PillTone.Primary,
                    modifier = Modifier.weight(1f).testTag("vertical_apply_live_button"),
                    height = 48.dp,
                )
            }
        }
    }
}

@Composable
private fun VerticalCanvasPreview(
    profile: RamDisplayProfile,
    panelCount: Int,
    thirdPercent: Int,
    thirdContent: String,
    cluster: ClusterProbe.Snapshot,
    useMetric: Boolean,
    mapPercent: Int,
    isAuto: Boolean,
    swapped: Boolean,
    floatingDock: Boolean,
    dockScalePercent: Int,
    gapPercent: Int,
    cornerPercent: Int,
    safeInsets: VisibleArea.Insets,
    wallpaper: ImageBitmap?,
    dotPercent: Int?,
    night: Boolean,
    onDragSplit: (Int) -> Unit,
    onDragFinished: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val aspect = profile.widthPx.toFloat() / profile.heightPx.coerceAtLeast(1)

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .widthIn(max = 276.dp)
                    .fillMaxWidth(0.78f)
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(Defaults.CornerLargeIncreased))
                    .background(scheme.surfaceContainerHighest)
                    .border(2.dp, scheme.outlineVariant, RoundedCornerShape(Defaults.CornerLargeIncreased))
                    .testTag("vertical_layout_preview"),
        ) {
            val w = maxWidth
            val h = maxHeight
            val px = w / profile.widthPx.toFloat()
            val short = minOf(profile.widthPx, profile.heightPx).toFloat()
            val metric = (short / 720f).coerceIn(0.4f, 3f)
            val gapFactor = gapPercent / 100f
            val cornerFactor = cornerPercent / 100f
            val margin = px * 12f * metric * gapFactor
            val gap = px * 12f * metric * gapFactor
            val corner = px * 20f * metric * cornerFactor
            val dockScale =
                DockPrefs.widthPercent(LocalContext.current) / 100f *
                    VirtualLauncher.BOTTOM_DOCK_FACTOR *
                    (dockScalePercent / 100f)
            val dockThickness = (px * maxOf(126f * short / 540f * dockScale, 80f * dockScale)).coerceIn(22.dp, h * 0.2f)

            if (wallpaper != null) {
                Image(wallpaper, contentDescription = "Wallpaper preview", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }

            // Safe-area inset calculations
            val safeTop = h * (safeInsets.top / 100f)
            val safeBottom = h * (safeInsets.bottom / 100f)
            val safeLeft = w * (safeInsets.left / 100f)
            val safeRight = w * (safeInsets.right / 100f)
            val innerW = (w - safeLeft - safeRight).coerceAtLeast(40.dp)
            val innerH = (h - safeTop - safeBottom).coerceAtLeast(80.dp)
            val appH = (innerH - dockThickness).coerceAtLeast(40.dp)
            val cardW = (innerW - margin * 2).coerceAtLeast(20.dp)
            val topPaneY = safeTop + margin

            val usableTotal = (appH - margin * 2).coerceAtLeast(24.dp)
            val thirdH =
                if (panelCount == 3) {
                    ((usableTotal - gap * 2) * (thirdPercent / 100f)).coerceAtLeast(36.dp)
                } else {
                    0.dp
                }
            val splitAreaH =
                when (panelCount) {
                    1 -> usableTotal
                    3 -> (usableTotal - thirdH - gap * 2).coerceAtLeast(40.dp)
                    else -> (usableTotal - gap).coerceAtLeast(36.dp)
                }

            if (panelCount == 1) {
                PreviewPaneCard(
                    modifier = Modifier.offset(x = safeLeft + margin, y = topPaneY).size(cardW, splitAreaH),
                    corner = corner,
                    isMap = true,
                    label = "Full Screen (1 Panel)",
                    accent = scheme.primaryContainer,
                    ink = scheme.onPrimaryContainer,
                    icon = R.drawable.ic_menu_map,
                )
            } else {
                val mapFrac = (mapPercent / 100f).coerceIn(0.30f, 0.80f)
                val mapH = splitAreaH * mapFrac
                val mediaH = (splitAreaH - mapH).coerceAtLeast(20.dp)
                val topPaneH = if (swapped) mediaH else mapH
                val bottomPaneH = if (swapped) mapH else mediaH
                val bottomPaneY = topPaneY + topPaneH + gap
                val handleCenterY = topPaneY + topPaneH + gap / 2f

                PreviewPaneCard(
                    modifier = Modifier.offset(x = safeLeft + margin, y = topPaneY).size(cardW, topPaneH),
                    corner = corner,
                    isMap = !swapped,
                    label = if (!swapped) (if (isAuto) "Map (Auto)" else "Map $mapPercent%") else "Media ${100 - mapPercent}%",
                    accent = if (!swapped) scheme.primaryContainer else scheme.tertiaryContainer,
                    ink = if (!swapped) scheme.onPrimaryContainer else scheme.onTertiaryContainer,
                    icon = if (!swapped) R.drawable.ic_menu_map else R.drawable.ic_music,
                )

                PreviewPaneCard(
                    modifier = Modifier.offset(x = safeLeft + margin, y = bottomPaneY).size(cardW, bottomPaneH),
                    corner = corner,
                    isMap = swapped,
                    label = if (swapped) (if (isAuto) "Map (Auto)" else "Map $mapPercent%") else "Media ${100 - mapPercent}%",
                    accent = if (swapped) scheme.primaryContainer else scheme.tertiaryContainer,
                    ink = if (swapped) scheme.onPrimaryContainer else scheme.onTertiaryContainer,
                    icon = if (swapped) R.drawable.ic_menu_map else R.drawable.ic_music,
                )

                if (panelCount == 3) {
                    val thirdY = bottomPaneY + bottomPaneH + gap
                    ThirdPanelPreviewCard(
                        modifier = Modifier.offset(x = safeLeft + margin, y = thirdY).size(cardW, thirdH),
                        corner = corner,
                        content = thirdContent,
                        cluster = cluster,
                        useMetric = useMetric,
                    )
                }

                // Interactive drag handle (48.dp touch target centered on split line)
                val usablePx = with(density) { splitAreaH.toPx() }.coerceAtLeast(1f)
                val currentMapFracState = rememberUpdatedState(mapPercent)
                val currentSwappedState = rememberUpdatedState(swapped)
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .offset(y = handleCenterY - 24.dp)
                            .testTag("vertical_split_drag_handle")
                            .pointerInput(usablePx) {
                                var dragStartFrac = 0f
                                var accumulated = 0f
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        dragStartFrac = currentMapFracState.value / 100f
                                        accumulated = 0f
                                    },
                                    onDragEnd = { onDragFinished() },
                                    onDragCancel = { onDragFinished() },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        accumulated += dragAmount
                                        val delta = (if (currentSwappedState.value) -accumulated else accumulated) / usablePx
                                        onDragSplit(((dragStartFrac + delta) * 100f).roundToInt())
                                    },
                                )
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primary,
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.width(18.dp).height(3.dp).clip(CircleShape).background(scheme.onPrimary))
                            Text(
                                "$mapPercent%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimary,
                            )
                        }
                    }
                }
            }

            // Bottom dock preview
            val dockX = if (floatingDock) safeLeft + margin else safeLeft
            val dockW = if (floatingDock) (innerW - margin * 2).coerceAtLeast(24.dp) else innerW
            val dockH = if (floatingDock) (dockThickness - margin).coerceAtLeast(18.dp) else dockThickness
            val dockY = safeTop + innerH - dockThickness
            val dockCorner = if (floatingDock) dockH / 2 else 0.dp
            Box(
                modifier =
                    Modifier
                        .offset(x = dockX, y = dockY)
                        .size(dockW, dockH)
                        .clip(RoundedCornerShape(dockCorner))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .then(
                            if (floatingDock) {
                                Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(dockCorner))
                            } else {
                                Modifier
                            },
                        ).padding(horizontal = 12.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_dock_home),
                    contentDescription = "Dock home",
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.CenterStart).size((dockH * 0.48f).coerceIn(10.dp, 20.dp)),
                )
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .size((dockH * 0.42f).coerceIn(8.dp, 16.dp))
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.45f)),
                        )
                    }
                }
                Text(
                    "12:30",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }

            if (dotPercent != null) {
                val hPx = with(density) { h.roundToPx() }
                val dotBitmap =
                    remember(dotPercent, hPx, night) {
                        AssistiveDot.renderDot(night, (hPx * AssistiveDot.dotFractionOfHeight(dotPercent)).toInt().coerceAtLeast(16)).asImageBitmap()
                    }
                Image(
                    dotBitmap,
                    contentDescription = "Assistive dot",
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = safeRight + margin),
                )
            }

            val shade = Color.Red.copy(alpha = 0.18f)
            if (safeTop > 0.dp) Box(Modifier.fillMaxWidth().height(safeTop).background(shade).align(Alignment.TopCenter))
            if (safeBottom > 0.dp) Box(Modifier.fillMaxWidth().height(safeBottom).background(shade).align(Alignment.BottomCenter))
            if (safeLeft > 0.dp) Box(Modifier.fillMaxHeight().width(safeLeft).background(shade).align(Alignment.CenterStart))
            if (safeRight > 0.dp) Box(Modifier.fillMaxHeight().width(safeRight).background(shade).align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun PreviewPaneCard(
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    isMap: Boolean,
    label: String,
    accent: Color,
    ink: Color,
    icon: Int,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(corner))
                .background(accent.copy(alpha = if (isMap) 0.9f else 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(icon), contentDescription = label, tint = ink, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = ink)
        }
    }
}

@Composable
private fun ThirdPanelPreviewCard(
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    content: String,
    cluster: ClusterProbe.Snapshot,
    useMetric: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(corner))
                .background(scheme.secondaryContainer.copy(alpha = 0.92f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (content) {
            DisplayPrefs.THIRD_PANEL_TPMS -> {
                val tp = cluster.tirePressuresPsi
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("TPMS Tires", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = scheme.onSecondaryContainer)
                    Text(
                        if (tp.size >= 4) "FL ${tp[0].roundToInt()} · FR ${tp[1].roundToInt()}  |  RL ${tp[2].roundToInt()} · RR ${tp[3].roundToInt()} PSI" else "Waiting for TPMS sensor…",
                        fontSize = 10.sp,
                        color = scheme.onSecondaryContainer,
                    )
                }
            }
            DisplayPrefs.THIRD_PANEL_PARKED_PIP -> {
                val state = ParkStateGate.evaluate(cluster)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Parked-Only PiP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = scheme.onSecondaryContainer)
                    Text(
                        if (state.allowsVideo) "PARKED · Ready" else "${state.label} (Locked)",
                        fontSize = 10.sp,
                        color = if (state.allowsVideo) Color(0xFF2E7D32) else scheme.onSecondaryContainer,
                    )
                }
            }
            DisplayPrefs.THIRD_PANEL_MEDIA_MINI -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_media_prev), contentDescription = "Previous", tint = scheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
                    Icon(painterResource(R.drawable.ic_media_play), contentDescription = "Play", tint = scheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
                    Icon(painterResource(R.drawable.ic_media_next), contentDescription = "Next", tint = scheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
                }
            }
            else -> {
                val spd = if (useMetric) cluster.speedKmh?.let { "${it.roundToInt()} km/h" } else cluster.speedMph?.let { "${it.roundToInt()} mph" }
                val fuel = cluster.fuelPercent?.let { "Fuel $it%" }
                val temp = cluster.outsideTempC?.let { if (useMetric) "${it.roundToInt()}°C" else "${(it * 9 / 5 + 32).roundToInt()}°F" }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Car Info Strip", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = scheme.onSecondaryContainer)
                    Text(
                        listOfNotNull(spd, fuel, temp).takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Speed · Fuel · Temp · Doors",
                        fontSize = 10.sp,
                        color = scheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}
