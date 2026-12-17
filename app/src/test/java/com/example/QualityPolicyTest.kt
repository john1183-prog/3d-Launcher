package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityPolicyTest {
    @Test
    fun unknownCapabilitiesStartBalanced() {
        assertEquals(
            QualityPreset.BALANCED,
            QualityPolicy.initialPreset(DeviceCapabilityProfile(
                apiLevel = null,
                supportsGles3 = null,
                maxTextureSize = null,
                memoryClassMb = null,
                isLowRamDevice = null,
                refreshRateHz = null,
            )),
        )
    }

    @Test
    fun lowMemoryOrLowRamStartsEco() {
        val lowRam = DeviceCapabilityProfile(35, true, 8192, 512, true, 90f)
        val smallMemory = DeviceCapabilityProfile(35, true, 8192, 192, false, 60f)
        assertEquals(QualityPreset.ECO, QualityPolicy.initialPreset(lowRam))
        assertEquals(QualityPreset.ECO, QualityPolicy.initialPreset(smallMemory))
    }

    @Test
    fun expressiveRequiresSeveralIndependentCapabilitySignals() {
        val capable = DeviceCapabilityProfile(35, true, 8192, 768, false, 120f)
        assertEquals(QualityPreset.EXPRESSIVE, QualityPolicy.initialPreset(capable))
    }

    @Test
    fun oneSlowWindowDoesNotDowngrade() {
        val profile = balancedProfile()
        val result = QualityPolicy.decide(
            profile,
            QualityPreference.AUTO,
            QualityPreset.EXPRESSIVE,
            QualityObservation(frameTimeP95Ms = 55f, sustainedSlowWindows = 1),
        )
        assertEquals(QualityPreset.EXPRESSIVE, result.preset)
    }

    @Test
    fun sustainedSlowWindowsDowngradeOneTierOnly() {
        val result = QualityPolicy.decide(
            balancedProfile(),
            QualityPreference.AUTO,
            QualityPreset.EXPRESSIVE,
            QualityObservation(frameTimeP95Ms = 55f, sustainedSlowWindows = 3),
        )
        assertEquals(QualityPreset.BALANCED, result.preset)
        assertEquals("sustained-performance-pressure", result.reason)
    }

    @Test
    fun recoveryRequiresSeveralStableWindows() {
        val result = QualityPolicy.decide(
            balancedProfile(),
            QualityPreference.AUTO,
            QualityPreset.ECO,
            QualityObservation(frameTimeP95Ms = 16f, stableWindows = 4),
        )
        assertEquals(QualityPreset.ECO, result.preset)
    }

    @Test
    fun stableHeadroomRestoresOnlyOneTier() {
        val result = QualityPolicy.decide(
            balancedProfile().copy(thermalStatus = ThermalStatus.NONE),
            QualityPreference.AUTO,
            QualityPreset.ECO,
            QualityObservation(frameTimeP95Ms = 16f, stableWindows = 5),
        )
        assertEquals(QualityPreset.BALANCED, result.preset)
    }

    @Test
    fun manualPreferenceIsRespectedUnderNormalConditions() {
        val result = QualityPolicy.decide(
            balancedProfile(),
            QualityPreference.EXPRESSIVE,
            QualityPreset.ECO,
        )
        assertEquals(QualityPreset.EXPRESSIVE, result.preset)
        assertFalse(result.temporarilyReduced)
    }

    @Test
    fun batterySaverForcesEcoEvenWhenExpressiveIsSelected() {
        val profile = balancedProfile().copy(powerSaveEnabled = true)
        val result = QualityPolicy.decide(
            profile,
            QualityPreference.EXPRESSIVE,
            QualityPreset.EXPRESSIVE,
        )
        assertEquals(QualityPreset.ECO, result.preset)
        assertTrue(result.temporarilyReduced)
        assertEquals("power-save", result.reason)
    }

    @Test
    fun criticalThermalPressureTemporarilyReducesManualPreference() {
        val profile = balancedProfile().copy(thermalStatus = ThermalStatus.CRITICAL)
        val result = QualityPolicy.decide(profile, QualityPreference.EXPRESSIVE, QualityPreset.EXPRESSIVE)
        assertEquals(QualityPreset.BALANCED, result.preset)
        assertTrue(result.temporarilyReduced)
    }

    @Test
    fun unhealthyRendererFallsBackToEcoFromManualPreference() {
        val profile = balancedProfile().copy(rendererHealthy = false)
        val result = QualityPolicy.decide(profile, QualityPreference.EXPRESSIVE, QualityPreset.EXPRESSIVE)
        assertEquals(QualityPreset.BALANCED, result.preset)
        assertTrue(result.temporarilyReduced)
        assertEquals("renderer-unhealthy", result.reason)
    }

    private fun balancedProfile() = DeviceCapabilityProfile(
        apiLevel = 35,
        supportsGles3 = true,
        maxTextureSize = 4096,
        memoryClassMb = 384,
        isLowRamDevice = false,
        refreshRateHz = 60f,
    )
}
