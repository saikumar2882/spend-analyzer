package com.alpha.spendtracker.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold start with no AOT compilation vs with the Baseline Profile applied, to see what the profile
 * buys. Run with `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest`; results land in
 * `baselineprofile/build/outputs/connected_android_test_additional_output/`.
 *
 * `Require` fails the run if the installed app carries no profile, so generate one first.
 * Numbers from an emulator are only good for comparing the two modes, not as absolute times.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

  @get:Rule val rule = MacrobenchmarkRule()

  @Test fun startupCompilationNone() = startup(CompilationMode.None())

  @Test
  fun startupCompilationBaselineProfile() =
    startup(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require))

  private fun startup(compilationMode: CompilationMode) =
    rule.measureRepeated(
      packageName = TARGET_PACKAGE,
      metrics = listOf(StartupTimingMetric()),
      compilationMode = compilationMode,
      startupMode = StartupMode.COLD,
      iterations = 10,
      setupBlock = { pressHome() },
    ) {
      startActivityAndWait()
    }
}
