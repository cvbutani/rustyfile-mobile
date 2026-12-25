package com.sonicstarsolutions.rustyfiles.app.upload

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * [LedgerStore] in preferences, so that an unanswered name conflict survives process death.
 * Saves are committed before returning; call off the main thread.
 */
class StagedUploadStore(context: Context) : LedgerStore {
    private val preferences = context.getSharedPreferences("staged_uploads", Context.MODE_PRIVATE)

    override fun load(): Ledger {
        val root = JSONObject(preferences.getString(KEY, null) ?: return Ledger())
        val staged = root.getJSONArray("staged")
        val copying = root.getJSONArray("copying")
        return Ledger(
            staged = List(staged.length()) { index ->
                val item = staged.getJSONObject(index)
                StagedUpload(
                    localPath = item.getString("localPath"),
                    destination = item.getString("destination"),
                    serverUrl = item.getString("serverUrl"),
                )
            },
            copying = List(copying.length()) { copying.getString(it) }.toSet(),
        )
    }

    override fun save(ledger: Ledger) {
        val staged = JSONArray()
        ledger.staged.forEach {
            staged.put(
                JSONObject()
                    .put("localPath", it.localPath)
                    .put("destination", it.destination)
                    .put("serverUrl", it.serverUrl),
            )
        }
        val root = JSONObject().put("staged", staged).put("copying", JSONArray(ledger.copying))
        preferences.edit().putString(KEY, root.toString()).commit()
    }

    private companion object {
        const val KEY = "ledger"
    }
}
