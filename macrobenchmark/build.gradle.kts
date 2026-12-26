plugins {
  id("com.android.test")
}

android {
  namespace = "com.example.atrium.macrobenchmark"
  compileSdk = 36

  defaultConfig {
    minSdk = 28
    targetSdk = 36
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // QEMU is only a functional smoke-test environment. Its performance
    // measurements are not representative of physical Android hardware.
    testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
  }

  targetProjectPath = ":app"
  // Keep the benchmark instrumentation process separate from the app it measures.
  experimentalProperties["android.experimental.self-instrumenting"] = true

  signingConfigs {
    // The macrobenchmark APK must share the target app signature or Android
    // refuses to launch its instrumentation process against the app.
    create("debugConfig") {
      storeFile = rootProject.file("debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    create("benchmark") {
      isDebuggable = true
      signingConfig = signingConfigs.getByName("debugConfig")
      matchingFallbacks += listOf("release")
    }
  }
}

dependencies {
  implementation(libs.androidx.benchmark.macro)
  implementation(libs.androidx.junit)
  implementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
