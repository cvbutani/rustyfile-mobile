package com.sonicstarsolutions.rustyfiles.app.util

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.sonicstarsolutions.rustyfiles.app.upload.FolderScan
import com.sonicstarsolutions.rustyfiles.app.upload.TreeNode
import com.sonicstarsolutions.rustyfiles.app.upload.scanFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lists everything below a folder picked with the system tree picker; null if it cannot be read. */
suspend fun scanTree(context: Context, tree: Uri): FolderScan<Uri>? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val rootName = resolver.query(
            DocumentsContract.buildDocumentUriUsingTree(tree, rootId),
            arrayOf(Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: "folder"

        fun children(id: String): List<TreeNode>? = runCatching {
            resolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
                arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
                null,
                null,
                null,
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            TreeNode(
                                id = cursor.getString(0),
                                name = cursor.getString(1) ?: "upload.bin",
                                isDir = cursor.getString(2) == Document.MIME_TYPE_DIR,
                            ),
                        )
                    }
                }
            }
        }.getOrNull()

        scanFolder(rootId, rootName, ::children) { DocumentsContract.buildDocumentUriUsingTree(tree, it.id) }
    }.getOrNull()
}
