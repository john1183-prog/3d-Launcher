package com.example

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentLinkedQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlActionDrainTest {
  @Test
  fun drainsInFifoOrderAndLeavesExcessForNextFrame() {
    val queue = ConcurrentLinkedQueue<() -> Unit>()
    val executed = mutableListOf<Int>()
    repeat(11) { value -> queue.add { executed.add(value) } }

    val drained = drainGlActions(queue, maxActions = 4, budgetNs = Long.MAX_VALUE)

    assertEquals(4, drained)
    assertEquals(listOf(0, 1, 2, 3), executed)
    assertEquals(7, queue.size)

    val nextFrameDrained = drainGlActions(queue, maxActions = 8, budgetNs = Long.MAX_VALUE)
    assertEquals(7, nextFrameDrained)
    assertEquals((0..10).toList(), executed)
    assertTrue(queue.isEmpty())
  }

  @Test
  fun timeBudgetStopsBetweenActionsWithoutDroppingTheRemainder() {
    val queue = ConcurrentLinkedQueue<() -> Unit>()
    val executed = mutableListOf<Int>()
    repeat(3) { value -> queue.add { executed.add(value) } }
    var clockCalls = 0
    val clock = {
      clockCalls++
      if (clockCalls == 1) 0L else 2_000_000L
    }

    val drained = drainGlActions(queue, maxActions = 8, budgetNs = 1_000_000L, nowNs = clock)

    assertEquals(1, drained)
    assertEquals(listOf(0), executed)
    assertEquals(2, queue.size)
  }

  @Test
  fun alwaysExecutesOneActionWhenFirstActionExceedsBudget() {
    val queue = ConcurrentLinkedQueue<() -> Unit>()
    var executed = 0
    queue.add { executed++ }
    queue.add { executed++ }
    var clockCalls = 0
    val clock = {
      clockCalls++
      if (clockCalls == 1) 0L else 5_000_000L
    }

    val drained = drainGlActions(queue, maxActions = 8, budgetNs = 1_000_000L, nowNs = clock)

    assertEquals(1, drained)
    assertEquals(1, executed)
    assertEquals(1, queue.size)
  }

  @Test
  fun emptyQueueDoesNoWork() {
    val queue = ConcurrentLinkedQueue<() -> Unit>()

    assertEquals(0, drainGlActions(queue))
    assertTrue(queue.isEmpty())
  }
  @Test
  fun boundedQueueRejectsOverflowAndAcceptsWorkAfterDrain() {
    val queue = ArrayBlockingQueue<() -> Unit>(MAX_PENDING_GL_ACTIONS)
    repeat(MAX_PENDING_GL_ACTIONS) { assertTrue(queue.offer {}) }
    assertEquals(MAX_PENDING_GL_ACTIONS, queue.size)
    assertTrue(!queue.offer {})
    assertEquals(8, drainGlActions(queue))
    assertTrue(queue.offer {})
    assertEquals(MAX_PENDING_GL_ACTIONS - 7, queue.size)
  }

}
