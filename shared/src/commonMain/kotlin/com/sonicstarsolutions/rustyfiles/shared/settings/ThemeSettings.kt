package com.sonicstarsolutions.rustyfiles.shared.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive appearance preference shared by both UIs. Persists through [SettingsStore] and
 * survives explicit disconnect because it is a device preference, not server-derived data.
 */
class ThemeSettings(
    private val settingsStore: SettingsStore,
) {
    private val _themeMode = MutableStateFlow(settingsStore.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        if (_themeMode.value == mode && settingsStore.themeMode == mode) return
        settingsStore.themeMode = mode
        _themeMode.value = mode
    }
}
