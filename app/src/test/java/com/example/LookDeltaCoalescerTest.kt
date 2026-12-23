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
      enqueue = tasks::addLast,
      consume = { yaw, pitch, _ ->
        consumedYaw += yaw
        consumedPitch += pitch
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
      enqueue = tasks::addLast,
      consume = { yaw, pitch, _ -> consumed.add(yaw to pitch) },
    )

    coalescer.add(2f, 1f)
    tasks.removeFirst().invoke()
    coalescer.add(3f, -1f)

    assertEquals(1, tasks.size)
    tasks.removeFirst().invoke()
    assertEquals(listOf(2f to 1f, 3f to -1f), consumed)
  }
}
