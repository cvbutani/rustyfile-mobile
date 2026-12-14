package app.rustyfile.shared.settings

/**
 * Persisted, non-secret app settings.
 *
 * Implementations: `SharedPreferencesSettingsStore` (Android) and
 * `UserDefaultsSettingsStore` (iOS).
 */
interface SettingsStore {
    /** Base URL of the connected RustyFile server, or `null` when signed out. */
    var serverUrl: String?
}
