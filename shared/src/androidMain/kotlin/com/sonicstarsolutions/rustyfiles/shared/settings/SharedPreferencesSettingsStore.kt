package com.sonicstarsolutions.rustyfiles.shared.settings

import android.content.Context

/** [SettingsStore] backed by private SharedPreferences. Holds no secrets. */
class SharedPreferencesSettingsStore(context: Context) : SettingsStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override var serverUrl: String?
        get() = prefs.getString(KEY_SERVER_URL, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_SERVER_URL) else putString(KEY_SERVER_URL, value)
            }.apply()
        }

    private companion object {
        const val PREFS_NAME = "rustyfile_settings"
        const val KEY_SERVER_URL = "server_url"
    }
}
