package com.alpha.spendtracker.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Shows a typed amount with Indian digit grouping (`150000.5` → `1,50,000.5`): the last three
 * whole-number digits, then pairs. Display only — the field's value stays the raw digits, so
 * parsing, saving and the input filter are unchanged. The cursor maps across the inserted commas
 * in both directions, so typing, deleting and tapping mid-number behave as they did before.
 *
 * Anything that isn't plain digits before the first `.` is shown untouched.
 */
object IndianAmountGrouping : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val intLen = raw.indexOf('.').let { if (it < 0) raw.length else it }
        if (intLen <= 3 || !raw.substring(0, intLen).all { it.isDigit() }) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val out = StringBuilder(raw.length + intLen / 2)
        val originalToTransformed = IntArray(raw.length + 1)
        val transformedToOriginal = ArrayList<Int>(raw.length + intLen / 2 + 1)
        for (i in raw.indices) {
            // A cursor between two digits sits right after the one typed, i.e. before any comma.
            originalToTransformed[i] = out.length
            if (i in 1 until intLen && commaBefore(i, intLen)) {
                out.append(',')
                transformedToOriginal.add(i)
            }
            transformedToOriginal.add(i)
            out.append(raw[i])
        }
        originalToTransformed[raw.length] = out.length
        transformedToOriginal.add(raw.length)

        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int =
                    originalToTransformed[offset.coerceIn(0, raw.length)]

                override fun transformedToOriginal(offset: Int): Int =
                    transformedToOriginal[offset.coerceIn(0, transformedToOriginal.lastIndex)]
            }
        )
    }

    /** True when a comma goes before whole-number digit [index] of [intLen] (3, then every 2). */
    private fun commaBefore(index: Int, intLen: Int): Boolean {
        val remaining = intLen - index
        return remaining == 3 || (remaining > 3 && (remaining - 3) % 2 == 0)
    }
}
