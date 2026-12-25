package com.sonicstarsolutions.rustyfiles.shared.settings

import platform.Foundation.NSUserDefaults

/** [SettingsStore] backed by NSUserDefaults. Holds no secrets (the token lives in the Keychain). */
class UserDefaultsSettingsStore(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : SettingsStore {
    override var serverUrl: String?
        get() = defaults.stringForKey(KEY_SERVER_URL)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(KEY_SERVER_URL)
            } else {
                defaults.setObject(value, forKey = KEY_SERVER_URL)
            }
        }

    override var dataServerUrl: String?
        get() = defaults.stringForKey(KEY_DATA_SERVER_URL)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(KEY_DATA_SERVER_URL)
            } else {
                defaults.setObject(value, forKey = KEY_DATA_SERVER_URL)
            }
        }

    override var dataOwner: String?
        get() = defaults.stringForKey(KEY_DATA_OWNER)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(KEY_DATA_OWNER)
            } else {
                defaults.setObject(value, forKey = KEY_DATA_OWNER)
            }
        }

    override var themeMode: ThemeMode
        get() = defaults.stringForKey(KEY_THEME_MODE)
            ?.let { stored -> runCatching { ThemeMode.valueOf(stored) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        set(value) {
            defaults.setObject(value.name, forKey = KEY_THEME_MODE)
        }

    private companion object {
        const val KEY_SERVER_URL = "rustyfile.serverUrl"
        const val KEY_DATA_SERVER_URL = "rustyfile.dataServerUrl"
        const val KEY_DATA_OWNER = "rustyfile.dataOwner"
        const val KEY_THEME_MODE = "rustyfile.themeMode"
    }
}
