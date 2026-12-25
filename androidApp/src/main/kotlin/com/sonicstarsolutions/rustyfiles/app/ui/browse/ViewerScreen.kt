package com.sonicstarsolutions.rustyfiles.app.ui.browse

/** Full-screen viewer shown above the browser. */
sealed interface ViewerScreen {
    val path: String

    data class Editor(
        override val path: String,
        val content: String = "",
        val originalContent: String = "",
        val etag: String? = null,
        val loading: Boolean = false,
        val saving: Boolean = false,
        val conflict: Boolean = false,
        val saveError: String? = null,
        val reloadError: String? = null,
        val loadError: String? = null,
    ) : ViewerScreen {
        val dirty: Boolean get() = content != originalContent
        val name: String get() = path.substringAfterLast('/')
    }

    data class Image(
        override val path: String,
        val bytes: ByteArray? = null,
        val loading: Boolean = false,
        val error: String? = null,
        val name: String = path.substringAfterLast('/'),
        val sizeBytes: Long = 0L,
        val mimeType: String? = null,
        val modified: String = "",
    ) : ViewerScreen

    data class Media(
        override val path: String,
        val url: String? = null,
        val urlVersion: Int = 0,
        val isVideo: Boolean = true,
        val loading: Boolean = false,
        val error: String? = null,
        val name: String = path.substringAfterLast('/'),
        val sizeBytes: Long = 0L,
        val mimeType: String? = null,
        val modified: String = "",
        /** Playback position to resume from after a signed URL refresh. */
        val resumePositionMs: Long = 0L,
        val resumePlayWhenReady: Boolean = true,
        /** Automatic re-sign attempts since playback last became ready. */
        val authRefreshCount: Int = 0,
    ) : ViewerScreen
}
