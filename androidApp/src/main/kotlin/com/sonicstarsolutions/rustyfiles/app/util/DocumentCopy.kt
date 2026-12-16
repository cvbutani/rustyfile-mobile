package com.sonicstarsolutions.rustyfiles.app.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copies a picked document into the app cache so the shared upload manager
 * gets a stable local path that survives the picker's temporary grant.
 * Returns the absolute path, or null when the document cannot be read.
 */
suspend fun copyToUploadCache(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val displayName = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
            ?: "upload.bin"

        val safeName = File(displayName).name
        val directory = File(context.cacheDir, "uploads/${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val target = File(directory, safeName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null

        target.absolutePath
    }.getOrNull()
}
