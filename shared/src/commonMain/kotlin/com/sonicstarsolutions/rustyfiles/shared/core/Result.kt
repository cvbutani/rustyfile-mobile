package com.sonicstarsolutions.rustyfiles.shared.core

/** Result type used at the shared-module boundary instead of exceptions. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    data class Network(val message: String) : AppError
    data class Http(val status: Int, val message: String) : AppError
    data class Unexpected(val message: String) : AppError
    data class Validation(val message: String) : AppError
}

/** Human-readable message for UI state. */
fun AppError.message(): String = when (this) {
    is AppError.Network -> message
    is AppError.Http -> message
    is AppError.Unexpected -> message
    is AppError.Validation -> message
}
