package com.sonicstarsolutions.rustyfiles.shared.network.dto

import com.sonicstarsolutions.rustyfiles.shared.auth.Account
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MeDto(val user: MeUserDto)

@Serializable
data class MeUserDto(
    val id: Long,
    val username: String,
    val role: String,
    @SerialName("created_at") val createdAt: String,
) {
    fun toAccount(): Account = Account(id, username, role, createdAt)
}

@Serializable
data class ActivityPageDto(
    val entries: List<ActivityEntryDto>,
    /** Pass as `before` for older rows; `null` when there are none. */
    @SerialName("next_before") val nextBefore: Long? = null,
)

@Serializable
data class ActivityEntryDto(
    val id: Long,
    /** Unix seconds. */
    val ts: Long,
    val username: String,
    val action: String,
    /** `null` when there is none or the reader may not see it. */
    val path: String? = null,
    @SerialName("dest_path") val destPath: String? = null,
    val client: String,
)
