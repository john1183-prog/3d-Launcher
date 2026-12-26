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
  }

  targetProjectPath = ":app"

  buildTypes {
    create("benchmark") {
      isDebuggable = true
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
    }
  }
}

dependencies {
  implementation(libs.androidx.benchmark.macro)
  implementation(libs.androidx.junit)
  implementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
