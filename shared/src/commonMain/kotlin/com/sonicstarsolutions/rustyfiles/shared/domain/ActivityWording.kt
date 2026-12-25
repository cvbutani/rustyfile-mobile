package com.sonicstarsolutions.rustyfiles.shared.domain

import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityEntryDto

/** Wording of the activity feed; matches the web app's `lib/activity.ts`. */
object ActivityWording {
    private val verbs = mapOf(
        "sign_in" to "signed in",
        "upload" to "uploaded",
        "create_folder" to "created the folder",
        "edit" to "edited",
        "download" to "downloaded",
        "copy" to "copied",
        "move" to "moved",
        "trash" to "moved to trash",
        "delete" to "permanently deleted",
        "restore" to "restored",
        "purge" to "removed from trash",
        "restore_version" to "restored an older version of",
        "extract" to "extracted",
        "create_user" to "created the user",
        "update_user" to "changed the user",
        "delete_user" to "deleted the user",
        "share" to "created a share link to",
        "unshare" to "revoked a share link to",
    )

    private val clients = mapOf(
        "web" to "Web",
        "api_token" to "App",
        "webdav" to "WebDAV",
        "signed_url" to "Link",
        "share_link" to "Share link",
    )

    /** Shown when the server has no activity feed. */
    const val unsupportedMessage: String =
        "This server is too old to show activity. Update it to use this screen."

    /** What happened, as the end of the sentence "<user> …". */
    fun describe(entry: ActivityEntryDto): String {
        val verb = verbs[entry.action] ?: entry.action
        if (entry.action == "sign_in") return verb
        val source = entry.path ?: "something private"
        return if (entry.action == "copy" || entry.action == "move" || entry.action == "extract") {
            "$verb $source to ${entry.destPath ?: "a private folder"}"
        } else {
            "$verb $source"
        }
    }

    fun clientLabel(client: String): String = clients[client] ?: client
}
