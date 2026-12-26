package com.example.atrium.macrobenchmark

import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class AtriumStartupBenchmark {
  @get:Rule
  val benchmarkRule = MacrobenchmarkRule()

  @Test
  fun coldStartupToUsableHome() = benchmarkRule.measureRepeated(
    packageName = TARGET_PACKAGE,
    metrics = listOf(
      StartupTimingMetric(),
      TraceSectionMetric("Atrium#3dReady"),
      MemoryUsageMetric(MemoryUsageMetric.Mode.Max),
    ),
    iterations = 5,
    startupMode = StartupMode.COLD,
    setupBlock = { pressHome() },
  ) {
    startActivityAndWait()
    assertTrue(
      "3D scene must finish GPU upload within 60 seconds",
      device.wait(Until.hasObject(By.desc("3D environment ready")), 60_000),
    )
  }

  @Test
  fun warmStartupToUsableHome() = benchmarkRule.measureRepeated(
    packageName = TARGET_PACKAGE,
    metrics = listOf(StartupTimingMetric(), MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
    iterations = 5,
    startupMode = StartupMode.WARM,
    setupBlock = {
      pressHome()
      startActivityAndWait()
      pressHome()
    },
  ) {
    startActivityAndWait()
    assertTrue(
      "3D scene must remain accessible after warm resume",
      device.wait(Until.hasObject(By.desc("3D environment ready")), 60_000),
    )
  }

  private companion object {
    const val TARGET_PACKAGE = "com.aistudio.atrium.vkmqrx"
  }
}
