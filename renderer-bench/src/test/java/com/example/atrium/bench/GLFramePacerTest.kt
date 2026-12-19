package com.example.atrium.bench

import org.junit.Assert.assertEquals
import org.junit.Test

class GLFramePacerTest {
  @Test
  fun idleRendererUsesLowFrequencyFallbackPolling() {
    val decision = GLFramePacer.decide(
      isAnimating = false,
      isPowerSave = false,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = false,
    )
    assertEquals(FramePacingAction.SLEEP_MS, decision.action)
    assertEquals(350L, decision.delayMs)
  }

  @Test
  fun powerSavingIdleRendererSleepsUntilExplicitlyWoken() {
    val decision = GLFramePacer.decide(
      isAnimating = false,
      isPowerSave = true,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = false,
    )
    assertEquals(FramePacingAction.SLEEP_INDEFINITE, decision.action)
  }

  @Test
  fun opaqueCoveredRendererSleepsEvenWhenAnimationIsRequested() {
    val decision = GLFramePacer.decide(
      isAnimating = true,
      isPowerSave = false,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = true,
    )
    assertEquals(FramePacingAction.SLEEP_INDEFINITE, decision.action)
  }

  @Test
  fun normalAnimationTargetsApproximatelySixtyFramesPerSecond() {
    val decision = GLFramePacer.decide(
      isAnimating = true,
      isPowerSave = false,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = false,
    )
    assertEquals(FramePacingAction.ACTIVE_INTERVAL_MS, decision.action)
    assertEquals(16L, decision.delayMs)
  }

  @Test
  fun constrainedAnimationTargetsApproximatelyThirtyFramesPerSecond() {
    val decisions = listOf(
      GLFramePacer.decide(true, true, false, false, false),
      GLFramePacer.decide(true, false, true, false, false),
      GLFramePacer.decide(true, false, false, true, false),
    )
    decisions.forEach {
      assertEquals(FramePacingAction.ACTIVE_INTERVAL_MS, it.action)
      assertEquals(33L, it.delayMs)
    }
  }
}
