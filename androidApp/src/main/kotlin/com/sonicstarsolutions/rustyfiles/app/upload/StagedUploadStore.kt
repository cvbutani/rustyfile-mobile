package com.sonicstarsolutions.rustyfiles.app.upload

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Staged files waiting to be queued, persisted so that an unanswered name conflict
 * survives process death. Writes are committed before returning; call off the main thread.
 */
class StagedUploadStore(context: Context) {
    private val preferences = context.getSharedPreferences("staged_uploads", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<StagedUpload> {
        val array = JSONArray(preferences.getString(KEY, "[]"))
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            StagedUpload(item.getString("localPath"), item.getString("destination"))
        }
    }

    @Synchronized
    fun add(item: StagedUpload) = save(all() + item)

    @Synchronized
    fun remove(item: StagedUpload) = save(all() - item)

    @Synchronized
    fun clear() = save(emptyList())

    private fun save(items: List<StagedUpload>) {
        val array = JSONArray()
        items.forEach {
            array.put(JSONObject().put("localPath", it.localPath).put("destination", it.destination))
        }
        preferences.edit().putString(KEY, array.toString()).commit()
    }

    private companion object {
        const val KEY = "items"
    }
}
