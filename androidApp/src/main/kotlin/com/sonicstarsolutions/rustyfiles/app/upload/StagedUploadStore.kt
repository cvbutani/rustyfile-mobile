package com.sonicstarsolutions.rustyfiles.app.upload

import android.content.Context
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.transfers.LocalUpload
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
        val folders = root.optJSONArray("folders") ?: JSONArray()
        return Ledger(
            folders = List(folders.length()) { folder(folders.getJSONObject(it)) },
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
        val folders = JSONArray()
        ledger.folders.forEach { folders.put(json(it)) }
        val root = JSONObject()
            .put("staged", staged)
            .put("copying", JSONArray(ledger.copying))
            .put("folders", folders)
        preferences.edit().putString(KEY, root.toString()).commit()
    }

    private fun json(folder: StagedFolder): JSONObject {
        val files = JSONArray()
        folder.files.forEach {
            files.put(JSONObject().put("localPath", it.localPath).put("relativePath", it.relativePath))
        }
        return JSONObject()
            .put("id", folder.id)
            .put("name", folder.name)
            .put("destination", folder.destination)
            .put("serverUrl", folder.serverUrl)
            .put("files", files)
            .put("emptyFolders", JSONArray(folder.emptyFolders))
            .putOpt("conflict", folder.conflict?.name)
            .putOpt("taken", folder.taken?.let { JSONArray(it) })
    }

    private fun folder(json: JSONObject): StagedFolder {
        val files = json.getJSONArray("files")
        val empty = json.getJSONArray("emptyFolders")
        val taken = json.optJSONArray("taken")
        return StagedFolder(
            id = json.getString("id"),
            name = json.getString("name"),
            destination = json.getString("destination"),
            serverUrl = json.getString("serverUrl"),
            files = List(files.length()) {
                val file = files.getJSONObject(it)
                LocalUpload(file.getString("localPath"), file.getString("relativePath"))
            },
            emptyFolders = List(empty.length()) { empty.getString(it) },
            conflict = json.optString("conflict").takeIf { it.isNotEmpty() }?.let(UploadConflict::valueOf),
            taken = taken?.let { names -> List(names.length()) { names.getString(it) }.toSet() },
        )
    }

    private companion object {
        const val KEY = "ledger"
    }
}
