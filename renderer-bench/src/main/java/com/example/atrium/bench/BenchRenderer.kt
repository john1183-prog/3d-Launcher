package com.example.atrium.bench

import android.view.View

enum class BenchWorkload { A, B }

data class BenchStats(
  val workload: String = "A",
  val firstFrameSubmitMs: Float = 0f,
  val totalPssMb: Float = 0f,
  val nativePssMb: Float = 0f,
  val javaHeapMb: Float = 0f,
  val nativeHeapMb: Float = 0f,
  val thermalStatus: String = "unavailable",
  val fps: Int = 0,
  val frameMs: Float = 0f,
  val p50FrameMs: Float = 0f,
  val p95FrameMs: Float = 0f,
  val p99FrameMs: Float = 0f,
  val maxFrameMs: Float = 0f,
  val gpuFrameMs: Float = 0f,
  val p95GpuFrameMs: Float = 0f,
  val maxGpuFrameMs: Float = 0f,
  val gpuTimingSource: String = "unavailable",
  val cpuSubmitMs: Float = 0f,
  val p95CpuSubmitMs: Float = 0f,
  val objects: Int = 0,
  val cards: Int = 0,
  val batches: Int = 0,
)

interface BenchRenderer {
  val view: View
  fun onResume()
  fun onPause()
  fun release()
  fun requestFrame()
  fun setAnimating(enabled: Boolean)
  fun setWorkload(workload: BenchWorkload)
  fun addCard(): Int
  fun look(deltaX: Float, deltaY: Float)
  fun pick(x: Float, y: Float, width: Int, height: Int): String?
  fun resetCamera()
}


data class FrameTimeSummary(
  val averageMs: Float,
  val p50Ms: Float,
  val p95Ms: Float,
  val p99Ms: Float,
  val maxMs: Float,
)

const val BENCH_WARMUP_DURATION_NS = 3_000_000_000L

/** Bounded rolling frame-time sample window; avoids unbounded benchmark allocations. */
class FrameTimeWindow(private val capacity: Int = 240) {
  private val samples = FloatArray(capacity)
  private val sortedScratch = FloatArray(capacity)
  private var next = 0
  private var size = 0

  init {
    require(capacity > 0) { "FrameTimeWindow capacity must be positive" }
  }

  fun add(frameMs: Float) {
    // Preserve real stalls: clipping at 200 ms hides severe jank and biases
    // average/P95/P99 downward. Ignore only values that cannot be measurements.
    if (!frameMs.isFinite() || frameMs <= 0f) return
    samples[next] = frameMs
    next = (next + 1) % capacity
    if (size < capacity) size++
  }

  fun clear() {
    next = 0
    size = 0
  }

  fun summary(): FrameTimeSummary {
    if (size == 0) return FrameTimeSummary(0f, 0f, 0f, 0f, 0f)
    samples.copyInto(sortedScratch, endIndex = size)
    sortedScratch.sort(0, size)
    var total = 0f
    for (i in 0 until size) total += sortedScratch[i]
    val average = total / size
    fun percentile(fraction: Float): Float {
      val index = (kotlin.math.ceil(size * fraction).toInt() - 1).coerceIn(0, size - 1)
      return sortedScratch[index]
    }
    return FrameTimeSummary(average, percentile(0.50f), percentile(0.95f), percentile(0.99f), sortedScratch[size - 1])
  }
}
