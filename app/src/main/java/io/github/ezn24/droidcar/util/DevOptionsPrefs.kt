package io.github.ezn24.droidcar.util

import android.content.Context

/**
 * Developer & Uconnect 5 stability preferences used by the Developer screen,
 * SessionController, and AudioTestPlayer.
 */
object DevOptionsPrefs {
    enum class PowerPreset(
        val id: String,
        val label: String,
        val maxFps: Int,
        val scalePercentHint: Int,
        val description: String,
    ) {
        HIGH("high", "High", 60, 100, "Full resolution & 60 FPS (default)"),
        BALANCED("balanced", "Balanced", 45, 90, "45 FPS & slightly lower load"),
        BATTERY_SAVER("battery_saver", "Saver", 30, 80, "30 FPS for reduced battery drain"),
        ;

        companion object {
            fun fromId(id: String?): PowerPreset = entries.firstOrNull { it.id == id } ?: HIGH
        }
    }

    private const val PREFS = "dev_options"

    private const val KEY_UCONNECT_HARDENING = "uconnect_hardening"
    private const val KEY_CALL_VOICE_RECOVER = "call_voice_auto_recover"
    private const val KEY_THERMAL_THROTTLE = "thermal_throttle"
    private const val KEY_POWER_PRESET = "power_preset"
    private const val KEY_AUTO_RECONNECT = "auto_reconnect"
    private const val KEY_VOICE_ASSISTANT_PKG = "voice_assistant_pkg"
    private const val KEY_AUDIO_SAMPLE_RATE = "dev_audio_sample_rate"
    private const val KEY_AUDIO_BUFFER_FRAMES = "dev_audio_buffer_frames"
    private const val KEY_FPS_CAP = "dev_fps_cap"
    private const val KEY_LAST_AUDIO_VERDICT = "dev_last_audio_verdict"
    private const val KEY_AUDIO_HISTORY = "dev_audio_history"
    private const val KEY_EXP_CLUSTER_MIRROR = "exp_cluster_mirror"
    private const val KEY_EXP_PARKED_PIP = "exp_parked_pip"
    private const val KEY_EXP_PARKED_PIP_APP = "exp_parked_pip_app"
    private const val KEY_TELEMETRY_METRIC = "telemetry_metric_units"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Extra stabilization for 2025+ Ram Uconnect 5 sessions (keyframe recovery, longer post-call settle). */
    fun uconnectHardening(context: Context): Boolean = prefs(context).getBoolean(KEY_UCONNECT_HARDENING, true)

    fun setUconnectHardening(
        context: Context,
        enabled: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_UCONNECT_HARDENING, enabled).apply()

    /** Automatically recovers video/audio state and clears stale mic capture after phone calls or voice commands. */
    fun callVoiceAutoRecover(context: Context): Boolean = prefs(context).getBoolean(KEY_CALL_VOICE_RECOVER, true)

    fun setCallVoiceAutoRecover(
        context: Context,
        enabled: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_CALL_VOICE_RECOVER, enabled).apply()

    /**
     * Optional thermal FPS throttling. Defaults to OFF so maps are never dropped when the phone or cabin
     * warms up — Android and vehicle hardware manage critical thermal limits automatically.
     */
    fun thermalThrottle(context: Context): Boolean = prefs(context).getBoolean(KEY_THERMAL_THROTTLE, false)

    fun setThermalThrottle(
        context: Context,
        enabled: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_THERMAL_THROTTLE, enabled).apply()

    /** Optional battery/performance preset; defaults to [PowerPreset.HIGH]. */
    fun powerPreset(context: Context): PowerPreset = PowerPreset.fromId(prefs(context).getString(KEY_POWER_PRESET, PowerPreset.HIGH.id))

    fun setPowerPreset(
        context: Context,
        preset: PowerPreset,
    ) {
        prefs(context)
            .edit()
            .putString(KEY_POWER_PRESET, preset.id)
            .putInt(KEY_FPS_CAP, preset.maxFps)
            .apply()
    }

    /** Automatically attempt to reconnect after an unexpected drop (default ON for Uconnect 5). */
    fun autoReconnect(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_RECONNECT, true)

    fun setAutoReconnect(
        context: Context,
        enabled: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_AUTO_RECONNECT, enabled).apply()

