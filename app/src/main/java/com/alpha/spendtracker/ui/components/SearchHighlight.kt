package com.alpha.spendtracker.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/**
 * [text] with every case-insensitive occurrence of [query] marked with [style], so a search result
 * shows why it matched. The query is trimmed the same way the History/Dues filters trim it; a blank
 * query returns the text unstyled. Plain substring search, never a Regex built from user input, so
 * `.`, `(`, `+`, `₹` and friends match literally. Occurrences do not overlap ("aa" in "aaa" marks
 * the first two letters only).
 */
fun highlightMatches(text: String, query: String, style: SpanStyle): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty() || text.isEmpty()) return AnnotatedString(text)
    var start = text.indexOf(q, ignoreCase = true)
    if (start < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        while (start >= 0) {
            // indexOf(ignoreCase) compares char by char, so a match is always q.length long.
            addStyle(style, start, start + q.length)
            start = text.indexOf(q, start + q.length, ignoreCase = true)
        }
    }
}

/** The one search-match style for rows: the theme's primary colour, semi-bold. */
@Composable
fun searchHighlightStyle(): SpanStyle {
    val primary = MaterialTheme.colorScheme.primary
    return remember(primary) { SpanStyle(color = primary, fontWeight = FontWeight.SemiBold) }
}

/** [highlightMatches] with [searchHighlightStyle], remembered per text/query. */
@Composable
fun rememberSearchHighlight(text: String, query: String): AnnotatedString {
    val style = searchHighlightStyle()
    return remember(text, query, style) { highlightMatches(text, query, style) }
}
