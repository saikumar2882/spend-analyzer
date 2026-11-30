package com.alpha.spendtracker

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import com.alpha.spendtracker.ui.components.highlightMatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** History/Dues mark the part of a row that made it match the search. */
class SearchHighlightTest {

    private val style = SpanStyle(color = Color.Red, fontWeight = FontWeight.SemiBold)

    /** The highlighted ranges, as the substrings they cover. */
    private fun marked(result: AnnotatedString): List<String> =
        result.spanStyles.sortedBy { it.start }.map { result.text.substring(it.start, it.end) }

    @Test
    fun blankQueryReturnsPlainText() {
        for (q in listOf("", "   ", "\t")) {
            val result = highlightMatches("Swiggy dinner", q, style)
            assertEquals("Swiggy dinner", result.text)
            assertTrue(result.spanStyles.isEmpty())
        }
    }

    @Test
    fun noMatchReturnsPlainText() {
        val result = highlightMatches("Swiggy dinner", "zepto", style)
        assertEquals("Swiggy dinner", result.text)
        assertTrue(result.spanStyles.isEmpty())
    }

    @Test
    fun matchIsCaseInsensitiveAndKeepsTheOriginalCase() {
        val result = highlightMatches("Google Pay", "gOOgle", style)
        assertEquals("Google Pay", result.text)
        assertEquals(listOf("Google"), marked(result))
        assertEquals(style, result.spanStyles.single().item)
    }

    @Test
    fun everyOccurrenceIsMarked() {
        val result = highlightMatches("Tea with tea leaves, TEA", "tea", style)
        assertEquals(listOf("Tea", "tea", "TEA"), marked(result))
        assertEquals(listOf(0, 9, 21), result.spanStyles.sortedBy { it.start }.map { it.start })
    }

    @Test
    fun occurrencesDoNotOverlap() {
        val result = highlightMatches("aaaa", "aa", style)
        assertEquals(listOf(0 to 2, 2 to 4), result.spanStyles.sortedBy { it.start }.map { it.start to it.end })
    }

    @Test
    fun queryIsTrimmedLikeTheFilter() {
        val result = highlightMatches("Lunch at office", "  lunch ", style)
        assertEquals(listOf("Lunch"), marked(result))
    }

    @Test
    fun regexSpecialCharactersMatchLiterally() {
        assertEquals(listOf("(cash)"), marked(highlightMatches("Rahul (cash)", "(cash)", style)))
        assertEquals(listOf("1.5"), marked(highlightMatches("1.5 kg, 105", "1.5", style)))
        // "." must not act as a wildcard.
        assertTrue(highlightMatches("abc", "a.c", style).spanStyles.isEmpty())
        assertEquals(listOf("a+b*"), marked(highlightMatches("x a+b* y", "a+b*", style)))
        assertEquals(listOf("[x]"), marked(highlightMatches("tag [x] \\d", "[x]", style)))
        assertEquals(listOf("\\d"), marked(highlightMatches("tag [x] \\d", "\\d", style)))
        assertEquals(listOf("₹500"), marked(highlightMatches("Paid ₹500 to Priya", "₹500", style)))
    }

    @Test
    fun indicScriptMatchesWholeQuery() {
        val result = highlightMatches("राहुल को दिया", "राहुल", style)
        assertEquals(listOf("राहुल"), marked(result))
    }

    @Test
    fun queryLongerThanTextMatchesNothing() {
        assertTrue(highlightMatches("Tea", "Tea and snacks", style).spanStyles.isEmpty())
        assertTrue(highlightMatches("", "tea", style).spanStyles.isEmpty())
    }
}
