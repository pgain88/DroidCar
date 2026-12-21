package io.github.ezn24.droidcar.util

import io.github.ezn24.droidcar.aa.ClusterProbe

/**
 * Safety gate for parked-only entertainment and PiP overlays.
 * Driven strictly by real, live vehicle sensors (parking brake, gear, and speed) reported by the car.
 * No software override or spoof is provided.
 */
object ParkStateGate {
    enum class ParkState(
        val label: String,
        val allowsVideo: Boolean,
    ) {
        PARKED("Parked", allowsVideo = true),
        DRIVING("In Motion / Not Parked", allowsVideo = false),
        UNKNOWN("Waiting for Car Sensor", allowsVideo = false),
    }

    fun evaluate(snapshot: ClusterProbe.Snapshot): ParkState {
        if (!snapshot.aaConnected) return ParkState.UNKNOWN
        if (snapshot.isMoving) return ParkState.DRIVING
        val hasParkSignal = snapshot.parkingBrakeEngaged != null || snapshot.gear != null
        if (!hasParkSignal) return ParkState.UNKNOWN
        return if (snapshot.isParked) ParkState.PARKED else ParkState.DRIVING
    }

    fun current(): ParkState = evaluate(ClusterProbe.state.value)
}
