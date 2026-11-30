package com.alpha.spendtracker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.components.SpendEditMorphProvider
import com.alpha.spendtracker.ui.components.SpendEditMorphState
import com.alpha.spendtracker.ui.components.SpendMorphKey
import com.alpha.spendtracker.ui.components.morphingEdit
import com.alpha.spendtracker.ui.components.rememberSpendEditMorphState
import com.alpha.spendtracker.ui.components.spendEditorMorph
import com.alpha.spendtracker.ui.components.spendMorphContentTransform
import com.alpha.spendtracker.ui.components.spendRowMorph
import com.alpha.spendtracker.ui.screens.LendBorrowScreen
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The row-to-editor morph (SharedSpendTransition.kt). The animation itself can't be asserted here; what is
 * checked is the wiring: which edits morph, that a real shared-bounds match happens while switching (both
 * ways), that a row which is gone by the time the editor closes just falls back, and that the helpers do
 * nothing outside the shared transition.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class SpendEditMorphTest {

    @get:Rule val rule = createComposeRule()

    private val now = System.currentTimeMillis()
    private val rahul = Spend(
        uuid = "rahul", userId = "u", appName = "Google Pay", amount = 1000.0, purpose = "Lending",
        timestamp = now, notes = "Rahul - Lunch"
    )
    private val log = Spend(uuid = "x", userId = "u", appName = "Google Pay", amount = 10.0, purpose = "Food", timestamp = now)

    // --- State rules (no UI) ---

    @Test
    fun onlyAnEditArmedByItsOwnRowMorphs() {
        val state = newState()
        // Calendar sheet / detail pane / anything that did not arm: ordinary slide.
        state.onEditorOpened(log, "HISTORY")
        assertNull(state.active)
        assertFalse(state.morphsBetween("HISTORY", "EDIT", "EDIT"))

        armViaRow(state, "x")
        state.onEditorOpened(log, "HISTORY")
        assertEquals(SpendMorphKey("x", "HISTORY"), state.active)
        assertTrue(state.morphsBetween("HISTORY", "EDIT", "EDIT"))
        assertTrue(state.morphsBetween("EDIT", "HISTORY", "EDIT"))
        // Other switches keep their slide, even with a morph remembered.
        assertFalse(state.morphsBetween("HISTORY", "DASHBOARD", "EDIT"))
        assertFalse(state.morphsBetween("DASHBOARD", "EDIT", "EDIT"))

        // A new log (FAB / shortcut) clears it, so its close can't shrink into an old row.
        state.onEditorOpened(null, "HISTORY")
        assertNull(state.active)
    }

    @Test
    fun armingADifferentRowThanTheOneEditedDoesNotMorph() {
        val state = newState()
        armViaRow(state, "other")
        state.onEditorOpened(log, "HISTORY")
        assertNull(state.active)
    }

    // --- Compose ---

    @Test
    fun tappingADuesRowMorphsIntoTheEditorAndBack() {
        val harness = Harness(listOf(rahul))
        harness.show()
        rule.onNodeWithText("Rahul").assertExists()

        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Rahul").performClick()
        val pairedOpening = sawSharedTransition(harness)
        assertEquals(SpendMorphKey("rahul", LIST), harness.morph.active)
        assertTrue("row and editor should pair up while opening", pairedOpening)

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Editing rahul").assertExists()
        assertFalse(harness.shared.isTransitionActive)

        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Close").performClick()
        assertTrue("editor should shrink back into the row", sawSharedTransition(harness))

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Rahul").assertExists()
        rule.onNodeWithText("Editing rahul").assertDoesNotExist()
    }

    @Test
    fun closingAfterTheRowIsGoneFallsBackWithoutAMatch() {
        val harness = Harness(listOf(rahul))
        harness.show()
        rule.onNodeWithText("Rahul").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Editing rahul").assertExists()

        // Deleted (or synced away) while the editor was open.
        harness.spends = emptyList()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Close").performClick()
        assertFalse(sawSharedTransition(harness))

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Rahul").assertDoesNotExist()
        rule.onNodeWithText("Editing rahul").assertDoesNotExist()
    }

    @Test
    fun helpersAreNoOpsOutsideTheSharedTransition() {
        val onEdit: () -> Unit = {}
        var returned: (() -> Unit)? = null
        rule.setContent {
            MyApplicationTheme {
                returned = morphingEdit("x", onEdit)
                Box(Modifier.spendEditorMorph().spendRowMorph("x")) { Text("plain") }
            }
        }
        rule.onNodeWithText("plain").assertExists()
        assertSame(onEdit, returned)
    }

    // --- helpers ---

    // Internal members are visible to this module's tests; reduce-motion defaults to off.
    private fun newState() = SpendEditMorphState()

    /** What a row's [morphingEdit] lambda does before it opens the editor. */
    private fun armViaRow(state: SpendEditMorphState, uuid: String) = state.arm(uuid, null)

    /**
     * Steps the paused clock through the switch and reports whether a shared-bounds pair was animating at any
     * point. waitForIdle after each step lets the shared transition's read observers run.
     */
    private fun sawSharedTransition(harness: Harness): Boolean {
        var seen = false
        repeat(30) {
            rule.mainClock.advanceTimeBy(16)
            rule.waitForIdle()
            seen = seen || harness.shared.isTransitionActive
        }
        return seen
    }

    private inner class Harness(initial: List<Spend>) {
        var spends by mutableStateOf(initial)
        var view by mutableStateOf(LIST)
        var editing by mutableStateOf<Spend?>(null)
        lateinit var morph: SpendEditMorphState
        lateinit var shared: SharedTransitionScope

        fun show() {
            rule.setContent {
                MyApplicationTheme {
                    morph = rememberSpendEditMorphState()
                    SharedTransitionLayout {
                        shared = this
                        AnimatedContent(
                            targetState = view,
                            transitionSpec = {
                                if (morph.morphsBetween(initialState, targetState, EDITOR)) spendMorphContentTransform()
                                else fadeIn(tween(250)) togetherWith fadeOut(tween(250))
                            },
                            label = "test-screen-switch",
                        ) { screen ->
                            SpendEditMorphProvider(morph, shared, this, screen) {
                                if (screen == LIST) {
                                    LendBorrowScreen(
                                        allSpends = spends,
                                        deletedHistory = emptyList(),
                                        updatedHistory = emptyList(),
                                        onEditSpend = { spend ->
                                            // Mirrors MainContainer's onEditSpend.
                                            editing = spend
                                            morph.onEditorOpened(spend, view)
                                            view = EDITOR
                                        },
                                        onDeleteSpend = {},
                                        onShowHistory = {},
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize().spendEditorMorph()) {
                                        Column {
                                            Text("Editing ${editing?.uuid}")
                                            TextButton(onClick = { editing = null; view = LIST }) { Text("Close") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val LIST = "LEND_BORROW"
        const val EDITOR = "ADD_SPEND"
    }
}
