package com.sonicstarsolutions.rustyfiles.app.ui.browse

/**
 * Maps between an item's position in the listing (folders first, as the grid shows it) and its
 * row in the list layouts, which have group headers.
 */
internal data class ListingLayout(val folders: Int, val files: Int) {
    private val folderHeader = if (folders > 0) 1 else 0

    /** Phone list: folder header, folders, file header, files. */
    fun listIndexOf(item: Int): Int = when {
        item <= 0 -> 0
        item < folders -> item + folderHeader
        else -> item + folderHeader + 1
    }

    fun itemAtList(index: Int): Int {
        val fileHeader = folderHeader + folders
        val item = if (index <= fileHeader) index - folderHeader else index - folderHeader - 1
        return item.coerceIn(0, maxOf(folders + files - 1, 0))
    }

    /** Tablet: one column each, with its own header. */
    fun filesPaneIndexOf(item: Int): Int = if (item <= folders) 0 else item - folders + 1

    fun folderPaneIndexOf(item: Int): Int = if (item <= 0 || folders == 0) 0 else minOf(item + 1, folders)

    fun itemAtFilesPane(index: Int): Int = if (index <= 0) 0 else folders + index - 1
}
