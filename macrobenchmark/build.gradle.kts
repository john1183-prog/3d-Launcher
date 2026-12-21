plugins {
  alias(libs.plugins.android.test)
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
    }
  }
}

androidComponents {
  beforeVariants(selector().all()) {
    enabled = buildType == "benchmark"
  }
}

dependencies {
  androidTestImplementation(libs.androidx.benchmark.macro)
  androidTestImplementation(libs.androidx.junit)
}
