package io.github.ezn24.droidcar.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import io.github.ezn24.droidcar.R

/**
 * Phone-side theme mode (System default, Light, Dark) and "pure black" OLED dark mode.
 */
object PhoneTheme {
    enum class Mode(
        val id: String,
        val label: String,
    ) {
        SYSTEM("system", "System"),
        LIGHT("light", "Light"),
        DARK("dark", "Dark"),
        ;

        companion object {
            fun fromId(id: String?): Mode = entries.firstOrNull { it.id == id } ?: SYSTEM
        }
    }

    private const val PREFS = "settings"
    private const val KEY = "pure_black"
    private const val KEY_MODE = "theme_mode"

    fun mode(context: Context): Mode = Mode.fromId(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, Mode.SYSTEM.id))

    fun setMode(
        context: Context,
        mode: Mode,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, mode.id)
            .apply()
    }

    fun pureBlack(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setPureBlack(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY, enabled)
            .apply()
    }

    fun isNight(context: Context): Boolean =
        when (mode(context)) {
            Mode.DARK -> true
            Mode.LIGHT -> false
            Mode.SYSTEM -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }

    /** Call before `setContentView`. */
    fun apply(activity: Activity) {
        if (pureBlack(activity)) activity.theme.applyStyle(R.style.ThemeOverlay_DroidCar_PureBlack, true)
    }
}
