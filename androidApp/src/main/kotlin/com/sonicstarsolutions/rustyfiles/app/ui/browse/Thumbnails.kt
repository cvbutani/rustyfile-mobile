package com.sonicstarsolutions.rustyfiles.app.ui.browse

import android.graphics.BitmapFactory
import android.util.LruCache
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

/** Decoded thumbnails, so a row scrolled back into view shows at once. */
class ThumbnailMemory {
    private val cache = object : LruCache<String, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun get(entry: FileEntryDto): ImageBitmap? = cache.get(key(entry))

    fun put(entry: FileEntryDto, image: ImageBitmap) {
        cache.put(key(entry), image)
    }

    fun clear() = cache.evictAll()

    private fun key(entry: FileEntryDto) = "${entry.path}\n${entry.modified}\n${entry.size}"
}

private const val MEMORY_BYTES = 16 * 1024 * 1024

val LocalThumbnailMemory = staticCompositionLocalOf { ThumbnailMemory() }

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
    val memory = LocalThumbnailMemory.current
    val image by produceState(memory.get(entry), entry.path, entry.modified, entry.size) {
        value = memory.get(entry)
        if (value != null || entry.isDir || !FileKinds.isImage(entry)) return@produceState
        delay(SETTLE_MS)
        val bytes = source(entry) ?: return@produceState
        value = withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }?.also { memory.put(entry, it) }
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
