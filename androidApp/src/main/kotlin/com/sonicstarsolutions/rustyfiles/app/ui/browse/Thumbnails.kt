package com.sonicstarsolutions.rustyfiles.app.ui.browse

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Returns JPEG bytes for an entry, or null when there is no thumbnail to show. */
typealias ThumbnailSource = suspend (FileEntryDto) -> ByteArray?

val LocalThumbnails = staticCompositionLocalOf<ThumbnailSource> { { null } }

/** Rows that fly past during a scroll never spend one of the server's rate-limited requests. */
private const val SETTLE_MS = 150L

/**
 * The entry's thumbnail, or [fallback] (the type icon) while it loads and when there is none.
 * Leaving composition cancels the request.
 */
@Composable
internal fun Thumbnail(
    entry: FileEntryDto,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    val source = LocalThumbnails.current
    val image by produceState<ImageBitmap?>(null, entry.path, entry.modified, entry.size) {
        value = null
        if (entry.isDir || !FileKinds.isImage(entry)) return@produceState
        delay(SETTLE_MS)
        val bytes = source(entry) ?: return@produceState
        value = withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    val loaded = image
    if (loaded == null) {
        fallback()
    } else {
        Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}
