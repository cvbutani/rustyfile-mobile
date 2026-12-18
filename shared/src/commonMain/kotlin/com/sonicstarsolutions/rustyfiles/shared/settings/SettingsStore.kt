package com.sonicstarsolutions.rustyfiles.shared.settings

/** Appearance override chosen in Settings; [SYSTEM] follows the device setting. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * Persisted, non-secret app settings.
 *
 * Implementations: `SharedPreferencesSettingsStore` (Android) and
 * `UserDefaultsSettingsStore` (iOS).
 */
interface SettingsStore {
    /** Base URL of the connected RustyFile server, or `null` when signed out. */
    var serverUrl: String?

    /** Appearance override; defaults to [ThemeMode.SYSTEM]. */
    var themeMode: ThemeMode
}
