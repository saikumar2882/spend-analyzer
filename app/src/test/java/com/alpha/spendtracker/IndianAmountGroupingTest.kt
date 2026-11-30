package com.alpha.spendtracker

import androidx.compose.ui.text.AnnotatedString
import com.alpha.spendtracker.ui.components.IndianAmountGrouping
import org.junit.Assert.assertEquals
import org.junit.Test

class IndianAmountGroupingTest {

    private fun shown(raw: String) = IndianAmountGrouping.filter(AnnotatedString(raw)).text.text

    @Test
    fun groupsTheLastThreeDigitsThenPairs() {
        assertEquals("", shown(""))
        assertEquals("999", shown("999"))
        assertEquals("1,000", shown("1000"))
        assertEquals("15,000", shown("15000"))
        assertEquals("1,50,000", shown("150000"))
        assertEquals("12,34,56,789", shown("123456789"))
    }

    @Test
    fun leavesTheDecimalPartAlone() {
        assertEquals("1,50,000.50", shown("150000.50"))
        assertEquals("1,500.", shown("1500."))
        assertEquals(".5", shown(".5"))
        assertEquals("100.12345", shown("100.12345"))
    }

    @Test
    fun anythingButPlainDigitsIsShownUntouched() {
        assertEquals("1,500", shown("1,500"))
        assertEquals("12a456", shown("12a456"))
    }

    @Test
    fun cursorMapsAcrossTheCommas() {
        val mapping = IndianAmountGrouping.filter(AnnotatedString("150000.5")).offsetMapping
        // "150000.5" → "1,50,000.5"
        val expected = intArrayOf(0, 1, 3, 4, 6, 7, 8, 9, 10)
        expected.forEachIndexed { original, transformed ->
            assertEquals("original $original", transformed, mapping.originalToTransformed(original))
            assertEquals("round trip $original", original, mapping.transformedToOriginal(transformed))
        }
        // A cursor placed right after a comma sits before the next digit.
        assertEquals(1, mapping.transformedToOriginal(2))
        assertEquals(3, mapping.transformedToOriginal(5))
    }
}
