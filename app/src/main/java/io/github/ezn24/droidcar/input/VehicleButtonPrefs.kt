package io.github.ezn24.droidcar.input

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import io.github.ezn24.droidcar.launcher.VirtualLauncher
import io.github.ezn24.droidcar.util.IssueReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Configurable physical steering-wheel, dashboard, and rotary-knob buttons. */
enum class VehicleButton(
    val id: String,
    val label: String,
    val hint: String,
) {
    PREV("prev", "Previous / Rewind", "Steering wheel left or track back"),
    NEXT("next", "Next / Forward", "Steering wheel right or track next"),
    PLAY_PAUSE("play_pause", "Play / Pause", "Media play/pause toggle"),
    VOL_UP("vol_up", "Volume Up", "Steering wheel or dash volume up"),
    VOL_DOWN("vol_down", "Volume Down", "Steering wheel or dash volume down"),
    MUTE("mute", "Mute", "Audio mute button"),
    VOICE("voice", "Voice / Assistant", "VR / microphone button"),
    PHONE_ANSWER("phone_answer", "Phone Answer", "Accept incoming call"),
    PHONE_END("phone_end", "Phone Hang Up", "Decline or end call"),
    HOME("home", "Home", "CarPlay / dashboard home key"),
    BACK("back", "Back", "Back navigation key"),
    KNOB_CW("knob_cw", "Tune / Scroll CW", "Rotate knob clockwise"),
    KNOB_CCW("knob_ccw", "Tune / Scroll CCW", "Rotate knob counter-clockwise"),
    KNOB_PRESS("knob_press", "Tune / Scroll Press", "Press center of rotary knob"),
    ;

    companion object {
        fun fromConsumerUsage(usage: Int): VehicleButton? =
            when (usage) {
                0xB4, 0xB6 -> PREV
                0xB3, 0xB5 -> NEXT
                0xB0, 0xB1, 0xB9, 0xCD -> PLAY_PAUSE
                0xE9 -> VOL_UP
                0xEA -> VOL_DOWN
                0xE2 -> MUTE
                0xCF, 0xB2 -> VOICE
                0x223 -> HOME
                0x224 -> BACK
                else -> null
            }

        fun fromPhoneUsage(usage: Int): VehicleButton? =
            when (usage) {
                ConsumerKeys.PHONE_HOOK_SWITCH -> PHONE_ANSWER
                ConsumerKeys.PHONE_DROP -> PHONE_END
                ConsumerKeys.PHONE_MUTE -> MUTE
                else -> null
            }

        fun fromNavKey(keyCode: Int): VehicleButton? =
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> KNOB_CW
                KeyEvent.KEYCODE_DPAD_UP -> KNOB_CCW
                KeyEvent.KEYCODE_DPAD_CENTER -> KNOB_PRESS
                KeyEvent.KEYCODE_HOME -> HOME
                KeyEvent.KEYCODE_BACK -> BACK
                else -> null
            }
    }
}

/** Actions that can be bound to any [VehicleButton]. */
enum class ButtonAction(
    val id: String,
    val label: String,
) {
    DEFAULT("default", "Default car behavior"),
    MEDIA_PREV("media_prev", "Previous track"),
    MEDIA_NEXT("media_next", "Next track"),
    MEDIA_PLAY_PAUSE("media_play_pause", "Play / Pause"),
    VOL_UP("vol_up", "Volume up"),
    VOL_DOWN("vol_down", "Volume down"),
    MUTE("mute", "Toggle mute"),
    MAP_ZOOM_IN("map_zoom_in", "Zoom map in"),
    MAP_ZOOM_OUT("map_zoom_out", "Zoom map out"),
    VOICE_ASSISTANT("voice_assistant", "Voice assistant"),
    CAR_HOME("car_home", "Dashboard home"),
    CAR_BACK("car_back", "Navigate back"),
    EXPORT_DEV_LOG("export_dev_log", "Save private dev log"),
    OPEN_APP("open_app", "Open app shortcut…"),
    DISABLED("disabled", "Ignore / Disabled"),
    ;

    companion object {
        fun fromId(id: String?): ButtonAction = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Live record of incoming vehicle trigger events for the Developer screen listener. */
data class CarTriggerEvent(
    val timestampMs: Long,
    val source: String,
    val buttonLabel: String,
    val rawDetail: String,
    val actionLabel: String,
) {
    val formattedTime: String
        get() = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMs))
}

