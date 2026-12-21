package io.github.ezn24.droidcar.util

import io.github.ezn24.droidcar.aa.ClusterProbe
import io.github.ezn24.droidcar.audio.AudioEnhancer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParkStateAndAudioTest {
    @Test
    fun parkGateRejectsDrivingAndUnknownStates() {
        assertEquals(ParkStateGate.ParkState.UNKNOWN, ParkStateGate.evaluate(ClusterProbe.Snapshot()))
        assertEquals(
            ParkStateGate.ParkState.UNKNOWN,
            ParkStateGate.evaluate(ClusterProbe.Snapshot(aaConnected = true)),
        )
        assertEquals(
            ParkStateGate.ParkState.DRIVING,
            ParkStateGate.evaluate(
                ClusterProbe.Snapshot(
                    aaConnected = true,
                    parkingBrakeEngaged = true,
                    speedKmh = 12.0,
                ),
            ),
        )
        assertEquals(
            ParkStateGate.ParkState.DRIVING,
            ParkStateGate.evaluate(
                ClusterProbe.Snapshot(
                    aaConnected = true,
                    gear = "DRIVE",
                    parkingBrakeEngaged = false,
                    speedKmh = 0.0,
                ),
            ),
        )
        assertTrue(
            ParkStateGate.evaluate(
                ClusterProbe.Snapshot(
                    aaConnected = true,
                    gear = "PARK",
                    speedKmh = 0.0,
                ),
            ).allowsVideo,
        )
        assertFalse(
            ParkStateGate.evaluate(
                ClusterProbe.Snapshot(
                    aaConnected = true,
                    gear = "REVERSE",
                    speedKmh = 0.0,
                ),
            ).allowsVideo,
        )
    }

    @Test
    fun audioEnhancerCurveCombinesBassVocalAndEq() {
        val flat = AudioEnhancer.Settings()
        assertEquals(0f, AudioEnhancer.curveDbAt(flat, 0), 0.001f)
        assertEquals(0f, AudioEnhancer.curveDbAt(flat, 6), 0.001f)

        val tuned = AudioEnhancer.Settings(enabled = true, bassBoost = 80, vocalBoost = 60, eqDb = List(10) { 2f })
        assertTrue(AudioEnhancer.curveDbAt(tuned, 0) > 8f)
        assertTrue(AudioEnhancer.curveDbAt(tuned, 6) > 5f)
    }
}
