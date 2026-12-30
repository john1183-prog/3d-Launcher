package com.example

import java.util.Queue

internal const val MAX_GL_ACTIONS_PER_FRAME = 8
internal const val MAX_PENDING_GL_ACTIONS = 128
internal const val GL_ACTION_BUDGET_NS = 1_000_000L

/**
 * Runs queued UI-to-GL commands in FIFO order with a per-frame count and soft
 * time budget. At least one command is allowed through whenever the queue is
 * non-empty, so a slow frame cannot permanently starve the head command.
 *
 * A command is never discarded or pre-empted. The time budget is checked
 * between commands and therefore remains a soft limit.
 */
internal fun drainGlActions(
  queue: Queue<() -> Unit>,
  maxActions: Int = MAX_GL_ACTIONS_PER_FRAME,
  budgetNs: Long = GL_ACTION_BUDGET_NS,
  nowNs: () -> Long = System::nanoTime,
): Int {
  require(maxActions > 0) { "maxActions must be positive" }
  require(budgetNs >= 0L) { "budgetNs must not be negative" }

  val startNs = nowNs()
  var drained = 0
  while (drained < maxActions) {
    val action = queue.poll() ?: break
    action()
    drained++
    if (drained >= maxActions || nowNs() - startNs >= budgetNs) break
  }
  return drained
}
