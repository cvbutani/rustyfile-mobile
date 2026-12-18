package com.sonicstarsolutions.rustyfiles.app.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

private val DOCUMENT_MIME_TYPES = mapOf(
    "pdf" to "application/pdf",
    "doc" to "application/msword",
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "xls" to "application/vnd.ms-excel",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "ppt" to "application/vnd.ms-powerpoint",
    "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "odt" to "application/vnd.oasis.opendocument.text",
    "ods" to "application/vnd.oasis.opendocument.spreadsheet",
    "odp" to "application/vnd.oasis.opendocument.presentation",
    "rtf" to "application/rtf",
    "txt" to "text/plain",
    "csv" to "text/csv",
)

fun resolveMimeType(name: String, declared: String?): String {
    if (!declared.isNullOrBlank() && declared != "application/octet-stream") return declared
    val extension = name.substringAfterLast('.', "").lowercase()
    DOCUMENT_MIME_TYPES[extension]?.let { return it }
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
}

/**
 * Hands a downloaded file to an installed viewer app. Returns an error message when no
 * activity can handle the file, or null when the chooser was launched.
 */
fun openFileExternally(context: Context, file: File, mimeType: String): String? {
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(file.name, uri)
        }
        val chooser = Intent.createChooser(viewIntent, "Open ${file.name} with").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        null
    } catch (e: ActivityNotFoundException) {
        "No app found to open ${file.name}"
    } catch (e: Exception) {
        "Couldn't open ${file.name}: ${e.message ?: "unknown error"}"
    }
}
