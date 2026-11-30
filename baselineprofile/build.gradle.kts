// Generates the app's Baseline Profile and benchmarks cold start against :app.
//
//   ./gradlew :app:generateBaselineProfile                            -> writes the profile into :app
//   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest   -> StartupBenchmark numbers
//
// Both need one connected device or emulator (API 28+, or a rooted device below that).
// Deliberately no google-services / crashlytics / hilt here: this module only drives the app over
// instrumentation and has no Firebase code of its own. Kotlin is compiled by AGP 9's built-in
// Kotlin support, like :app, so no kotlin-android plugin.
plugins {
  alias(libs.plugins.android.test)
  alias(libs.plugins.baselineprofile)
}

android {
  namespace = "com.alpha.spendtracker.baselineprofile"
  compileSdk = 37

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  defaultConfig {
    // Macrobenchmark / BaselineProfileRule need API 28+ on a non-rooted device.
    minSdk = 28
    targetSdk = 37
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  targetProjectPath = ":app"
}

baselineProfile {
  // Run on whatever device `adb devices` shows rather than a Gradle-managed emulator.
  useConnectedDevices = true
}

dependencies {
  implementation(libs.androidx.junit)
  implementation(libs.androidx.uiautomator)
  implementation(libs.androidx.benchmark.macro.junit4)
}
