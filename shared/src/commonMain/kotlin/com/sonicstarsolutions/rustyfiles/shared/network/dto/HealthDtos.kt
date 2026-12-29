package com.sonicstarsolutions.rustyfiles.shared.network.dto

import kotlinx.serialization.Serializable

/** `GET /api/health` response. Older servers do not report [version]. */
@Serializable
data class HealthDto(
    val status: String = "",
    val db: String = "",
    val version: String? = null,
)
