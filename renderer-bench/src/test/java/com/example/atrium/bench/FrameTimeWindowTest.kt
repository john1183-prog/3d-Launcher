package com.example.atrium.bench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameTimeWindowTest {
  @Test
  fun preservesLongStallsInsteadOfClippingThem() {
    val window = FrameTimeWindow(capacity = 10)
    window.add(16f)
    window.add(250f)
    window.add(900f)

    val summary = window.summary()
    assertEquals((16f + 250f + 900f) / 3f, summary.averageMs, 0.001f)
    assertEquals(900f, summary.p95Ms, 0f)
    assertEquals(900f, summary.p99Ms, 0f)
    assertEquals(900f, summary.maxMs, 0f)
  }

  @Test
  fun ignoresNonFiniteAndNonPositiveSamples() {
    val window = FrameTimeWindow(capacity = 10)
    window.add(Float.NaN)
    window.add(Float.POSITIVE_INFINITY)
    window.add(Float.NEGATIVE_INFINITY)
    window.add(0f)
    window.add(-4f)

    assertEquals(0f, window.summary().averageMs, 0f)
    assertEquals(0f, window.summary().p95Ms, 0f)
    assertEquals(0f, window.summary().maxMs, 0f)

    window.add(16f)
    assertEquals(16f, window.summary().averageMs, 0f)
  }

  @Test
  fun rollingWindowEvictsOldestSamples() {
    val window = FrameTimeWindow(capacity = 3)
    window.add(10f)
    window.add(20f)
    window.add(30f)
    window.add(40f)

    val summary = window.summary()
    assertEquals(30f, summary.averageMs, 0f)
    assertEquals(40f, summary.p95Ms, 0f)
    assertTrue(summary.p50Ms >= 20f)
  }

  @Test
  fun clearResetsWindow() {
    val window = FrameTimeWindow(capacity = 3)
    window.add(80f)
    window.clear()

    assertEquals(0f, window.summary().averageMs, 0f)
    window.add(12f)
    assertEquals(12f, window.summary().averageMs, 0f)
  }
}
