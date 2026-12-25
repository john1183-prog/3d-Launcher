package com.example.atrium.bench

/**
 * Frame pacing policy shared by the benchmark's GLES render paths.
 *
 * Kept in this module deliberately: the benchmark is an independently buildable
 * Android application and must not rely on the launcher's app package.
 */
enum class FramePacingAction {
  SLEEP_INDEFINITE,
  SLEEP_MS,
  ACTIVE_INTERVAL_MS,
}

data class FramePacingDecision(
  val action: FramePacingAction,
  val delayMs: Long,
)

object GLFramePacer {
  fun decide(
    isAnimating: Boolean,
    isPowerSave: Boolean,
    isThermalThrottled: Boolean,
    isReducedBackdrop: Boolean,
    isOpaqueCovered: Boolean,
  ): FramePacingDecision {
    if (isOpaqueCovered) {
      return FramePacingDecision(FramePacingAction.SLEEP_INDEFINITE, -1L)
    }
    if (!isAnimating) {
      return if (isPowerSave || isThermalThrottled) {
        FramePacingDecision(FramePacingAction.SLEEP_INDEFINITE, -1L)
      } else {
        FramePacingDecision(FramePacingAction.SLEEP_MS, 350L)
      }
    }
    val intervalMs = if (isPowerSave || isThermalThrottled || isReducedBackdrop) 33L else 16L
    return FramePacingDecision(FramePacingAction.ACTIVE_INTERVAL_MS, intervalMs)
  }
}
