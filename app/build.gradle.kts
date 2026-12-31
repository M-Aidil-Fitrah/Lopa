plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.androidx.room)
}

android {
  namespace = "com.lopa.app"
  compileSdk = 37
  defaultConfig {
    applicationId = "com.lopa.app"
    minSdk = 29
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"
    // Instagram only takes a story from an app that Facebook knows.
    resValue(
      "string",
      "facebook_app_id",
      providers.gradleProperty("lopa.facebookAppId").getOrElse(""),
    )
    // The map has native code. Every phone that runs Android 10 or later well is 64-bit ARM.
    ndk { abiFilters += "arm64-v8a" }
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".dev"
    }
    release {
      signingConfig = signingConfigs.getByName("debug")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  testOptions {
    unitTests.isReturnDefaultValues = true
  }
  lint {
    checkReleaseBuilds = false
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    resValues = true
    shaders = false
  }

  // The texts are Indonesian. English is for what the libraries say.
  androidResources { localeFilters += listOf("in", "en") }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(21)
}

// Only of use when names are shortened, and they are not.
composeCompiler { includeComposeMappingFile = false }

// What the phone and the server say to each other, compiled into both.
android.sourceSets["main"].kotlin.directories += "$rootDir/server/wire"

room {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Map
  implementation(libs.maplibre)

  // Database
  implementation(libs.androidx.room.runtime)
  ksp(libs.androidx.room.compiler)

  // Sync
  implementation(libs.androidx.work.runtime)
  implementation(libs.kotlinx.serialization.json)

  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.okhttp.mockwebserver)
  testImplementation(libs.androidx.sqlite.bundled.jvm) { isTransitive = false }

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
