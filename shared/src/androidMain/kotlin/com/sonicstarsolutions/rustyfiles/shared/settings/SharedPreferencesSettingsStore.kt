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

    override var dataServerUrl: String?
        get() = prefs.getString(KEY_DATA_SERVER_URL, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_DATA_SERVER_URL) else putString(KEY_DATA_SERVER_URL, value)
            }.apply()
        }

    override var dataOwner: String?
        get() = prefs.getString(KEY_DATA_OWNER, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_DATA_OWNER) else putString(KEY_DATA_OWNER, value)
            }.apply()
        }

    override var themeMode: ThemeMode
        get() = prefs.getString(KEY_THEME_MODE, null)
            ?.let { stored -> runCatching { ThemeMode.valueOf(stored) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    private companion object {
        const val PREFS_NAME = "rustyfile_settings"
        const val KEY_SERVER_URL = "server_url"
        const val KEY_DATA_SERVER_URL = "data_server_url"
        const val KEY_DATA_OWNER = "data_owner"
        const val KEY_THEME_MODE = "theme_mode"
    }
}
