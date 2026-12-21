package io.github.ezn24.droidcar.launcher.settings

import android.content.Context

/**
 * Which protocol "Start connection" (and car-entry auto-connect) brings up: CarPlay or Android Auto.
 * Legacy CarLife and CarLink (ICCOA) protocols have been removed.
 */
enum class ConnectProtocol(
    val carPlay: Boolean = false,
    val androidAuto: Boolean = false,
) {
    CARPLAY(carPlay = true),
    ANDROID_AUTO(androidAuto = true),
}

object ConnectProtocolPrefs {
    private const val PREFS = "settings"
    private const val KEY = "connect_protocol"

    fun get(context: Context): ConnectProtocol =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
            ?.let { name -> ConnectProtocol.entries.firstOrNull { it.name == name } }
            ?: ConnectProtocol.CARPLAY

    fun set(
        context: Context,
        protocol: ConnectProtocol,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, protocol.name)
            .apply()
    }
}
