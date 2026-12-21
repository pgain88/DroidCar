package io.github.ezn24.droidcar.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tracks human-readable disconnect reasons and auto-reconnect state so the phone UI
 * and Developer screen can surface clear feedback instead of silent drops.
 */
object ConnectionStatus {
    data class Snapshot(
        val phase: String = "Idle",
        val lastDisconnectReason: String = "None",
        val lastDisconnectDetail: String = "",
        val lastDisconnectAtMs: Long = 0L,
        val reconnectAttempt: Int = 0,
        val reconnectMaxAttempts: Int = 5,
        val reconnecting: Boolean = false,
        val nextRetryInSec: Int = 0,
    ) {
        val formattedTime: String
            get() =
                if (lastDisconnectAtMs <= 0L) {
                    "—"
                } else {
                    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(lastDisconnectAtMs))
                }
    }

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    fun onConnected(protocol: String) {
        _state.value =
            _state.value.copy(
                phase = "Connected ($protocol)",
                reconnecting = false,
                reconnectAttempt = 0,
                nextRetryInSec = 0,
            )
    }

    fun onDisconnected(
        reason: String,
        detail: String = "",
    ) {
        _state.value =
            _state.value.copy(
                phase = "Disconnected",
                lastDisconnectReason = reason,
                lastDisconnectDetail = detail,
                lastDisconnectAtMs = System.currentTimeMillis(),
                reconnecting = false,
                nextRetryInSec = 0,
            )
    }

    fun onReconnectScheduled(
        attempt: Int,
        maxAttempts: Int,
        delaySec: Int,
    ) {
        _state.value =
            _state.value.copy(
                phase = "Reconnecting ($attempt/$maxAttempts in ${delaySec}s)",
                reconnectAttempt = attempt,
                reconnectMaxAttempts = maxAttempts,
                reconnecting = true,
                nextRetryInSec = delaySec,
            )
    }

    fun onReconnectStopped(message: String = "Idle") {
        _state.value =
            _state.value.copy(
                phase = message,
                reconnecting = false,
                nextRetryInSec = 0,
            )
    }

    fun clear() {
        _state.value = Snapshot()
    }
}
