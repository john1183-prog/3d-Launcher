package com.example

/**
 * Coalesces high-frequency camera-look events into one GL-queue task per
 * pending burst. The first event determines queue ordering; later events
 * accumulate until that task is consumed.
 */
internal class LookDeltaCoalescer(
  private val enqueue: (() -> Unit) -> Unit,
  private val consume: (Float, Float, Boolean) -> Unit,
) {
  private val lock = Any()
  private var pendingYaw = 0f
  private var pendingPitch = 0f
  private var cancelAutoStair = false
  private var drainQueued = false

  fun add(deltaYaw: Float, deltaPitch: Float) {
    synchronized(lock) {
      pendingYaw += deltaYaw
      pendingPitch += deltaPitch
      cancelAutoStair = cancelAutoStair || kotlin.math.abs(deltaYaw) > 1.2f || kotlin.math.abs(deltaPitch) > 1.2f
      if (!drainQueued) {
        drainQueued = true
        enqueue(::drain)
      }
    }
  }

  private fun drain() {
    var yaw = 0f
    var pitch = 0f
    var shouldCancelAutoStair = false
    synchronized(lock) {
      yaw = pendingYaw
      pitch = pendingPitch
      shouldCancelAutoStair = cancelAutoStair
      pendingYaw = 0f
      pendingPitch = 0f
      cancelAutoStair = false
      drainQueued = false
    }
    if (yaw != 0f || pitch != 0f) consume(yaw, pitch, shouldCancelAutoStair)
  }
}
