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

    private companion object {
        const val KEY_SERVER_URL = "rustyfile.serverUrl"
    }
}
