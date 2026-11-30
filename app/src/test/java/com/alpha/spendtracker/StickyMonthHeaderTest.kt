package com.alpha.spendtracker

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.screens.HistoryScreen
import com.alpha.spendtracker.ui.screens.LendBorrowScreen
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.alpha.spendtracker.util.formatMonth
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

/**
 * History and Dues: a month's header stays pinned while its logs scroll under it (and still opens
 * and closes the month), and an active search marks the matching text in each row.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class StickyMonthHeaderTest {

    @get:Rule val rule = createComposeRule()

    // Mid-month, so 40 logs a minute apart never straddle a month boundary.
    private val midThisMonth = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 15); set(Calendar.HOUR_OF_DAY, 12)
    }.timeInMillis
    private val threeMonthsAgo = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 15); add(Calendar.MONTH, -3)
    }.timeInMillis
    private val thisMonth = formatMonth(midThisMonth)

    private fun spend(uuid: String, purpose: String, notes: String, timestamp: Long) = Spend(
        uuid = uuid, userId = "u", appName = "Google Pay", amount = 100.0, purpose = purpose,
        timestamp = timestamp, notes = notes
    )

    private val historyLogs = (0 until 40).map {
        spend("h$it", "Food & Drinks", "Log $it", midThisMonth - it * 60_000L)
    } + spend("h-old", "Food & Drinks", "Old log", threeMonthsAgo)

    private val dues = (0 until 40).map {
        spend("d$it", "Lending", "Person $it - Trip", midThisMonth - it * 60_000L)
    } + spend("d-old", "Lending", "Old person - Trip", threeMonthsAgo)

    private fun showHistory(query: String = "") {
        rule.setContent {
            MyApplicationTheme {
                HistoryScreen(
                    allSpends = historyLogs,
                    initialSearchQuery = query,
                    onEditSpend = {},
                    onDeleteSpend = {}
                )
            }
        }
    }

    private fun showDues() {
        rule.setContent {
            MyApplicationTheme {
                LendBorrowScreen(
                    allSpends = dues,
                    deletedHistory = emptyList(),
                    updatedHistory = emptyList(),
                    onEditSpend = {},
                    onDeleteSpend = {},
                    onShowHistory = {}
                )
            }
        }
    }

    /** The month list: the screen's one vertically scrolling lazy list (the chips row is horizontal). */
    private fun list(): SemanticsNodeInteraction =
        rule.onNode(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

    private fun SemanticsNodeInteraction.highlightedRanges(): Int =
        fetchSemanticsNode().config[SemanticsProperties.Text].sumOf { it.spanStyles.size }

    @Test
    fun historyMonthHeaderStaysPinnedWhileItsLogsScroll() {
        showHistory()
        list().performScrollToNode(hasText("Log 25"))
        rule.waitForIdle()
        // The first rows (and, before sticky headers, the header item with them) have left the screen.
        rule.onNodeWithText("Log 0").assertDoesNotExist()
        rule.onNodeWithText(thisMonth).assertIsDisplayed()
    }

    @Test
    fun aPinnedHistoryHeaderStillClosesItsMonth() {
        showHistory()
        list().performScrollToNode(hasText("Log 25"))
        rule.waitForIdle()
        rule.onNodeWithText(thisMonth).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Log 25").assertDoesNotExist()
        rule.onNodeWithText(thisMonth).assertIsDisplayed()
    }

    @Test
    fun duesMonthHeaderStaysPinnedWhileItsLogsScroll() {
        showDues()
        list().performScrollToNode(hasText("Person 25"))
        rule.waitForIdle()
        rule.onNodeWithText("Person 0").assertDoesNotExist()
        rule.onNodeWithText(thisMonth).assertIsDisplayed()
    }

    @Test
    fun historyRowsAreNotMarkedWithoutASearch() {
        showHistory()
        assertEquals(0, rule.onNodeWithText("Log 7").highlightedRanges())
    }

    @Test
    fun historyRowsMarkTheSearchMatch() {
        // An initial query (e.g. tapping an app on the Dashboard) is applied on the first frame.
        showHistory(query = "log 7")
        rule.onNodeWithText("Log 1").assertDoesNotExist()
        assertTrue(rule.onNodeWithText("Log 7").highlightedRanges() > 0)
    }

    @Test
    fun duesRowsMarkTheSearchMatch() {
        showDues()
        assertEquals(0, rule.onNodeWithText("Person 3").highlightedRanges())
        rule.onNode(hasSetTextAction()).performTextInput("person 3")
        // Debounced and filtered off the main thread: wait for the list to narrow.
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodesWithText("Person 1").fetchSemanticsNodes().isEmpty()
        }
        assertTrue(rule.onNodeWithText("Person 3").highlightedRanges() > 0)
    }
}
