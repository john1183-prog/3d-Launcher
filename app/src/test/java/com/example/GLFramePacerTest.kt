package com.example

import org.junit.Assert.assertEquals
import org.junit.Test

class GLFramePacerTest {
  @Test
  fun idleRendererWaitsIndefinitelyWithoutPolling() {
    val decision = GLFramePacer.decide(
      isAnimating = false,
      isPowerSave = false,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = false,
    )

    assertEquals(FramePacingAction.SLEEP_INDEFINITE, decision.action)
    assertEquals(-1L, decision.delayMs)
  }

  @Test
  fun coveredRendererWaitsIndefinitely() {
    val decision = GLFramePacer.decide(
      isAnimating = true,
      isPowerSave = false,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = true,
    )

    assertEquals(FramePacingAction.SLEEP_INDEFINITE, decision.action)
    assertEquals(-1L, decision.delayMs)
  }

  @Test
  fun activeRendererUsesNormalFrameInterval() {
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
  fun powerSaveUsesReducedFrameInterval() {
    val decision = GLFramePacer.decide(
      isAnimating = true,
      isPowerSave = true,
      isThermalThrottled = false,
      isReducedBackdrop = false,
      isOpaqueCovered = false,
    )

    assertEquals(FramePacingAction.ACTIVE_INTERVAL_MS, decision.action)
    assertEquals(33L, decision.delayMs)
  }

  @Test
  fun thermalPressureUsesReducedFrameInterval() {
    val decision = GLFramePacer.decide(
      isAnimating = true,
      isPowerSave = false,
      isThermalThrottled = true,
      isReducedBackdrop = false,
      isOpaqueCovered = false,
    )

    assertEquals(FramePacingAction.ACTIVE_INTERVAL_MS, decision.action)
    assertEquals(33L, decision.delayMs)
  }

  @Test
  fun reducedBackdropUsesReducedFrameInterval() {
    val decision = GLFramePacer.decide(
      isAnimating = true,
      isPowerSave = false,
      isThermalThrottled = false,
      isReducedBackdrop = true,
      isOpaqueCovered = false,
    )

    assertEquals(FramePacingAction.ACTIVE_INTERVAL_MS, decision.action)
    assertEquals(33L, decision.delayMs)
  }
}
