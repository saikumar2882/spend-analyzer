package com.alpha.spendtracker

import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.effective
import com.alpha.spendtracker.ui.theme.next
import com.alpha.spendtracker.ui.theme.parseThemePreference
import com.alpha.spendtracker.ui.theme.supportsWallpaperColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePreferenceTest {

    @Test
    fun `stored names written by earlier builds still load`() {
        assertEquals(ThemePreference.SYSTEM, parseThemePreference("SYSTEM"))
        assertEquals(ThemePreference.LIGHT, parseThemePreference("LIGHT"))
        assertEquals(ThemePreference.DARK, parseThemePreference("DARK"))
        assertEquals(ThemePreference.OLED, parseThemePreference("OLED"))
        assertEquals(ThemePreference.WALLPAPER, parseThemePreference("WALLPAPER"))
    }

    @Test
    fun `missing or unknown value falls back to system`() {
        assertEquals(ThemePreference.SYSTEM, parseThemePreference(null))
        assertEquals(ThemePreference.SYSTEM, parseThemePreference(""))
        assertEquals(ThemePreference.SYSTEM, parseThemePreference("light"))
        assertEquals(ThemePreference.SYSTEM, parseThemePreference("SEPIA"))
        assertEquals(ThemePreference.SYSTEM, parseThemePreference("1"))
    }

    @Test
    fun `existing values keep their names`() {
        // Persisted by name: renaming one would reset every user who picked it.
        assertEquals(
            listOf("SYSTEM", "LIGHT", "DARK", "OLED", "WALLPAPER"),
            ThemePreference.entries.map { it.name }
        )
    }

    @Test
    fun `wallpaper needs Android 12`() {
        assertFalse(supportsWallpaperColors(30))
        assertTrue(supportsWallpaperColors(31))
        assertTrue(supportsWallpaperColors(36))
    }

    @Test
    fun `wallpaper behaves like system below Android 12`() {
        assertEquals(ThemePreference.SYSTEM, ThemePreference.WALLPAPER.effective(30))
        assertEquals(ThemePreference.WALLPAPER, ThemePreference.WALLPAPER.effective(31))
        ThemePreference.entries.filter { it != ThemePreference.WALLPAPER }.forEach {
            assertEquals(it, it.effective(24))
            assertEquals(it, it.effective(36))
        }
    }

    @Test
    fun `cycle includes wallpaper on Android 12 and later`() {
        assertEquals(
            listOf(
                ThemePreference.LIGHT, ThemePreference.DARK, ThemePreference.OLED,
                ThemePreference.WALLPAPER, ThemePreference.SYSTEM
            ),
            cycleFrom(ThemePreference.SYSTEM, sdk = 31)
        )
    }

    @Test
    fun `cycle skips wallpaper below Android 12`() {
        assertEquals(
            listOf(ThemePreference.LIGHT, ThemePreference.DARK, ThemePreference.OLED, ThemePreference.SYSTEM),
            cycleFrom(ThemePreference.SYSTEM, sdk = 30)
        )
        // A restored WALLPAPER value acts as SYSTEM, so the next tap goes to Light.
        assertEquals(ThemePreference.LIGHT, ThemePreference.WALLPAPER.next(30))
    }

    private fun cycleFrom(start: ThemePreference, sdk: Int): List<ThemePreference> {
        val seen = mutableListOf<ThemePreference>()
        var current = start
        do {
            current = current.next(sdk)
            seen += current
        } while (current != start && seen.size < 10)
        return seen
    }
}
