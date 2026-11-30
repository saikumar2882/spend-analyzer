package com.alpha.spendtracker.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.withContext

/** How long typing has to pause before a search query is applied to a list. */
internal const val SEARCH_DEBOUNCE_MS = 150L

/**
 * A computed result together with the inputs it was computed from. Read [query] (not the text
 * field's live value) for anything that must agree with [result], such as "searching" flags:
 * while a keystroke is still debounced the two differ.
 */
internal class Filtered<P, R>(val query: String, val params: P, val result: R)

/**
 * Runs [compute] off the main thread whenever its inputs change, so a search field stays instant
 * however long the list is.
 *
 * - Only [query] is debounced ([debounceMillis]); a change to [params] (filters, chips, the data
 *   itself) is applied straight away, with the last applied query.
 * - A blank query (the clear button, closing search) is applied immediately, not after the delay.
 * - The first value is computed synchronously during the first composition, so the first frame,
 *   including the one after navigating back to a screen, shows the right result, never an empty
 *   placeholder. Until a newer result is ready the previous one stays on screen.
 * - [compute] runs on [Dispatchers.Default] and must be pure: it gets only its arguments.
 *   [params] should have value equality (a data class) so an unchanged input is not recomputed.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Composable
internal fun <P, R> rememberDebouncedFilter(
    query: String,
    params: P,
    debounceMillis: Long = SEARCH_DEBOUNCE_MS,
    compute: (query: String, params: P) -> R,
): Filtered<P, R> {
    val latestQuery = rememberUpdatedState(query)
    val latestParams = rememberUpdatedState(params)
    val latestCompute = rememberUpdatedState(compute)
    val applied = remember { mutableStateOf(Filtered(query, params, compute(query, params))) }

    LaunchedEffect(Unit) {
        val queries = snapshotFlow { latestQuery.value }
            .withIndex()
            // The value already showing when collection starts goes through at once; a blank
            // query means "show everything" and should never wait.
            .debounce { (index, q) -> if (index == 0 || q.isBlank()) 0L else debounceMillis }
            .map { it.value }

        // What was last *requested* (not last applied): if inputs go A -> B -> A while B is
        // still computing, the second A must still be sent so mapLatest cancels B.
        val seed = applied.value
        var lastRequested: Pair<String, P> = seed.query to seed.params

        combine(queries, snapshotFlow { latestParams.value }) { q, p -> q to p }
            .filter { it != lastRequested }
            .onEach { lastRequested = it }
            .mapLatest { (q, p) ->
                val result = withContext(Dispatchers.Default) { latestCompute.value(q, p) }
                Filtered(q, p, result)
            }
            .collect { applied.value = it }
    }

    return applied.value
}