object VehicleButtonPrefs {
    private const val PREFS = "vehicle_buttons"
    private const val MAX_EVENTS = 60

    private val _events = MutableStateFlow<List<CarTriggerEvent>>(emptyList())
    val events: StateFlow<List<CarTriggerEvent>> = _events.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun actionFor(
        context: Context,
        button: VehicleButton,
    ): ButtonAction = ButtonAction.fromId(prefs(context).getString("act_${button.id}", ButtonAction.DEFAULT.id))

    fun setAction(
        context: Context,
        button: VehicleButton,
        action: ButtonAction,
    ) {
        prefs(context).edit().putString("act_${button.id}", action.id).apply()
    }

    fun appPackageFor(
        context: Context,
        button: VehicleButton,
    ): String? = prefs(context).getString("app_${button.id}", null)?.takeIf { it.isNotBlank() }

    fun setAppPackage(
        context: Context,
        button: VehicleButton,
        packageName: String?,
    ) {
        val edit = prefs(context).edit()
        if (packageName.isNullOrBlank()) edit.remove("app_${button.id}") else edit.putString("app_${button.id}", packageName)
        edit.apply()
    }

    fun longActionFor(
        context: Context,
        button: VehicleButton,
    ): ButtonAction = ButtonAction.fromId(prefs(context).getString("long_act_${button.id}", ButtonAction.DEFAULT.id))

    fun setLongAction(
        context: Context,
        button: VehicleButton,
        action: ButtonAction,
    ) {
        prefs(context).edit().putString("long_act_${button.id}", action.id).apply()
    }

    fun longAppPackageFor(
        context: Context,
        button: VehicleButton,
    ): String? = prefs(context).getString("long_app_${button.id}", null)?.takeIf { it.isNotBlank() }

    fun setLongAppPackage(
        context: Context,
        button: VehicleButton,
        packageName: String?,
    ) {
        val edit = prefs(context).edit()
        if (packageName.isNullOrBlank()) edit.remove("long_app_${button.id}") else edit.putString("long_app_${button.id}", packageName)
        edit.apply()
    }

    fun resetAll(context: Context) {
        prefs(context).edit().clear().apply()
    }