    /** Optional custom voice assistant package; null uses the phone's default voice assistant. */
    fun voiceAssistantPackage(context: Context): String? =
        prefs(context).getString(KEY_VOICE_ASSISTANT_PKG, null)?.takeIf { it.isNotBlank() }

    fun setVoiceAssistantPackage(
        context: Context,
        packageName: String?,
    ) {
        val edit = prefs(context).edit()
        if (packageName.isNullOrBlank()) edit.remove(KEY_VOICE_ASSISTANT_PKG) else edit.putString(KEY_VOICE_ASSISTANT_PKG, packageName)
        edit.apply()
    }

    fun audioSampleRate(context: Context): Int = prefs(context).getInt(KEY_AUDIO_SAMPLE_RATE, 48_000)

    fun setAudioSampleRate(
        context: Context,
        hz: Int,
    ) = prefs(context).edit().putInt(KEY_AUDIO_SAMPLE_RATE, hz).apply()

    fun audioBufferFrames(context: Context): Int = prefs(context).getInt(KEY_AUDIO_BUFFER_FRAMES, 352)

    fun setAudioBufferFrames(
        context: Context,
        frames: Int,
    ) = prefs(context).edit().putInt(KEY_AUDIO_BUFFER_FRAMES, frames).apply()

    /** User-selectable dev FPS cap (24 / 30 / 45 / 60). Defaults to 60 ([PowerPreset.HIGH]). */
    fun fpsCap(context: Context): Int = prefs(context).getInt(KEY_FPS_CAP, 60).coerceIn(24, 60)

    fun setFpsCap(
        context: Context,
        fps: Int,
    ) = prefs(context).edit().putInt(KEY_FPS_CAP, fps.coerceIn(24, 60)).apply()

    fun lastAudioVerdict(context: Context): String = prefs(context).getString(KEY_LAST_AUDIO_VERDICT, "").orEmpty()

    fun recordAudioVerdict(
        context: Context,
        entry: String,
    ) {
        val existing = audioHistory(context).toMutableList()
        existing.add(0, entry)
        val trimmed = existing.take(20)
        prefs(context)
            .edit()
            .putString(KEY_LAST_AUDIO_VERDICT, entry)
            .putString(KEY_AUDIO_HISTORY, trimmed.joinToString("\n"))
            .apply()
    }

    fun audioHistory(context: Context): List<String> =
        prefs(context)
            .getString(KEY_AUDIO_HISTORY, "")
            .orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .toList()

    fun clearAudioHistory(context: Context) {
        prefs(context).edit().remove(KEY_AUDIO_HISTORY).remove(KEY_LAST_AUDIO_VERDICT).apply()
    }

    /** Experimental live secondary video stream to head-unit cluster displays (displayType != 0). */
    fun experimentalClusterMirror(context: Context): Boolean = prefs(context).getBoolean(KEY_EXP_CLUSTER_MIRROR, false)

    fun setExperimentalClusterMirror(
        context: Context,
        enabled: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_EXP_CLUSTER_MIRROR, enabled).apply()

    /** Experimental parked-only entertainment PiP gated strictly on genuine vehicle PARK/parking-brake sensors. */
    fun experimentalParkedPip(context: Context): Boolean = prefs(context).getBoolean(KEY_EXP_PARKED_PIP, false)

    fun setExperimentalParkedPip(
        context: Context,
        enabled: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_EXP_PARKED_PIP, enabled).apply()

    /** Selected app package name for parked-only entertainment PiP. */
    fun experimentalParkedPipApp(context: Context): String? =
        prefs(context).getString(KEY_EXP_PARKED_PIP_APP, null)?.takeIf { it.isNotBlank() }

    fun setExperimentalParkedPipApp(
        context: Context,
        packageName: String?,
    ) {
        val edit = prefs(context).edit()
        if (packageName.isNullOrBlank()) edit.remove(KEY_EXP_PARKED_PIP_APP) else edit.putString(KEY_EXP_PARKED_PIP_APP, packageName)
        edit.apply()
    }

    /** False = imperial (MPH / °F / mi / PSI), true = metric (km/h / °C / km). */
    fun telemetryMetric(context: Context): Boolean = prefs(context).getBoolean(KEY_TELEMETRY_METRIC, false)

    fun setTelemetryMetric(
        context: Context,
        metric: Boolean,
    ) = prefs(context).edit().putBoolean(KEY_TELEMETRY_METRIC, metric).apply()
}
