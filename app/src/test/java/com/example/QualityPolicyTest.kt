package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityPolicyTest {
    @Test
    fun frameMonitorEmitsOnlyCompleteWindowsAndIgnoresInvalidSamples() {
        val monitor = FrameTimeQualityMonitor(windowSize = 10)
        repeat(9) { assertTrue(monitor.recordFrame(16f) == null) }
        assertTrue(monitor.recordFrame(Float.NaN) == null)
        val observation = monitor.recordFrame(16f)
        assertEquals(16f, observation?.frameTimeP95Ms ?: -1f, 0.001f)
        assertEquals(0, observation?.sustainedSlowWindows)
        assertEquals(1, observation?.stableWindows)
    }

    @Test
    fun frameMonitorRequiresThreeConsecutiveSlowWindows() {
        val monitor = FrameTimeQualityMonitor(windowSize = 10)
        var observation: QualityObservation? = null
        repeat(3) {
            repeat(10) { observation = monitor.recordFrame(48f) }
        }
        assertEquals(3, observation?.sustainedSlowWindows)
        assertEquals(0, observation?.stableWindows)
    }

    @Test
    fun frameMonitorResetsSlowStreakWhenPerformanceReturnsToMiddleBand() {
        val monitor = FrameTimeQualityMonitor(windowSize = 10)
        repeat(20) { monitor.recordFrame(48f) }
        var observation: QualityObservation? = null
        repeat(10) { observation = monitor.recordFrame(30f) }
        assertEquals(0, observation?.sustainedSlowWindows)
        assertEquals(0, observation?.stableWindows)
    }

    @Test
    fun frameMonitorResetClearsPartialWindowAndHysteresis() {
        val monitor = FrameTimeQualityMonitor(windowSize = 10)
        repeat(10) { monitor.recordFrame(48f) }
        monitor.reset()
        repeat(9) { assertTrue(monitor.recordFrame(16f) == null) }
        val observation = monitor.recordFrame(16f)
        assertEquals(1, observation?.stableWindows)
        assertEquals(0, observation?.sustainedSlowWindows)
    }

    @Test
    fun measuredFrameWindowsDriveDowngradeAndRecoveryEndToEnd() {
        val monitor = FrameTimeQualityMonitor(windowSize = 10)
        val profile = balancedProfile().copy(thermalStatus = ThermalStatus.NONE)
        var current = QualityPreset.EXPRESSIVE

        repeat(3) {
            repeat(9) { monitor.recordFrame(48f) }
            val observation = monitor.recordFrame(48f)!!
            current = QualityPolicy.decide(
                profile,
                QualityPreference.AUTO,
                current,
                observation,
            ).preset
        }
        assertEquals(QualityPreset.BALANCED, current)

        repeat(5) {
            repeat(9) { monitor.recordFrame(16f) }
            val observation = monitor.recordFrame(16f)!!
            current = QualityPolicy.decide(
                profile,
                QualityPreference.AUTO,
                current,
                observation,
            ).preset
        }
        assertEquals(QualityPreset.EXPRESSIVE, current)
    }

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
    fun constrainedTextureLimitStartsEco() {
        val constrained = DeviceCapabilityProfile(35, true, 2048, 384, false, 60f)
        assertEquals(QualityPreset.ECO, QualityPolicy.initialPreset(constrained))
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
