package com.alpha.spendtracker

import com.alpha.spendtracker.util.greetingName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GreetingNameTest {

    @Test
    fun `display name wins and is trimmed`() {
        assertEquals("Sai Kumar", greetingName("  Sai Kumar ", "someone@example.com"))
    }

    @Test
    fun `email sign-up without a display name is greeted by its tidied handle`() {
        assertEquals("Ravi Kumar 92", greetingName(null, "ravi.kumar_92@example.com"))
        assertEquals("Priya", greetingName("   ", "priya@example.com"))
    }

    @Test
    fun `capitals already in the handle are kept`() {
        assertEquals("McDonald", greetingName(null, "McDonald@example.com"))
    }

    @Test
    fun `nothing usable gives null so the caller picks its own fallback`() {
        assertNull(greetingName(null, null))
        assertNull(greetingName("", ""))
        assertNull(greetingName(null, "._-@example.com"))
    }
}
