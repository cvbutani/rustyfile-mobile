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

    /**
     * Server that the cached listings, transfer queues and staged files belong to. Outlives an
     * expired session, so that data is never replayed against a different server.
     */
    var dataServerUrl: String?

    /**
     * [com.sonicstarsolutions.rustyfiles.shared.auth.Account.owner] of the user that data
     * belongs to, or `null` when the server does not say.
     */
    var dataOwner: String?

    /** Appearance override; defaults to [ThemeMode.SYSTEM]. */
    var themeMode: ThemeMode
}
