package com.alpha.spendtracker

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.ui.components.SwipeableLogCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The swipe labels follow the app language, and passing the action point ticks once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "hi")
class SwipeableLogCardTest {

    @get:Rule val rule = createComposeRule()

    private val ticks = mutableListOf<HapticFeedbackType>()
    private val recordingHaptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            ticks += hapticFeedbackType
        }
    }

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recordingHaptics) {
                SwipeableLogCard(
                    onEdit = {},
                    onDelete = {},
                    modifier = Modifier.fillMaxWidth().height(72.dp).testTag("card")
                ) { Text("Lunch") }
            }
        }
    }

    @Test
    fun swipingRightShowsTheTranslatedEditLabelAndTicksOncePastTheThreshold() {
        show()
        rule.onNodeWithTag("card").performTouchInput {
            down(centerLeft + Offset(10f, 0f))
            moveBy(Offset(width * 0.1f, 0f))
        }
        rule.waitForIdle()
        assertEquals(emptyList<HapticFeedbackType>(), ticks)

        rule.onNodeWithTag("card").performTouchInput {
            repeat(6) { moveBy(Offset(width * 0.1f, 0f)) }
        }
        rule.waitForIdle()
        rule.onNodeWithText("बदलें").assertIsDisplayed()
        assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate), ticks)
    }

    @Test
    fun swipingLeftShowsTheTranslatedDeleteLabel() {
        show()
        rule.onNodeWithTag("card").performTouchInput {
            down(centerRight - Offset(10f, 0f))
            repeat(7) { moveBy(Offset(-width * 0.1f, 0f)) }
        }
        rule.waitForIdle()
        rule.onNodeWithText("हटाएं").assertIsDisplayed()
        assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate), ticks)
    }
}
