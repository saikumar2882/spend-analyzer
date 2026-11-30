package com.alpha.spendtracker

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.alpha.spendtracker.ui.screens.ScrollToTopOnSignal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Re-tapping the History/Dues tab scrolls that list back to the top, and only then. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScrollToTopTest {

    @get:Rule val rule = createComposeRule()

    private var signal by mutableIntStateOf(0)
    private var visible by mutableStateOf(true)
    private lateinit var state: LazyListState

    private fun show() {
        rule.setContent {
            if (visible) {
                state = rememberLazyListState()
                ScrollToTopOnSignal(state, signal)
                LazyColumn(state = state) {
                    items(200) { Text("Row $it") }
                }
            }
        }
    }

    private fun scrollTo(index: Int) {
        rule.runOnIdle { runBlocking { state.scrollToItem(index) } }
        rule.waitForIdle()
    }

    @Test
    fun bumpingTheSignalScrollsBackToTheTop() {
        show()
        scrollTo(150)
        signal++
        rule.waitForIdle()
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(0, state.firstVisibleItemScrollOffset)
    }

    @Test
    fun aScreenComposedWithAnEarlierSignalDoesNotScroll() {
        signal = 3
        show()
        scrollTo(50)
        rule.waitForIdle()
        assertTrue(state.firstVisibleItemIndex >= 50)
    }

    @Test
    fun returningToTheScreenDoesNotReplayAnOldSignal() {
        show()
        signal++
        rule.waitForIdle()
        visible = false
        rule.waitForIdle()
        visible = true
        rule.waitForIdle()
        scrollTo(80)
        assertEquals(80, state.firstVisibleItemIndex)
    }
}
