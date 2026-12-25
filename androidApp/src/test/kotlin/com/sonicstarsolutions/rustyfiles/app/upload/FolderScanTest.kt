package com.sonicstarsolutions.rustyfiles.app.upload

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderScanTest {
    @Test
    fun keepsStructureAndEmptyFoldersAndDoesNotLoop() {
        val tree = mapOf(
            "root" to listOf(TreeNode("sub", "sub", true), TreeNode("a", "a/b.txt", false)),
            "sub" to listOf(TreeNode("empty", "empty", true), TreeNode("locked", "locked", true), TreeNode("root", "loop", true)),
            "empty" to emptyList(),
        )
        val scan = scanFolder("root", "Photos", { tree[it] }) { it.id }
        assertEquals(listOf("a" to "Photos/a_b.txt"), scan.files)
        assertEquals(listOf("Photos/sub/empty"), scan.emptyFolders)
        assertEquals(1, scan.unreadableFolders)
    }
}
