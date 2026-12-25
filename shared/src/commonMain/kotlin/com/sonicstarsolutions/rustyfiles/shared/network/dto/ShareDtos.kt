package com.sonicstarsolutions.rustyfiles.shared.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ShareListDto(val shares: List<ShareDto>)

@Serializable
data class ShareDto(
    val id: Long,
    /** `null` when the reader can no longer see what the link points to. */
    val path: String? = null,
    @SerialName("is_dir") val isDir: Boolean,
    @SerialName("has_password") val hasPassword: Boolean,
    /** Unix seconds. */
    @SerialName("expires_at") val expiresAt: Long? = null,
    @SerialName("max_downloads") val maxDownloads: Long? = null,
    @SerialName("download_count") val downloadCount: Long,
    @SerialName("created_by") val createdBy: String,
    /** Whether the link opens now. */
    val active: Boolean,
)

@Serializable
data class CreateShareBody(
    val path: String,
    val password: String? = null,
    @SerialName("expires_in_hours") val expiresInHours: Int? = null,
    @SerialName("max_downloads") val maxDownloads: Int? = null,
)

/** The token is returned once; the server keeps only its hash. */
@Serializable
data class CreatedShareDto(val token: String)
