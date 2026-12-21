package io.github.ezn24.droidcar.aa

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Captures what an Android Auto head unit advertises for instrument cluster video,
 * HUD turn-by-turn navigation status, and live read-only vehicle telemetry sensors.
 */
object ClusterProbe {
    data class Snapshot(
        val aaConnected: Boolean = false,
        val protocolVersion: String = "—",
        val clusterVideoAdvertised: Boolean = false,
        val clusterVideoDetail: String = "Not advertised by head unit yet",
        val clusterMirrorActive: Boolean = false,
        val clusterFramesSent: Long = 0L,
        val clusterResolution: String = "—",
        val navStatusAvailable: Boolean = false,
        val navStatusActive: Boolean = false,
        val navWantsImages: Boolean = false,
        val navImageOptions: String = "—",
        val navMinIntervalMs: Int = 0,
        val lastHudAction: String = "None",
        val telemetry: Map<String, String> = emptyMap(),
        val availableSensors: List<String> = emptyList(),
        // Structured live telemetry (read-only from actual vehicle sensors)
        val speedKmh: Double? = null,
        val speedMph: Double? = null,
        val cruiseEngaged: Boolean? = null,
        val cruiseSetSpeed: Int? = null,
        val rpm: Int? = null,
        val gear: String? = null,
        val parkingBrakeEngaged: Boolean? = null,
        val fuelPercent: Int? = null,
        val rangeKm: Int? = null,
        val lowFuel: Boolean = false,
        val outsideTempC: Double? = null,
        val compassDeg: Double? = null,
        val tirePressuresPsi: List<Double> = emptyList(),
        val openDoors: List<String> = emptyList(),
        val nightMode: Boolean? = null,
        val hazardsOn: Boolean = false,
    ) {
        /**
         * Strictly reflects real vehicle sensors: true only when the car reports parking brake engaged
         * or gear in PARK and is not moving.
         */
        val isMoving: Boolean
            get() = (speedKmh ?: 0.0) > 1.5

        val isParked: Boolean
            get() = !isMoving && (parkingBrakeEngaged == true || gear.equals("PARK", ignoreCase = true) || gear == "P")
    }

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    fun update(transform: (Snapshot) -> Snapshot) {
        _state.value = transform(_state.value)
    }

    fun resetSession() {
        _state.value = Snapshot()
    }
}
