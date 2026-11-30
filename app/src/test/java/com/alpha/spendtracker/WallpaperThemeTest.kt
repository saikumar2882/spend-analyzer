package com.alpha.spendtracker

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import com.alpha.spendtracker.ui.theme.DarkPrimary
import com.alpha.spendtracker.ui.theme.LightPrimary
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Wallpaper theme follows the system dark setting and uses dynamic colour. The below-API-31
 * fallback is covered by [ThemePreferenceTest] (`effective`): mixing SDKs in one Robolectric JVM
 * trips its native-runtime loader here.
 */
@RunWith(RobolectricTestRunner::class)
class WallpaperThemeTest {

    @get:Rule val rule = createComposeRule()

    private data class Seen(val dark: Boolean, val primary: Color, val expectedDynamic: Color?)

    private fun render(pref: ThemePreference, dynamicAvailable: Boolean): Seen {
        var seen: Seen? = null
        rule.setContent {
            MyApplicationTheme(themePreference = pref) {
                val context = LocalContext.current
                val dark = isAppInDarkTheme
                val dynamic = if (dynamicAvailable) {
                    (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
                } else null
                seen = Seen(dark, MaterialTheme.colorScheme.primary, dynamic)
            }
        }
        rule.waitForIdle()
        return seen!!
    }

    @Test
    @Config(sdk = [36], qualifiers = "notnight")
    fun `light system uses the dynamic light scheme`() {
        val seen = render(ThemePreference.WALLPAPER, dynamicAvailable = true)
        assertEquals(false, seen.dark)
        assertEquals(seen.expectedDynamic, seen.primary)
        assertNotEquals(LightPrimary, seen.primary)
    }

    @Test
    @Config(sdk = [36], qualifiers = "night")
    fun `dark system uses the dynamic dark scheme and reports dark`() {
        val seen = render(ThemePreference.WALLPAPER, dynamicAvailable = true)
        assertEquals(true, seen.dark)
        assertEquals(seen.expectedDynamic, seen.primary)
        assertNotEquals(DarkPrimary, seen.primary)
    }

    @Test
    @Config(sdk = [36], qualifiers = "night")
    fun `System keeps the brand palette`() {
        val seen = render(ThemePreference.SYSTEM, dynamicAvailable = false)
        assertEquals(true, seen.dark)
        assertEquals(DarkPrimary, seen.primary)
    }
}
