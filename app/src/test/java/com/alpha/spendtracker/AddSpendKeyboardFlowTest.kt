package com.alpha.spendtracker

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.components.APP_PRESETS
import com.alpha.spendtracker.ui.screens.AddSpendScreen
import com.alpha.spendtracker.ui.screens.NewSpend
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Add expense keyboard flow: the IME key on each text field moves to the next visible text field
 * (scrolling it in when the LazyColumn has not composed it yet), and Done on Notes saves through the
 * same path as the Save button, validation included.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class AddSpendKeyboardFlowTest {

    @get:Rule val rule = createComposeRule()

    private val saved = mutableListOf<NewSpend>()

    private fun show(editingSpend: Spend? = null, prefilledSpend: NewSpend? = null) {
        rule.setContent {
            MyApplicationTheme {
                AddSpendScreen(
                    editingSpend = editingSpend,
                    prefilledSpend = prefilledSpend,
                    onDismiss = {},
                    onShowNotification = { _, _ -> },
                    onSave = { saved += it }
                )
            }
        }
    }

    private fun amountField() = rule.onAllNodes(hasSetTextAction()).onFirst()

    private fun focusedField(): SemanticsNodeInteraction {
        rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes().size == 1 }
        return rule.onNode(hasSetTextAction() and isFocused())
    }

    @Test
    fun amountNextGoesToNotes_andDoneSaves() {
        show()

        amountField().performTextInput("250")
        amountField().performImeAction()

        // Notes sits below the category grid, off-screen: Next must scroll it in and focus it.
        val notes = focusedField()
        notes.performTextInput("chai")
        notes.performImeAction()
        rule.waitForIdle()

        assertEquals(1, saved.size)
        assertEquals(250.0, saved.single().amount, 0.0)
        assertEquals("chai", saved.single().notes)
    }

    @Test
    fun lendingChain_amountToPersonToNotes() {
        show(
            editingSpend = Spend(
                uuid = "s1", userId = "u", appName = "Google Pay", amount = 500.0,
                purpose = "Lending", timestamp = System.currentTimeMillis(), notes = "Rahul - Lunch"
            )
        )

        amountField().performImeAction()
        val person = focusedField()
        person.assertTextContains("Rahul")

        person.performImeAction()
        val notes = focusedField()
        notes.assertTextContains("Lunch")

        notes.performImeAction()
        rule.waitForIdle()
        assertEquals("Rahul - Lunch", saved.single().notes)
        assertEquals("Lending", saved.single().purpose)
    }

    @Test
    fun otherApp_amountNextGoesToAppName() {
        val other = APP_PRESETS.first { it.id == "other" }
        show(
            prefilledSpend = NewSpend(
                preset = other, amount = 0.0, purpose = "Shopping", notes = "",
                customAppName = "Cred", timestamp = System.currentTimeMillis()
            )
        )

        amountField().performImeAction()
        focusedField().assertTextContains("Cred")
    }

    @Test
    fun doneWithoutAmount_showsTheSaveValidation_andDoesNotSave() {
        show()

        amountField().performImeAction()
        focusedField().performImeAction()
        rule.waitForIdle()

        assertTrue(saved.isEmpty())
        // Inline under the amount and in the snackbar, exactly as the Save button reports it.
        assertTrue(rule.onAllNodesWithText("Enter an amount to continue", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
