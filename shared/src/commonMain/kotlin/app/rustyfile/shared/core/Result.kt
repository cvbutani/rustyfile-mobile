package app.rustyfile.shared.core

/**
 * Result type used at the shared-module boundary instead of exceptions.
 * Phase 1 maps RustyFile HTTP errors (`{ "error": "..." }`) onto [AppError.Http] and friends.
 */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    data class Network(val message: String) : AppError
    data class Http(val status: Int, val message: String) : AppError
    data class Unexpected(val message: String) : AppError
}
