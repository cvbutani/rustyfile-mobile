package com.sonicstarsolutions.rustyfiles.shared.domain

import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareDto

/** Wording of share links; matches the web app's Shared links page. */
object ShareWording {
    /** Shown when the server has no share links. */
    const val unsupportedMessage: String =
        "This server is too old for share links. Update it to use this screen."

    fun title(share: ShareDto): String {
        val path = share.path ?: return "No longer available to you"
        return if (share.isDir) "$path/" else path
    }

    /** One line about a link, without its expiry date, which each platform formats. */
    fun summary(share: ShareDto, nowSeconds: Long): String {
        val expiresAt = share.expiresAt
        val maxDownloads = share.maxDownloads
        val state = when {
            share.active -> "Active"
            expiresAt != null && expiresAt <= nowSeconds -> "Expired"
            maxDownloads != null && share.downloadCount >= maxDownloads -> "Used up"
            else -> "Not available"
        }
        val downloads = if (maxDownloads == null) {
            "${share.downloadCount} downloads"
        } else {
            "${share.downloadCount} of $maxDownloads downloads"
        }
        return listOfNotNull(
            state,
            "by ${share.createdBy}",
            "Password".takeIf { share.hasPassword },
            downloads,
        ).joinToString(" · ")
    }
}