    /**
     * Launches the user's configured custom voice assistant app if one is set, or falls back to
     * [onDefaultVoice] (the phone's default voice assistant).
     */
    fun triggerVoiceAssistant(
        context: Context,
        onDefaultVoice: () -> Unit,
        log: (String) -> Unit,
    ) {
        val customPkg = io.github.ezn24.droidcar.util.DevOptionsPrefs.voiceAssistantPackage(context)
        if (customPkg.isNullOrBlank()) {
            onDefaultVoice()
            return
        }
        val voiceIntent =
            android.content.Intent(android.content.Intent.ACTION_VOICE_COMMAND).apply {
                setPackage(customPkg)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        val launchIntent =
            if (voiceIntent.resolveActivity(context.packageManager) != null) {
                voiceIntent
            } else {
                context.packageManager.getLaunchIntentForPackage(customPkg)
            }
        if (launchIntent == null) {
            log("VOICE: custom assistant $customPkg not launchable, falling back to phone default")
            onDefaultVoice()
            return
        }
        val onCar =
            launchIntent.component?.let { comp ->
                runCatching { VirtualLauncher.launchApp(comp) }.getOrDefault(false)
            } ?: false
        if (!onCar) {
            runCatching {
                launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            }.onFailure {
                log("VOICE: custom assistant $customPkg failed (${it.message}), falling back to phone default")
                onDefaultVoice()
            }
        }
        log("VOICE: triggered custom assistant $customPkg (carDisplay=$onCar)")
    }

    fun recordTrigger(
        source: String,
        buttonLabel: String,
        rawDetail: String,
        actionLabel: String,
    ) {
        val event =
            CarTriggerEvent(
                timestampMs = System.currentTimeMillis(),
                source = source,
                buttonLabel = buttonLabel,
                rawDetail = rawDetail,
                actionLabel = actionLabel,
            )
        _events.value = (listOf(event) + _events.value).take(MAX_EVENTS)
    }

    fun clearEvents() {
        _events.value = emptyList()
    }

    /**
     * Dispatches a mapped vehicle button action (short press).
     * Returns true if a custom action consumed the event; false if the caller should run its default behavior.
     */
    fun dispatch(
        context: Context,
        button: VehicleButton,
        source: String,
        rawDetail: String,
        onMediaKey: (Int) -> Unit,
        onNavKey: (Int) -> Unit,
        onVoice: () -> Unit,
        log: (String) -> Unit,
    ): Boolean =
        dispatchAction(
            context = context,
            button = button,
            action = actionFor(context, button),
            pkg = appPackageFor(context, button),
            source = source,
            rawDetail = rawDetail,
            pressLabel = button.label,
            onMediaKey = onMediaKey,
            onNavKey = onNavKey,
            onVoice = onVoice,
            log = log,
        )

    /**
     * Dispatches a mapped long-press vehicle button action.
     * Returns true if a custom long-press action consumed the event.
     */
    fun dispatchLong(
        context: Context,
        button: VehicleButton,
        source: String,
        rawDetail: String,
        onMediaKey: (Int) -> Unit,
        onNavKey: (Int) -> Unit,
        onVoice: () -> Unit,
        log: (String) -> Unit,
    ): Boolean =
        dispatchAction(
            context = context,
            button = button,
            action = longActionFor(context, button),
            pkg = longAppPackageFor(context, button),
            source = source,
            rawDetail = rawDetail,
            pressLabel = "${button.label} (Long)",
            onMediaKey = onMediaKey,
            onNavKey = onNavKey,
            onVoice = onVoice,
            log = log,
        )

    private fun dispatchAction(
        context: Context,
        button: VehicleButton,
        action: ButtonAction,
        pkg: String?,
        source: String,
        rawDetail: String,
        pressLabel: String,
        onMediaKey: (Int) -> Unit,
        onNavKey: (Int) -> Unit,
        onVoice: () -> Unit,
        log: (String) -> Unit,
    ): Boolean {
        val actionLabel = if (action == ButtonAction.OPEN_APP && pkg != null) "Open $pkg" else action.label
        recordTrigger(source, pressLabel, rawDetail, actionLabel)
        if (action == ButtonAction.DEFAULT) return false
        log("BUTTON: $pressLabel ($rawDetail) -> $actionLabel")
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        when (action) {
            ButtonAction.DEFAULT -> return false
            ButtonAction.DISABLED -> return true
            ButtonAction.MEDIA_PREV -> onMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ButtonAction.MEDIA_NEXT -> onMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            ButtonAction.MEDIA_PLAY_PAUSE -> onMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ButtonAction.VOL_UP ->
                am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            ButtonAction.VOL_DOWN ->
                am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            ButtonAction.MUTE ->
                am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            ButtonAction.MAP_ZOOM_IN -> onNavKey(KeyEvent.KEYCODE_ZOOM_IN)
            ButtonAction.MAP_ZOOM_OUT -> onNavKey(KeyEvent.KEYCODE_ZOOM_OUT)
            ButtonAction.VOICE_ASSISTANT -> triggerVoiceAssistant(context, onVoice, log)
            ButtonAction.CAR_HOME -> onNavKey(KeyEvent.KEYCODE_HOME)
            ButtonAction.CAR_BACK -> onNavKey(KeyEvent.KEYCODE_BACK)
            ButtonAction.EXPORT_DEV_LOG -> {
                runCatching {
                    val file =
                        IssueReport.writeTempReport(
                            context,
                            IssueReport.Kind.BUG,
                            IssueReport.Fields(
                                protocol = "CarPlay/AA",
                                car = "Ram / Stellantis",
                                logText = "Triggered by $pressLabel",
                            ),
                        )
                    log("BUTTON: saved dev log to ${file.name}")
                }
            }
            ButtonAction.OPEN_APP -> {
                if (pkg != null) {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                    val launchedOnCar =
                        launchIntent?.component?.let { comp ->
                            runCatching { VirtualLauncher.launchApp(comp) }.getOrDefault(false)
                        } ?: false
                    if (!launchedOnCar && launchIntent != null) {
                        runCatching {
                            launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launchIntent)
                        }
                    }
                }
            }
        }
        return true
    }
}
