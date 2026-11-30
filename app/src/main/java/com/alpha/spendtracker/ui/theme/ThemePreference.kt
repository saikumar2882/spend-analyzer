/**
 * Utilities for managing and persisting the user's theme preference (System, Light, Dark, OLED,
 * Wallpaper).
 */
package com.alpha.spendtracker.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.alpha.spendtracker.R

/**
 * Persisted by [name] (SharedPreferences `theme_preference`), never by ordinal — so new values are
 * appended and no existing name may be renamed. [WALLPAPER] is Material You dynamic colour
 * (API 31+); light vs dark follows the system setting, like [SYSTEM].
 */
enum class ThemePreference { SYSTEM, LIGHT, DARK, OLED, WALLPAPER }

/** Material You dynamic colour (`dynamicLight/DarkColorScheme`) exists from Android 12. */
const val WALLPAPER_COLORS_MIN_SDK = Build.VERSION_CODES.S

fun supportsWallpaperColors(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    sdkInt >= WALLPAPER_COLORS_MIN_SDK

/** A stored name back to a preference; missing, blank or unknown (e.g. from a newer build) is [ThemePreference.SYSTEM]. */
fun parseThemePreference(stored: String?): ThemePreference =
    ThemePreference.entries.firstOrNull { it.name == stored } ?: ThemePreference.SYSTEM

/**
 * What the preference means on this device: [ThemePreference.WALLPAPER] below API 31 (say, restored
 * from a backup onto an older phone) behaves like [ThemePreference.SYSTEM].
 */
fun ThemePreference.effective(sdkInt: Int = Build.VERSION.SDK_INT): ThemePreference =
    if (this == ThemePreference.WALLPAPER && !supportsWallpaperColors(sdkInt)) ThemePreference.SYSTEM else this

private const val PREFS_NAME = "spend_tracker_settings"
private const val KEY_THEME = "theme_preference"

@Composable
fun rememberThemePreference(): MutableState<ThemePreference> {
    val context = LocalContext.current
    val prefs = remember {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    val state = remember {
        mutableStateOf(parseThemePreference(prefs.getString(KEY_THEME, null)).effective())
    }
    LaunchedEffect(state.value) {
        prefs.edit().putString(KEY_THEME, state.value.name).apply()
    }
    return state
}

@Composable
fun ThemePreference.isDark(): Boolean = when (effective()) {
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
    ThemePreference.OLED -> true
    ThemePreference.WALLPAPER -> isSystemInDarkTheme()
}

/**
 * The theme toggle's cycle: System → Light → Dark → OLED → (Wallpaper, API 31+ only) → System.
 * Shared by the Dashboard toolbar button and the Settings theme row.
 */
fun ThemePreference.next(sdkInt: Int = Build.VERSION.SDK_INT): ThemePreference = when (effective(sdkInt)) {
    ThemePreference.SYSTEM -> ThemePreference.LIGHT
    ThemePreference.LIGHT -> ThemePreference.DARK
    ThemePreference.DARK -> ThemePreference.OLED
    ThemePreference.OLED ->
        if (supportsWallpaperColors(sdkInt)) ThemePreference.WALLPAPER else ThemePreference.SYSTEM
    ThemePreference.WALLPAPER -> ThemePreference.SYSTEM
}

/** Localized display name, used by the Settings row and the toolbar button's description. */
@Composable
fun ThemePreference.label(): String = stringResource(
    when (effective()) {
        ThemePreference.SYSTEM -> R.string.theme_system
        ThemePreference.LIGHT -> R.string.theme_light
        ThemePreference.DARK -> R.string.theme_dark
        ThemePreference.OLED -> R.string.theme_oled
        ThemePreference.WALLPAPER -> R.string.theme_wallpaper
    }
)
