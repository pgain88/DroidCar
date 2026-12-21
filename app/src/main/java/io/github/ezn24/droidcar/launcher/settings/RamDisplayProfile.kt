package io.github.ezn24.droidcar.launcher.settings

import android.content.Context

/**
 * Display profiles tailored for Ram Uconnect 5 screens.
 *
 * Physical/panel resolutions & orientations:
 *  - 8.4" Uconnect 5: landscape 1024x768 (4:3, ~152 ppi -> 160 dpi baseline)
 *  - 12" Uconnect 5: portrait 1200x1920 (5:8 vertical, ~186 ppi -> 190 dpi baseline)
 *  - 14.5" Uconnect 5 (2025+ Ram 1500/HD): portrait 1600x2560 (5:8 vertical, ~208 ppi -> 220 dpi baseline)
 */
enum class RamDisplayProfile(
    val id: String,
    val label: String,
    val shortLabel: String,
    val widthPx: Int,
    val heightPx: Int,
    val baseDpi: Int,
    val portrait: Boolean,
    /** Target logical width in dp for portrait app/keyboard scaling so IME isn't oversized or cramped. */
    val portraitTargetDp: Float,
) {
    AUTO(
        id = "auto",
        label = "Auto-detect Ram screen",
        shortLabel = "Auto",
        widthPx = 0,
        heightPx = 0,
        baseDpi = 0,
        portrait = false,
        portraitTargetDp = 412f,
    ),
    RAM_8_4(
        id = "ram_8_4",
        label = "8.4\" Uconnect 5 (Landscape 1024×768)",
        shortLabel = "8.4\"",
        widthPx = 1024,
        heightPx = 768,
        baseDpi = 160,
        portrait = false,
        portraitTargetDp = 412f,
    ),
    RAM_12(
        id = "ram_12",
        label = "12\" Uconnect 5 (Portrait 1200×1920)",
        shortLabel = "12\"",
        widthPx = 1200,
        heightPx = 1920,
        baseDpi = 190,
        portrait = true,
        portraitTargetDp = 440f,
    ),
    RAM_14_5(
        id = "ram_14_5",
        label = "14.5\" Uconnect 5 (Portrait 1600×2560)",
        shortLabel = "14.5\"",
        widthPx = 1600,
        heightPx = 2560,
        baseDpi = 220,
        portrait = true,
        portraitTargetDp = 480f,
    ),
    ;

    val resolutionText: String
        get() = if (this == AUTO) "Auto" else "${widthPx}×$heightPx @ ${baseDpi} DPI"

    companion object {
        private const val PREFS = "settings"
        private const val KEY_PROFILE = "ram_display_profile"
        private const val KEY_LAST_DETECTED = "ram_display_last_detected"

        fun fromId(id: String?): RamDisplayProfile = entries.firstOrNull { it.id == id } ?: AUTO

        fun selected(context: Context): RamDisplayProfile =
            fromId(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PROFILE, AUTO.id))

        fun setSelected(
            context: Context,
            profile: RamDisplayProfile,
        ) {
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PROFILE, profile.id)
                .apply()
        }

        fun lastDetected(context: Context): RamDisplayProfile {
            val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_DETECTED, null)
            return entries.firstOrNull { it != AUTO && it.id == id } ?: RAM_14_5
        }

        /**
         * Infers the matching Ram display profile from the head unit's advertised canvas size.
         * Vertical/portrait screens are classified as 14.5" when tall (>= 2100 px) or 12" otherwise.
         */
        fun detect(
            width: Int,
            height: Int,
        ): RamDisplayProfile {
            if (width <= 0 || height <= 0) return RAM_14_5
            val isPortrait = height > width
            return when {
                isPortrait && maxOf(width, height) >= 2100 -> RAM_14_5
                isPortrait -> RAM_12
                else -> RAM_8_4
            }
        }

        /** Resolves the active profile: returns the forced override or auto-detects from [reportedW]x[reportedH]. */
        fun resolve(
            context: Context,
            reportedW: Int,
            reportedH: Int,
        ): RamDisplayProfile {
            val detected = detect(reportedW, reportedH)
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_DETECTED, detected.id)
                .apply()
            val chosen = selected(context)
            return if (chosen == AUTO) detected else chosen
        }

        /**
         * Computes the target density DPI for the video stream canvas, preventing oversized keyboards/search bars
         * on tall portrait Ram 12" / 14.5" displays while keeping touch targets readable.
         */
        fun streamDensityDpi(
            profile: RamDisplayProfile,
            streamW: Int,
            streamH: Int,
        ): Int {
            val shortSide = minOf(streamW, streamH).coerceAtLeast(1)
            return when (profile) {
                RAM_14_5 -> (profile.baseDpi * (shortSide / profile.widthPx.toFloat())).toInt().coerceIn(160, 420)
                RAM_12 -> (profile.baseDpi * (shortSide / profile.widthPx.toFloat())).toInt().coerceIn(140, 380)
                RAM_8_4 -> (profile.baseDpi * (shortSide / profile.heightPx.toFloat())).toInt().coerceIn(120, 360)
                AUTO -> (420f * shortSide / 540f).toInt().coerceIn(120, 1680)
            }
        }

        /**
         * Computes app-display density for portrait Ram screens so the on-screen keyboard and search UI
         * remain comfortably sized rather than filling half the screen.
         */
        fun portraitAppDensityDpi(
            context: Context,
            appWidth: Int,
            fallbackTargetDp: Float,
        ): Int {
            val chosen = selected(context)
            val effective = if (chosen == AUTO) lastDetected(context) else chosen
            val targetDp = if (effective.portrait) effective.portraitTargetDp else fallbackTargetDp
            return (appWidth / targetDp * 160f).toInt().coerceIn(160, 480)
        }

        private fun activeProfileId(context: Context): String {
            val chosen = selected(context)
            return if (chosen == AUTO) lastDetected(context).id else chosen.id
        }

        private fun insetKey(
            profileId: String,
            side: String,
        ) = "ram_safe_${profileId}_$side"

        /**
         * Returns user-configured safe area margins in percent (0–20% per side) for the given or active profile.
         * Helpful on 14.5" and 12" Uconnect 5 screens where status/HVAC bars can overlap the projection frame.
         */
        fun safeInsets(
            context: Context,
            profile: RamDisplayProfile? = null,
        ): io.github.ezn24.droidcar.airplay.VisibleArea.Insets {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val id = (profile?.takeIf { it != AUTO } ?: selected(context).takeIf { it != AUTO } ?: lastDetected(context)).id
            return io.github.ezn24.droidcar.airplay.VisibleArea.Insets(
                left = prefs.getInt(insetKey(id, "l"), 0).coerceIn(0, 20),
                top = prefs.getInt(insetKey(id, "t"), 0).coerceIn(0, 20),
                right = prefs.getInt(insetKey(id, "r"), 0).coerceIn(0, 20),
                bottom = prefs.getInt(insetKey(id, "b"), 0).coerceIn(0, 20),
            )
        }

        fun setSafeInsets(
            context: Context,
            profile: RamDisplayProfile? = null,
            insets: io.github.ezn24.droidcar.airplay.VisibleArea.Insets,
        ) {
            val id = profile?.takeIf { it != AUTO }?.id ?: activeProfileId(context)
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt(insetKey(id, "l"), insets.left.coerceIn(0, 20))
                .putInt(insetKey(id, "t"), insets.top.coerceIn(0, 20))
                .putInt(insetKey(id, "r"), insets.right.coerceIn(0, 20))
                .putInt(insetKey(id, "b"), insets.bottom.coerceIn(0, 20))
                .apply()
        }

        fun resetSafeInsets(
            context: Context,
            profile: RamDisplayProfile? = null,
        ) {
            setSafeInsets(context, profile, io.github.ezn24.droidcar.airplay.VisibleArea.Insets())
        }
    }
}
