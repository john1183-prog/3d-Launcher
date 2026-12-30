package com.example

/**
 * Coalesces high-frequency camera-look events into one GL-queue task per
 * pending burst. The first event determines queue ordering; later events
 * accumulate until that task is consumed.
 *
 * Pitch clamping is represented as an affine offset plus a clamped interval,
 * preserving the exact result of sequential per-event clamping.
 */
internal class LookDeltaCoalescer(
  private val enqueue: (() -> Unit) -> Boolean,
  private val consume: (Float, Float, Float, Float, Boolean) -> Unit,
) {
  private val lock = Any()
  private var pendingYaw = 0f
  private var pitchOffset = 0f
  private var pitchMin = -64f
  private var pitchMax = 64f
  private var cancelAutoStair = false
  private var drainQueued = false

  fun clear() {
    synchronized(lock) {
      pendingYaw = 0f
      pitchOffset = 0f
      pitchMin = -64f
      pitchMax = 64f
      cancelAutoStair = false
      drainQueued = false
    }
  }

  fun add(deltaYaw: Float, deltaPitch: Float) {
    synchronized(lock) {
      pendingYaw += deltaYaw
      pitchOffset += deltaPitch
      pitchMin = (pitchMin + deltaPitch).coerceIn(-64f, 64f)
      pitchMax = (pitchMax + deltaPitch).coerceIn(-64f, 64f)
      cancelAutoStair = cancelAutoStair || kotlin.math.abs(deltaYaw) > 1.2f ||
        kotlin.math.abs(deltaPitch) > 1.2f
      if (!drainQueued) {
        drainQueued = true
        if (!enqueue(::drain)) {
          // The bounded GL queue is full. Discard this burst and permit a later
          // input event to schedule a fresh drain rather than wedging the coalescer.
          pendingYaw = 0f
          pitchOffset = 0f
          pitchMin = -64f
          pitchMax = 64f
          cancelAutoStair = false
          drainQueued = false
        }
      }
    }
  }

  private fun drain() {
    var yaw = 0f
    var offset = 0f
    var min = -64f
    var max = 64f
    var shouldCancelAutoStair = false
    synchronized(lock) {
      yaw = pendingYaw
      offset = pitchOffset
      min = pitchMin
      max = pitchMax
      shouldCancelAutoStair = cancelAutoStair
      pendingYaw = 0f
      pitchOffset = 0f
      pitchMin = -64f
      pitchMax = 64f
      cancelAutoStair = false
      drainQueued = false
    }
    if (yaw != 0f || offset != 0f || min != -64f || max != 64f) {
      consume(yaw, offset, min, max, shouldCancelAutoStair)
    }
  }
}
