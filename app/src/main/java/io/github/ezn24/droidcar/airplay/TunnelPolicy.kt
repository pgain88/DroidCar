package io.github.ezn24.droidcar.airplay

/**
 * Whether the phone opens the iAP2 link over Wi-Fi itself, and whether it asks for stream type 130.
 * Unrelated brand-specific exceptions (BMW MGU, VW, Audi/Porsche/Skoda/Seat) have been removed.
 * Harman/Delphi legacy markers are retained since some Stellantis Uconnect units use Harman/Delphi hardware.
 */
object TunnelPolicy {
    enum class Detect {
        /** The phone sends the detect marker right after the screen SETUP. */
        AT_ONCE,

        /** Never; the car's marker is answered. */
        ANSWER_ONLY,
    }

    const val FALLBACK_MILLIS = 2_000L

    private val LEGACY_SUPPLIERS = listOf("harman", "delphi")

    /** [workedBefore] = this car projected with DroidCar already. */
    fun detect(
        identity: String,
        workedBefore: Boolean,
    ): Detect =
        if (workedBefore || LEGACY_SUPPLIERS.any { identity.contains(it, ignoreCase = true) }) {
            Detect.AT_ONCE
        } else {
            Detect.ANSWER_ONLY
        }

    /** A receiver that enables iAPChannel in the session SETUP wants the stream; fragile 475.x receivers opt in explicitly. */
    fun askForTunnelStream(
        identity: String,
        sourceVersion: String?,
        workedBefore: Boolean,
        channelEnabled: Boolean,
    ): Boolean = channelEnabled || workedBefore || !fragile(sourceVersion)

    private fun fragile(sourceVersion: String?) = sourceVersion?.startsWith("475.") == true
}
