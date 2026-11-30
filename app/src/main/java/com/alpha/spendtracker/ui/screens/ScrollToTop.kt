package com.alpha.spendtracker.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

// Animating across hundreds of rows is slow, so a list this far down jumps most of the way first.
private const val JUMP_BEFORE_ANIMATING = 12

/**
 * Scrolls [state] back to the first item each time [signal] changes — the caller bumps it when the
 * user taps the bottom-bar tab of the screen they are already on.
 *
 * The value the screen is composed with is ignored, so returning to the screen does not scroll it.
 * A list that is not on screen (History's calendar view, an empty list) is left alone.
 */
@Composable
fun ScrollToTopOnSignal(state: LazyListState, signal: Int) {
    val initial = remember { signal }
    LaunchedEffect(signal) {
        if (signal == initial || state.layoutInfo.totalItemsCount == 0) return@LaunchedEffect
        if (state.firstVisibleItemIndex > JUMP_BEFORE_ANIMATING) state.scrollToItem(JUMP_BEFORE_ANIMATING)
        state.animateScrollToItem(0)
    }
}
