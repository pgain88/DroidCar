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
        val navStatusAvailable: Boolean = false,
        val navStatusActive: Boolean = false,
        val navWantsImages: Boolean = false,
        val navImageOptions: String = "—",
        val navMinIntervalMs: Int = 0,
        val lastHudAction: String = "None",
        val telemetry: Map<String, String> = emptyMap(),
        val availableSensors: List<String> = emptyList(),
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    fun update(transform: (Snapshot) -> Snapshot) {
        _state.value = transform(_state.value)
    }

    fun resetSession() {
        _state.value = Snapshot()
    }
}
