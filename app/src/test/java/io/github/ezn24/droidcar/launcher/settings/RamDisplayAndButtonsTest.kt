package io.github.ezn24.droidcar.launcher.settings

import android.view.KeyEvent
import io.github.ezn24.droidcar.input.ConsumerKeys
import io.github.ezn24.droidcar.input.VehicleButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RamDisplayAndButtonsTest {
    @Test
    fun detectsRamScreenProfilesByResolutionAndOrientation() {
        assertEquals(RamDisplayProfile.RAM_14_5, RamDisplayProfile.detect(1600, 2560))
        assertEquals(RamDisplayProfile.RAM_12, RamDisplayProfile.detect(1200, 1920))
        assertEquals(RamDisplayProfile.RAM_8_4, RamDisplayProfile.detect(1024, 768))
        assertTrue(RamDisplayProfile.RAM_14_5.portrait)
        assertTrue(RamDisplayProfile.RAM_12.portrait)
        assertFalse(RamDisplayProfile.RAM_8_4.portrait)
    }

    @Test
    fun streamDensityDpiMatchesProfileBaseline() {
        assertEquals(220, RamDisplayProfile.streamDensityDpi(RamDisplayProfile.RAM_14_5, 1600, 2560))
        assertEquals(190, RamDisplayProfile.streamDensityDpi(RamDisplayProfile.RAM_12, 1200, 1920))
        assertEquals(160, RamDisplayProfile.streamDensityDpi(RamDisplayProfile.RAM_8_4, 1024, 768))
    }

    @Test
    fun expandedSteeringWheelConsumerKeysMapCorrectly() {
        assertEquals(KeyEvent.KEYCODE_VOLUME_UP, ConsumerKeys.keyCodeFor(0xE9))
        assertEquals(KeyEvent.KEYCODE_VOLUME_DOWN, ConsumerKeys.keyCodeFor(0xEA))
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, ConsumerKeys.keyCodeFor(0xE2))
        assertEquals(KeyEvent.KEYCODE_VOICE_ASSIST, ConsumerKeys.keyCodeFor(0xCF))
        assertEquals(KeyEvent.KEYCODE_HOME, ConsumerKeys.keyCodeFor(0x223))
        assertEquals(KeyEvent.KEYCODE_BACK, ConsumerKeys.keyCodeFor(0x224))
    }

    @Test
    fun vehicleButtonsResolveFromHidAndPhoneUsages() {
        assertEquals(VehicleButton.VOL_UP, VehicleButton.fromConsumerUsage(0xE9))
        assertEquals(VehicleButton.VOL_DOWN, VehicleButton.fromConsumerUsage(0xEA))
        assertEquals(VehicleButton.MUTE, VehicleButton.fromConsumerUsage(0xE2))
        assertEquals(VehicleButton.PREV, VehicleButton.fromConsumerUsage(0xB6))
        assertEquals(VehicleButton.NEXT, VehicleButton.fromConsumerUsage(0xB5))
        assertEquals(VehicleButton.PHONE_ANSWER, VehicleButton.fromPhoneUsage(ConsumerKeys.PHONE_HOOK_SWITCH))
        assertEquals(VehicleButton.PHONE_END, VehicleButton.fromPhoneUsage(ConsumerKeys.PHONE_DROP))
    }

    @Test
    fun powerPresetDefaultsToHighAndMapsFps() {
        val def = io.github.ezn24.droidcar.util.DevOptionsPrefs.PowerPreset.fromId("unknown")
        assertEquals(io.github.ezn24.droidcar.util.DevOptionsPrefs.PowerPreset.HIGH, def)
        assertEquals(60, io.github.ezn24.droidcar.util.DevOptionsPrefs.PowerPreset.HIGH.maxFps)
        assertEquals(45, io.github.ezn24.droidcar.util.DevOptionsPrefs.PowerPreset.BALANCED.maxFps)
        assertEquals(30, io.github.ezn24.droidcar.util.DevOptionsPrefs.PowerPreset.BATTERY_SAVER.maxFps)
    }

    @Test
    fun safeAreaInsetsReduceVisibleStreamRect() {
        val whole = io.github.ezn24.droidcar.airplay.VisibleArea.Rect(0, 0, 1600, 2560)
        val insets = io.github.ezn24.droidcar.airplay.VisibleArea.Insets(left = 0, top = 5, right = 0, bottom = 10)
        val rect = io.github.ezn24.droidcar.airplay.VisibleArea.inStream(whole, insets, 1600, 2560, 1600, 2560)
        assertEquals(1600, rect.width)
        assertTrue(rect.top >= 128)
        assertTrue(rect.height < 2560)
    }

    @Test
    fun connectionStatusTracksDisconnectAndReconnect() {
        io.github.ezn24.droidcar.util.ConnectionStatus.clear()
        io.github.ezn24.droidcar.util.ConnectionStatus.onConnected("Android Auto")
        assertEquals("Connected (Android Auto)", io.github.ezn24.droidcar.util.ConnectionStatus.state.value.phase)
        io.github.ezn24.droidcar.util.ConnectionStatus.onDisconnected("Wi-Fi dropped", "byPeer=true")
        assertEquals("Wi-Fi dropped", io.github.ezn24.droidcar.util.ConnectionStatus.state.value.lastDisconnectReason)
        io.github.ezn24.droidcar.util.ConnectionStatus.onReconnectScheduled(1, 5, 3)
        assertTrue(io.github.ezn24.droidcar.util.ConnectionStatus.state.value.reconnecting)
        io.github.ezn24.droidcar.util.ConnectionStatus.clear()
    }
}
