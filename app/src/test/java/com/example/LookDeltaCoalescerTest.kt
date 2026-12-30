package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookDeltaCoalescerTest {
  @Test
  fun burstUsesOneQueuedTaskAndPreservesAccumulatedRotation() {
    val tasks = ArrayDeque<() -> Unit>()
    var consumedYaw = 0f
    var consumedPitch = 0f
    val coalescer = LookDeltaCoalescer(
      enqueue = { task -> tasks.addLast(task); true },
      consume = { yaw, pitchOffset, _, _, _ ->
        consumedYaw += yaw
        consumedPitch += pitchOffset
      },
    )

    coalescer.add(1.25f, -0.5f)
    coalescer.add(0.75f, 0.25f)
    coalescer.add(-0.5f, 0.25f)

    assertEquals(1, tasks.size)
    tasks.removeFirst().invoke()
    assertEquals(1.5f, consumedYaw, 0.0001f)
    assertEquals(0f, consumedPitch, 0.0001f)
    assertTrue(tasks.isEmpty())
  }

  @Test
  fun inputAfterDrainSchedulesNextTask() {
    val tasks = ArrayDeque<() -> Unit>()
    val consumed = mutableListOf<Pair<Float, Float>>()
    val coalescer = LookDeltaCoalescer(
      enqueue = { task -> tasks.addLast(task); true },
      consume = { yaw, pitchOffset, _, _, _ -> consumed.add(yaw to pitchOffset) },
    )

    coalescer.add(2f, 1f)
    tasks.removeFirst().invoke()
    coalescer.add(3f, -1f)

    assertEquals(1, tasks.size)
    tasks.removeFirst().invoke()
    assertEquals(listOf(2f to 1f, 3f to -1f), consumed)
  }

  @Test
  fun pitchClampCompositionMatchesSequentialEvents() {
    val tasks = ArrayDeque<() -> Unit>()
    var result = 60f
    val coalescer = LookDeltaCoalescer(
      enqueue = { task -> tasks.addLast(task); true },
      consume = { _, offset, min, max, _ -> result = (result + offset).coerceIn(min, max) },
    )

    coalescer.add(0f, 10f)
    coalescer.add(0f, -10f)
    tasks.removeFirst().invoke()

    assertEquals(54f, result, 0.0001f)
  }

  @Test
  fun multipleSmallEventsDoNotTripPerEventCancellationThreshold() {
    val tasks = ArrayDeque<() -> Unit>()
    var shouldCancel = false
    val coalescer = LookDeltaCoalescer(
      enqueue = { task -> tasks.addLast(task); true },
      consume = { _, _, _, _, cancel -> shouldCancel = cancel },
    )

    coalescer.add(0.8f, 0f)
    coalescer.add(0.8f, 0f)
    tasks.removeFirst().invoke()

    assertTrue(!shouldCancel)
  }

  @Test
  fun individualLargeLookEventStillRequestsAutoStairCancellation() {
    val tasks = ArrayDeque<() -> Unit>()
    var shouldCancel = false
    val coalescer = LookDeltaCoalescer(
      enqueue = { task -> tasks.addLast(task); true },
      consume = { _, _, _, _, cancel -> shouldCancel = cancel },
    )

    coalescer.add(0.2f, 0.2f)
    coalescer.add(1.3f, 0f)
    tasks.removeFirst().invoke()

    assertTrue(shouldCancel)
  }
  @Test
  fun rejectedQueueDrainResetsBurstAndAllowsLaterInput() {
    val tasks = ArrayDeque<() -> Unit>()
    var accept = false
    val consumed = mutableListOf<Float>()
    val coalescer = LookDeltaCoalescer(
      enqueue = { task ->
        if (accept) {
          tasks.addLast(task)
          true
        } else {
          false
        }
      },
      consume = { yaw, _, _, _, _ -> consumed.add(yaw) },
    )

    coalescer.add(9f, 0f)
    accept = true
    coalescer.add(2f, 0f)

    assertEquals(1, tasks.size)
    tasks.removeFirst().invoke()
    assertEquals(listOf(2f), consumed)
  }

}
