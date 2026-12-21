package io.github.ezn24.droidcar.bt

import android.content.Context

/**
 * "Auto-connect when getting in the car" and "Auto-launch app on car Bluetooth" switches (both default on).
 *
 * Read by [CarBluetoothReceiver] on every ACL broadcast (the process may have just been cold-started, so nothing is cached).
 */
object AutoConnectPrefs {
    private const val PREFS = "settings"
    private const val KEY = "auto_connect_on_bt"
    private const val KEY_AUTO_LAUNCH_APP = "auto_launch_app_on_bt"

    /** Default on: this is the "open the door and connect" switch; only disabled when the user turns it off. */
    const val DEFAULT = true

    /** Default on: bring DroidCar to the foreground when the car's Bluetooth connects. */
    const val DEFAULT_AUTO_LAUNCH_APP = true

    fun enabled(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY, DEFAULT)

    fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY, enabled)
            .apply()
    }

    fun autoLaunchApp(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_LAUNCH_APP, DEFAULT_AUTO_LAUNCH_APP)

    fun setAutoLaunchApp(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_LAUNCH_APP, enabled)
            .apply()
    }
}
