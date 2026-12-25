package com.sonicstarsolutions.rustyfiles.app.upload

/** One child of a picked folder, as the document provider lists it. */
data class TreeNode(val id: String, val name: String, val isDir: Boolean)

/** A picked folder flattened. Paths are `/`-separated and start with the folder's own name. */
data class FolderScan<T>(
    val files: List<Pair<T, String>>,
    val emptyFolders: List<String>,
    /** Folders that could not be listed. */
    val unreadableFolders: Int = 0,
)

private const val MAX_DEPTH = 64

/** Walks the tree below [rootId]; [children] returns null for a folder it cannot list. */
fun <T> scanFolder(
    rootId: String,
    rootName: String,
    children: (String) -> List<TreeNode>?,
    source: (TreeNode) -> T,
): FolderScan<T> {
    val files = mutableListOf<Pair<T, String>>()
    val empty = mutableListOf<String>()
    var unreadable = 0
    val seen = mutableSetOf<String>()
    val waiting = ArrayDeque(listOf(rootId to clean(rootName)))
    while (waiting.isNotEmpty()) {
        val (id, path) = waiting.removeFirst()
        // A provider that lists a folder inside itself must not loop.
        if (!seen.add(id) || path.count { it == '/' } >= MAX_DEPTH) continue
        val nodes = children(id)
        if (nodes == null) {
            unreadable += 1
            continue
        }
        if (nodes.isEmpty()) empty += path
        for (node in nodes) {
            val child = "$path/${clean(node.name)}"
            if (node.isDir) waiting += node.id to child else files += source(node) to child
        }
    }
    return FolderScan(files, empty, unreadable)
}

/** A display name is one path segment, whatever the provider puts in it. */
private fun clean(name: String): String = name.replace('/', '_')
