package com.example.atrium.bench

import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper

data class BenchTelemetrySnapshot(
  val totalPssMb: Float,
  val nativePssMb: Float,
  val javaHeapMb: Float,
  val nativeHeapMb: Float,
  val thermalStatus: String,
)

class BenchTelemetry(context: Context) {
  private val appContext = context.applicationContext
  private val worker = HandlerThread("BenchTelemetry").apply { start() }
  private val workerHandler = Handler(worker.looper)
  private val mainHandler = Handler(Looper.getMainLooper())

  fun snapshotAsync(onResult: (BenchTelemetrySnapshot) -> Unit) {
    workerHandler.post {
      val result = snapshot()
      mainHandler.post { onResult(result) }
    }
  }

  fun close() {
    worker.quitSafely()
  }

  private fun snapshot(): BenchTelemetrySnapshot {
    val runtime = Runtime.getRuntime()
    val javaHeapBytes = runtime.totalMemory() - runtime.freeMemory()
    val nativeHeapBytes = Debug.getNativeHeapAllocatedSize()
    val memoryInfo = Debug.MemoryInfo()
    Debug.getMemoryInfo(memoryInfo)
    val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val manager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
      manager?.currentThermalStatus?.let(::thermalLabel) ?: "unavailable"
    } else {
      "unsupported"
    }
    return BenchTelemetrySnapshot(
      totalPssMb = memoryInfo.totalPss / 1024f,
      nativePssMb = memoryInfo.nativePss / 1024f,
      javaHeapMb = javaHeapBytes / (1024f * 1024f),
      nativeHeapMb = nativeHeapBytes / (1024f * 1024f),
      thermalStatus = thermal,
    )
  }

  private fun thermalLabel(status: Int): String = when (status) {
    PowerManager.THERMAL_STATUS_NONE -> "none"
    PowerManager.THERMAL_STATUS_LIGHT -> "light"
    PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
    PowerManager.THERMAL_STATUS_SEVERE -> "severe"
    PowerManager.THERMAL_STATUS_CRITICAL -> "critical"
    PowerManager.THERMAL_STATUS_EMERGENCY -> "emergency"
    PowerManager.THERMAL_STATUS_SHUTDOWN -> "shutdown"
    else -> "unknown($status)"
  }
}
