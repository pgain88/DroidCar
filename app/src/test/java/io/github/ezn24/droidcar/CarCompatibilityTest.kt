package io.github.ezn24.droidcar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarCompatibilityTest {
    @Test
    fun resolvesAllHeadUnitsToOtherFamilyWithNoOverrides() {
        assertEquals(CarFamily.OTHER, CarFamily.ofIdentity("Stellantis Uconnect 5"))
        assertEquals(CarFamily.OTHER, CarFamily.ofIdentity("HARMAN"))
        assertEquals(CarFamily.OTHER, CarFamily.ofIdentity(""))
        assertEquals(CarFamily.OTHER, CarFamily.of("Stellantis", "Uconnect 5"))
        assertEquals(CarFamily.OTHER, CarFamily.of(null, null))
        assertTrue(CarFamily.OTHER.options().isEmpty())
    }

    @Test
    fun returnsNoCandidateProfiles() {
        val memory = ProfileMemory()
        for (fault in CompatibilityFault.entries) {
            assertNull(memory.candidate(CarFamily.OTHER, HeadUnitProfile.GENERIC, fault))
        }
    }
}
