package com.example.atrium.macrobenchmark

import androidx.benchmark.macro.MacrobenchmarkRule
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
class AtriumStartupBenchmark {
  @get:Rule
  val benchmarkRule = MacrobenchmarkRule()

  @Test
  fun coldStartupToUsableHome() = benchmarkRule.measureRepeated(
    packageName = TARGET_PACKAGE,
    metrics = listOf(StartupTimingMetric(), MemoryUsageMetric()),
    iterations = 5,
    startupMode = StartupMode.COLD,
    setupBlock = { pressHome() },
  ) {
    startActivityAndWait()
  }

  @Test
  fun warmStartupToUsableHome() = benchmarkRule.measureRepeated(
    packageName = TARGET_PACKAGE,
    metrics = listOf(StartupTimingMetric(), MemoryUsageMetric()),
    iterations = 5,
    startupMode = StartupMode.WARM,
    setupBlock = {
      pressHome()
      startActivityAndWait()
      pressHome()
    },
  ) {
    startActivityAndWait()
  }

  private companion object {
    const val TARGET_PACKAGE = "com.aistudio.atrium.vkmqrx"
  }
}
