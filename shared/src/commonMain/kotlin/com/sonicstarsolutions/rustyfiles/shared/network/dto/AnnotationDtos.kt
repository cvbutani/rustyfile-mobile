package com.sonicstarsolutions.rustyfiles.shared.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TagDto(
    val id: Long,
    val name: String,
    /** `#rrggbb`. */
    val color: String,
    @SerialName("can_edit") val canEdit: Boolean = false,
)

@Serializable
data class TagListDto(val tags: List<TagDto>)

@Serializable
data class TaggedItemDto(
    val path: String,
    @SerialName("is_dir") val isDir: Boolean,
    @SerialName("tag_ids") val tagIds: List<Long>,
)

@Serializable
data class TaggedDto(val items: List<TaggedItemDto>)

@Serializable
data class CommentDto(
    val id: Long,
    val username: String,
    val body: String,
    /** Unix seconds. */
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long? = null,
    @SerialName("can_edit") val canEdit: Boolean,
    @SerialName("can_delete") val canDelete: Boolean,
)

@Serializable
data class CommentListDto(val comments: List<CommentDto>)

@Serializable
data class CreateTagDto(val name: String, val color: String)

@Serializable
data class CommentBodyDto(val body: String)
