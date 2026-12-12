package com.alpha.spendtracker.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code paths of a cold start plus the first scrolls of the main screen, which become the
 * app's Baseline Profile (`app/src/release/generated/baselineProfiles/`).
 *
 * Run with `./gradlew :app:generateBaselineProfile` on a connected device or emulator.
 *
 * Signed in, the app opens on the Dashboard and the scroll covers it. Signed out it stays on the
 * login screen, and with the app lock on it shows the biometric prompt: then there is nothing to
 * scroll and only startup is recorded. For a richer profile, sign in on the device first.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

  @get:Rule val rule = BaselineProfileRule()

  @Test
  fun generate() =
    rule.collect(packageName = TARGET_PACKAGE, includeInStartupProfile = true) {
      pressHome()
      startActivityAndWait()
      scrollMainContentIfPresent()
      navigateAndProfileSubScreens()
    }
}

/**
 * Best effort: flings the tallest scrollable on screen down and back up. Does nothing when there is
 * none (login screen, biometric prompt), and never fails the run because the UI moved underneath.
 */
internal fun MacrobenchmarkScope.scrollMainContentIfPresent() {
  // Compose lays the first frame out after startActivityAndWait returns, so give it a moment.
  device.wait(Until.hasObject(By.scrollable(true)), SCROLLABLE_WAIT_MS)
  val list = tallestScrollable() ?: return
  try {
    // Keep the gesture away from the edges, where it would trigger system back / the shade.
    list.setGestureMargin(device.displayWidth / 5)
    repeat(2) {
      list.fling(Direction.DOWN)
      device.waitForIdle()
    }
    list.fling(Direction.UP)
    device.waitForIdle()
  } catch (ignored: StaleObjectException) {
    // The screen recomposed (a sync landed, a dialog opened). What ran so far is still recorded.
  }
}

internal fun MacrobenchmarkScope.navigateAndProfileSubScreens() {
  try {
    // Try tapping History / Navigation icons if visible to warm up history screen compilation
    val historyTab = device.findObject(By.descContains("History")) ?: device.findObject(By.textContains("History"))
    historyTab?.click()
    device.waitForIdle()
    scrollMainContentIfPresent()

    // Try tapping Add Spend floating action button or action item
    val addTab = device.findObject(By.descContains("Add")) ?: device.findObject(By.textContains("Add"))
    addTab?.click()
    device.waitForIdle()
  } catch (ignored: Exception) {
    // Best-effort navigation profiling
  }
}

private fun MacrobenchmarkScope.tallestScrollable(): UiObject2? =
  try {
    device.findObjects(By.scrollable(true)).maxByOrNull { it.visibleBounds.height() }
  } catch (ignored: StaleObjectException) {
    null
  }

internal const val TARGET_PACKAGE = "com.alpha.spendtracker"
private const val SCROLLABLE_WAIT_MS = 5_000L
