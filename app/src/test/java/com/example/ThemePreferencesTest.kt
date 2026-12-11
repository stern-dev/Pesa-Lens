package com.example

import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemePreferenceResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePreferencesTest {

    @Test
    fun appThemeMode_fromStored_defaultsToSystemOnNullOrUnknown() {
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStored(null))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStored(""))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStored("unknown_mode"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStored("system"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStored("LIGHT"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStored(" dark "))
    }

    @Test
    fun resolveIsDarkTheme_followsSystemOrExplicitOverride() {
        assertTrue(ThemePreferenceResolver.resolveIsDarkTheme(AppThemeMode.SYSTEM, isSystemDark = true))
        assertFalse(ThemePreferenceResolver.resolveIsDarkTheme(AppThemeMode.SYSTEM, isSystemDark = false))

        assertFalse(ThemePreferenceResolver.resolveIsDarkTheme(AppThemeMode.LIGHT, isSystemDark = true))
        assertFalse(ThemePreferenceResolver.resolveIsDarkTheme(AppThemeMode.LIGHT, isSystemDark = false))

        assertTrue(ThemePreferenceResolver.resolveIsDarkTheme(AppThemeMode.DARK, isSystemDark = false))
        assertTrue(ThemePreferenceResolver.resolveIsDarkTheme(AppThemeMode.DARK, isSystemDark = true))
    }
}
