package com.sonicstarsolutions.rustyfiles.shared.settings

import com.sonicstarsolutions.rustyfiles.shared.FakeSettingsStore
import kotlin.test.Test
import kotlin.test.assertEquals

class ThemeSettingsTest {
    @Test
    fun exposesStoredThemeAndPersistsChanges() {
        val store = FakeSettingsStore(themeMode = ThemeMode.DARK)
        val settings = ThemeSettings(store)

        assertEquals(ThemeMode.DARK, settings.themeMode.value)

        settings.setThemeMode(ThemeMode.LIGHT)

        assertEquals(ThemeMode.LIGHT, settings.themeMode.value)
        assertEquals(ThemeMode.LIGHT, store.themeMode)
    }

    @Test
    fun systemModeIsPersistedLikeOtherOverrides() {
        val store = FakeSettingsStore(themeMode = ThemeMode.DARK)
        val settings = ThemeSettings(store)

        settings.setThemeMode(ThemeMode.SYSTEM)

        assertEquals(ThemeMode.SYSTEM, settings.themeMode.value)
        assertEquals(ThemeMode.SYSTEM, store.themeMode)
    }
}
