plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.example.atrium.bench"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.atrium.rendererbench"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "0.1"
  }

  flavorDimensions += "surface"
  productFlavors {
    create("surfaceview") {
      dimension = "surface"
      buildConfigField("String", "SURFACE", "\"surfaceview\"")
    }
    create("textureview") {
      dimension = "surface"
      buildConfigField("String", "SURFACE", "\"textureview\"")
    }
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.core.ktx)
}
