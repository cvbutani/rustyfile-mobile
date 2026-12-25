package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create

/** [ThumbnailLoader.load] as `NSData`, ready for `UIImage(data:)`. */
@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
suspend fun ThumbnailLoader.loadData(entry: FileEntryDto, size: Int): NSData? {
    val bytes = load(entry, size)?.takeIf { it.isNotEmpty() } ?: return null
    return bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.convert()) }
}
