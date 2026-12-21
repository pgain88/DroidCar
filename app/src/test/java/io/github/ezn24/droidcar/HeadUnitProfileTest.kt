package io.github.ezn24.droidcar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadUnitProfileTest {
    @Test
    fun identifiesGenericForNonAdapterHeadUnits() {
        assertEquals(HeadUnitProfile.GENERIC, HeadUnitProfile.identify("Stellantis", "Uconnect 5"))
        assertEquals(HeadUnitProfile.GENERIC, HeadUnitProfile.identify("FCA", "HARMAN"))
        assertEquals(HeadUnitProfile.GENERIC, HeadUnitProfile.identify(null, null))
        assertEquals(HeadUnitProfile.GENERIC, HeadUnitProfile.ofIdentity("Stellantis Uconnect"))
        assertEquals(HeadUnitProfile.GENERIC, HeadUnitProfile.ofIdentity(""))
        assertEquals(HeadUnitProfile.GENERIC, HeadUnitProfile.ofIdentity(null))
        assertTrue(HeadUnitProfile.GENERIC.armsInput())
        assertTrue(HeadUnitProfile.GENERIC.sendsAudio())
        assertFalse(HeadUnitProfile.GENERIC.recheckHotspot())
        assertFalse(HeadUnitProfile.GENERIC.recordsWithFirstFrame())
        assertFalse(HeadUnitProfile.GENERIC.tunnelLinkOnly())
        assertEquals(25L, HeadUnitProfile.GENERIC.screenLatencyMs(alternate = false))
    }

    @Test
    fun heyincarRetryDoesNotApplyToOtherAdapters() {
        assertEquals(HeadUnitProfile.SMARTBOX, HeadUnitProfile.adapter("smartBox"))
        assertEquals(HeadUnitProfile.CARLINKIT, HeadUnitProfile.adapter("Carlinkit"))
        val hey = HeadUnitProfile.adapter("Auto_Link-D34D")
        assertEquals(HeadUnitProfile.HEYINCAR, hey)
        assertFalse(hey.retryService(1L, 15000L))
        assertTrue(hey.retryService(1L, 15001L))
        assertFalse(HeadUnitProfile.CARLINKIT.retryService(1L, 30000L))
        assertFalse(HeadUnitProfile.GENERIC.retryService(1L, 30000L))
    }
}
