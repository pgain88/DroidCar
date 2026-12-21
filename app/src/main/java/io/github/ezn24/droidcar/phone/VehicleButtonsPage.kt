package io.github.ezn24.droidcar.phone

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.input.ButtonAction
import io.github.ezn24.droidcar.input.VehicleButton
import io.github.ezn24.droidcar.input.VehicleButtonPrefs
import io.github.ezn24.droidcar.launcher.VirtualLauncher
import io.github.ezn24.droidcar.launcher.settings.matchesAppSearch
import io.github.ezn24.droidcar.phone.ui.AppPickerDialog
import io.github.ezn24.droidcar.phone.ui.ChoiceDialog
import io.github.ezn24.droidcar.phone.ui.SectionTitle
import io.github.ezn24.droidcar.phone.ui.SettingsGroup
import io.github.ezn24.droidcar.phone.ui.SettingsItem
import io.github.ezn24.droidcar.util.DevOptionsPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val VEHICLE_BUTTONS_ROUTE = 105

private data class ButtonEditTarget(
    val button: VehicleButton,
    val longPress: Boolean,
)

@Composable
fun VehicleButtonsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    var choosingPressFor by remember { mutableStateOf<VehicleButton?>(null) }
    var editingTarget by remember { mutableStateOf<ButtonEditTarget?>(null) }
    var pickingAppFor by remember { mutableStateOf<ButtonEditTarget?>(null) }
    var pickingVoiceAssistant by remember { mutableStateOf(false) }

    val needsApps = pickingAppFor != null || pickingVoiceAssistant
    val apps by produceState<List<VirtualLauncher.AppEntry>>(emptyList(), needsApps) {
        if (!needsApps) return@produceState
        value = withContext(Dispatchers.IO) { VirtualLauncher.cachedApps(context) }
    }

    val customVoicePkg = remember(revision) { DevOptionsPrefs.voiceAssistantPackage(context) }

    SubpageScaffold(title = "Vehicle Buttons", onBack = onBack) {
        item { SectionTitle("Voice Assistant") }
        item {
            SettingsGroup(
                listOf(
                    { shape ->
                        SettingsItem(
                            title = "Voice assistant app",
                            subtitle = customVoicePkg ?: "Phone default assistant",
                            icon = R.drawable.ic_call_mic,
                            shape = shape,
                            onClick = { pickingVoiceAssistant = true },
                        )
                    },
                    { shape ->
                        SettingsItem(
                            title = "Use phone default assistant",
                            subtitle = "Clear custom assistant override",
                            icon = R.drawable.ic_restart,
                            shape = shape,
                            onClick = {
                                DevOptionsPrefs.setVoiceAssistantPackage(context, null)
                                revision++
                            },
                        )
                    },
                ),
            )
        }
        item { SectionTitle("Steering Wheel & Media") }
        item {
            val mediaButtons =
                listOf(
                    VehicleButton.PREV,
                    VehicleButton.NEXT,
                    VehicleButton.PLAY_PAUSE,
                    VehicleButton.VOL_UP,
                    VehicleButton.VOL_DOWN,
                    VehicleButton.MUTE,
                )
            ButtonGroup(context, mediaButtons, revision) { choosingPressFor = it }
        }
        item { SectionTitle("Voice, Phone & Navigation") }
        item {
            val controlButtons =
                listOf(
                    VehicleButton.VOICE,
                    VehicleButton.PHONE_ANSWER,
                    VehicleButton.PHONE_END,
                    VehicleButton.HOME,
                    VehicleButton.BACK,
                )
            ButtonGroup(context, controlButtons, revision) { choosingPressFor = it }
        }
        item { SectionTitle("Tune / Scroll Knob") }
        item {
            val knobButtons =
                listOf(
                    VehicleButton.KNOB_CW,
                    VehicleButton.KNOB_CCW,
                    VehicleButton.KNOB_PRESS,
                )
            ButtonGroup(context, knobButtons, revision) { choosingPressFor = it }
        }
        item {
            Spacer(Modifier.height(12.dp))
            SettingsGroup(
                listOf { shape ->
                    SettingsItem(
                        title = "Reset all button mappings",
                        subtitle = "Restore default Ram / CarPlay tap & long-press behavior",
                        icon = R.drawable.ic_restart,
                        shape = shape,
                        onClick = {
                            VehicleButtonPrefs.resetAll(context)
                            revision++
                        },
                    )
                },
            )
        }
    }

    choosingPressFor?.let { button ->
        val tapAct = VehicleButtonPrefs.actionFor(context, button)
        val longAct = VehicleButtonPrefs.longActionFor(context, button)
        ChoiceDialog(
            title = button.label,
            options =
                listOf(
                    "Short press (${tapAct.label})",
                    "Long press (${longAct.label})",
                ),
            selected = 0,
            onDismiss = { choosingPressFor = null },
            onSelect = { idx ->
                choosingPressFor = null
                editingTarget = ButtonEditTarget(button, longPress = idx == 1)
            },
        )
    }

    editingTarget?.let { target ->
        val actions = ButtonAction.entries
        val currentAction =
            if (target.longPress) {
                VehicleButtonPrefs.longActionFor(context, target.button)
            } else {
                VehicleButtonPrefs.actionFor(context, target.button)
            }
        val currentIdx = actions.indexOf(currentAction).coerceAtLeast(0)
        ChoiceDialog(
            title = "${target.button.label} (${if (target.longPress) "Long press" else "Short press"})",
            options = actions.map { it.label },
            selected = currentIdx,
            onDismiss = { editingTarget = null },
            onSelect = { index ->
                val picked = actions[index]
                if (target.longPress) {
                    VehicleButtonPrefs.setLongAction(context, target.button, picked)
                } else {
                    VehicleButtonPrefs.setAction(context, target.button, picked)
                }
                revision++
                editingTarget = null
                if (picked == ButtonAction.OPEN_APP) {
                    pickingAppFor = target
                }
            },
        )
    }

    pickingAppFor?.let { target ->
        val currentPkg =
            if (target.longPress) {
                VehicleButtonPrefs.longAppPackageFor(context, target.button)
            } else {
                VehicleButtonPrefs.appPackageFor(context, target.button)
            }
        AppPickerDialog(
            title = "Shortcut for ${target.button.label} (${if (target.longPress) "Long" else "Tap"})",
            apps = apps,
            isSelected = { it.component.packageName == currentPkg },
            onPick = { entry ->
                if (target.longPress) {
                    VehicleButtonPrefs.setLongAppPackage(context, target.button, entry.component.packageName)
                } else {
                    VehicleButtonPrefs.setAppPackage(context, target.button, entry.component.packageName)
                }
                revision++
                pickingAppFor = null
            },
            onDismiss = { pickingAppFor = null },
            searchPlaceholder = "Search apps…",
            emptyText = "No apps found",
            matches = { query, entry -> matchesAppSearch(entry.label, entry.component.packageName, query) },
        )
    }

    if (pickingVoiceAssistant) {
        AppPickerDialog(
            title = "Custom Voice Assistant",
            apps = apps,
            isSelected = { it.component.packageName == customVoicePkg },
            onPick = { entry ->
                DevOptionsPrefs.setVoiceAssistantPackage(context, entry.component.packageName)
                revision++
                pickingVoiceAssistant = false
            },
            onDismiss = { pickingVoiceAssistant = false },
            searchPlaceholder = "Search assistant apps…",
            emptyText = "No apps found",
            matches = { query, entry -> matchesAppSearch(entry.label, entry.component.packageName, query) },
        )
    }
}

@Composable
private fun ButtonGroup(
    context: android.content.Context,
    buttons: List<VehicleButton>,
    revision: Int,
    onPick: (VehicleButton) -> Unit,
) {
    SettingsGroup(
        buttons.map { button ->
            { shape ->
                val tapAct = remember(revision) { VehicleButtonPrefs.actionFor(context, button) }
                val tapPkg = remember(revision) { VehicleButtonPrefs.appPackageFor(context, button) }
                val longAct = remember(revision) { VehicleButtonPrefs.longActionFor(context, button) }
                val longPkg = remember(revision) { VehicleButtonPrefs.longAppPackageFor(context, button) }
                val tapLabel = if (tapAct == ButtonAction.OPEN_APP && tapPkg != null) "Open $tapPkg" else tapAct.label
                val longLabel = if (longAct == ButtonAction.OPEN_APP && longPkg != null) "Open $longPkg" else longAct.label
                val detail = "Tap: $tapLabel • Hold: $longLabel"
                SettingsItem(
                    title = button.label,
                    subtitle = detail,
                    icon = R.drawable.ic_menu_display,
                    shape = shape,
                    onClick = { onPick(button) },
                )
            }
        },
    )
}
