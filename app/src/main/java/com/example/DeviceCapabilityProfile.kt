package com.example

/**
 * Hardware and runtime signals used by the launcher quality policy.
 *
 * Nullable fields mean "not measured / unavailable", not zero. This model deliberately
 * contains no device-brand or model-name fields so policy decisions stay capability-based.
 */
data class DeviceCapabilityProfile(
    val apiLevel: Int?,
    val supportsGles3: Boolean?,
    val maxTextureSize: Int?,
    val memoryClassMb: Int?,
    val isLowRamDevice: Boolean?,
    val refreshRateHz: Float?,
    val rendererHealthy: Boolean = true,
    val thermalStatus: ThermalStatus = ThermalStatus.UNKNOWN,
    val powerSaveEnabled: Boolean = false,
)

enum class ThermalStatus {
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
    EMERGENCY,
    SHUTDOWN,
    UNKNOWN,
}

enum class QualityPreset {
    ECO,
    BALANCED,
    EXPRESSIVE;

    fun lower(): QualityPreset = when (this) {
        EXPRESSIVE -> BALANCED
        BALANCED -> ECO
        ECO -> ECO
    }

    fun higher(): QualityPreset = when (this) {
        ECO -> BALANCED
        BALANCED -> EXPRESSIVE
        EXPRESSIVE -> EXPRESSIVE
    }
}

/** User preference. AUTO delegates initial selection and adaptation to [QualityPolicy]. */
enum class QualityPreference {
    AUTO,
    ECO,
    BALANCED,
    EXPRESSIVE,
}

/**
 * A bounded, already-aggregated observation. The platform/renderer layer is responsible
 * for producing windows; policy code never polls Android APIs or runs per frame.
 */
data class QualityObservation(
    val frameTimeP95Ms: Float? = null,
    val sustainedSlowWindows: Int = 0,
    val stableWindows: Int = 0,
)

data class QualityDecision(
    val preset: QualityPreset,
    val reason: String,
    val temporarilyReduced: Boolean = false,
)

/**
 * Pure capability-driven policy. The same inputs always produce the same result.
 * Hysteresis is represented by window counters supplied by the observer, so this class
 * remains deterministic and trivial to unit test.
 */
object QualityPolicy {
    private const val SLOW_FRAME_P95_MS = 40f
    private const val STABLE_FRAME_P95_MS = 22f
    private const val SLOW_WINDOWS_TO_DOWNGRADE = 3
    private const val STABLE_WINDOWS_TO_UPGRADE = 5

    fun initialPreset(profile: DeviceCapabilityProfile): QualityPreset {
        if (!profile.rendererHealthy || profile.isLowRamDevice == true) return QualityPreset.ECO
        if ((profile.memoryClassMb ?: 0) in 1..192) return QualityPreset.ECO
        if ((profile.maxTextureSize ?: 0) in 1..2048) return QualityPreset.ECO

        val expressiveSignals = listOf(
            profile.memoryClassMb != null && profile.memoryClassMb >= 512,
            profile.supportsGles3 == true,
            profile.maxTextureSize != null && profile.maxTextureSize >= 8192,
            profile.refreshRateHz != null && profile.refreshRateHz >= 90f,
        ).count { it }

        return when {
            expressiveSignals >= 3 && profile.isLowRamDevice == false -> QualityPreset.EXPRESSIVE
            else -> QualityPreset.BALANCED
        }
    }

    fun decide(
        profile: DeviceCapabilityProfile,
        preference: QualityPreference,
        current: QualityPreset?,
        observation: QualityObservation = QualityObservation(),
    ): QualityDecision {
        val criticalPressure = profile.thermalStatus in setOf(
            ThermalStatus.SEVERE,
            ThermalStatus.CRITICAL,
            ThermalStatus.EMERGENCY,
            ThermalStatus.SHUTDOWN,
        ) || !profile.rendererHealthy

        if (profile.powerSaveEnabled) {
            return QualityDecision(
                preset = QualityPreset.ECO,
                reason = "power-save",
                temporarilyReduced = true,
            )
        }

        val preferred = when (preference) {
            QualityPreference.ECO -> QualityPreset.ECO
            QualityPreference.BALANCED -> QualityPreset.BALANCED
            QualityPreference.EXPRESSIVE -> QualityPreset.EXPRESSIVE
            QualityPreference.AUTO -> current ?: initialPreset(profile)
        }

        // Protect the device/launcher even when the user selected a manual preset.
        if (criticalPressure) {
            return QualityDecision(
                preset = preferred.lower(),
                reason = if (!profile.rendererHealthy) "renderer-unhealthy" else "critical-system-pressure",
                temporarilyReduced = true,
            )
        }

        if (preference != QualityPreference.AUTO) {
            return QualityDecision(preferred, "manual-preference")
        }

        val active = current ?: preferred
        val thermalPressure = profile.thermalStatus == ThermalStatus.MODERATE
        val framePressure = (observation.frameTimeP95Ms ?: 0f) >= SLOW_FRAME_P95_MS
        if ((thermalPressure || framePressure) &&
            observation.sustainedSlowWindows >= SLOW_WINDOWS_TO_DOWNGRADE
        ) {
            return QualityDecision(active.lower(), "sustained-performance-pressure")
        }

        val coolAndStable = profile.thermalStatus in setOf(ThermalStatus.NONE, ThermalStatus.LIGHT) &&
            (observation.frameTimeP95Ms == null ||
                observation.frameTimeP95Ms <= STABLE_FRAME_P95_MS)
        if (coolAndStable && observation.stableWindows >= STABLE_WINDOWS_TO_UPGRADE) {
            return QualityDecision(active.higher(), "sustained-headroom")
        }

        return QualityDecision(active, "within-current-budget")
    }
}
