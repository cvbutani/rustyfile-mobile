package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.core.retryOnRateLimit
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.data.PathResult
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.data.outcome
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.StatResult
import com.sonicstarsolutions.rustyfiles.shared.network.createDirectory
import com.sonicstarsolutions.rustyfiles.shared.network.stat

/** A file of a picked folder. */
data class LocalUpload(
    val localPath: String,
    /** `/`-separated path below the upload destination, including the file name. */
    val relativePath: String,
)

/** [task] is set when the file was queued, otherwise [error] says why not. */
data class FolderFileResult(
    val relativePath: String,
    val task: UploadTask? = null,
    val error: String? = null,
)

data class FolderUploadResult(
    /** One per file, in the order given. */
    val files: List<FolderFileResult>,
    /**
     * One per folder needed, ancestors included, parents first, by its full server path. A
     * folder that was already there is [BulkOutcome.DONE].
     */
    val folders: List<PathResult>,
)

/** Queues a whole folder: its files, its subfolders and its empty folders. */
class FolderUploader(
    private val api: ApiClient,
    private val authRepository: AuthRepository,
    private val uploads: UploadManager,
) {
    /**
     * The relative paths among [files] whose name is already taken in their folder. Call before
     * [enqueue] to ask Replace / Keep both / Skip; for Skip, leave those files out.
     */
    suspend fun existing(destination: String, files: List<LocalUpload>): AppResult<Set<String>> {
        val taken = mutableSetOf<String>()
        val byFolder = files.filter { isSafe(it.relativePath) }
            .groupBy { it.relativePath.substringBeforeLast('/', "") }
        for ((folder, inFolder) in byFolder) {
            val names = inFolder.map { it.relativePath.substringAfterLast('/') }
            val result = retryOnRateLimit { uploads.existingNames(join(destination, folder), names) }
            when (result) {
                is AppResult.Failure -> return result
                is AppResult.Success -> inFolder
                    .filter { it.relativePath.substringAfterLast('/') in result.value }
                    .forEach { taken += it.relativePath }
            }
        }
        return AppResult.Success(taken)
    }

    /**
     * Creates the folders under [destination] and queues every file with [conflict]. The caller
     * then starts processing, as after [UploadManager.enqueue].
     *
     * @param emptyFolders `/`-separated folder paths below [destination] that hold no files.
     */
    suspend fun enqueue(
        destination: String,
        files: List<LocalUpload>,
        emptyFolders: List<String>,
        conflict: UploadConflict,
    ): FolderUploadResult = enqueue(destination, files, emptyFolders, conflict, taken = null)

    /**
     * As above, for a choice made about the [taken] relative paths only: any other file is
     * never replaced, so a name that appeared since the question was asked is asked about.
     * A null [taken] applies [conflict] to every file.
     */
    suspend fun enqueue(
        destination: String,
        files: List<LocalUpload>,
        emptyFolders: List<String>,
        conflict: UploadConflict,
        taken: Set<String>?,
    ): FolderUploadResult {
        val startedIn = uploads.wipeCount
        val folders = createFolders(destination, files, emptyFolders)
        // Signed out meanwhile: these files must not enter the next user's queue.
        if (uploads.wipeCount != startedIn) {
            return FolderUploadResult(files.map { FolderFileResult(it.relativePath, error = "Signed out") }, folders)
        }
        val safe = files.filter { isSafe(it.relativePath) }
        val queued = uploads.enqueueAll(
            safe.map {
                UploadRequest(
                    localPath = it.localPath,
                    destination = join(destination, it.relativePath.substringBeforeLast('/', "")),
                    filename = it.relativePath.substringAfterLast('/'),
                    conflict = if (
                        conflict == UploadConflict.REPLACE && taken != null && it.relativePath !in taken
                    ) {
                        UploadConflict.FAIL
                    } else {
                        conflict
                    },
                )
            },
        ).iterator()

        val results = files.map { file ->
            if (!isSafe(file.relativePath)) {
                FolderFileResult(file.relativePath, error = INVALID_PATH)
            } else {
                when (val result = queued.next()) {
                    is AppResult.Success -> FolderFileResult(file.relativePath, task = result.value)
                    is AppResult.Failure -> FolderFileResult(file.relativePath, error = result.error.message())
                }
            }
        }
        return FolderUploadResult(results, folders)
    }

    private suspend fun createFolders(
        destination: String,
        files: List<LocalUpload>,
        emptyFolders: List<String>,
    ): List<PathResult> {
        val named = (
            files.filter { isSafe(it.relativePath) }.map { it.relativePath.substringBeforeLast('/', "") } +
                emptyFolders
            ).filter { it.isNotEmpty() }
        // The server creates one level per request, so every ancestor is needed, parents first.
        val wanted = named.flatMap { folder ->
            if (!isSafe(folder)) return@flatMap listOf(folder)
            val segments = folder.split('/')
            segments.indices.map { segments.take(it + 1).joinToString("/") }
        }.distinct().sortedBy { folder -> folder.count { it == '/' } }

        val serverUrl = authRepository.session.value?.serverUrl
        val token = authRepository.currentToken()
        val results = mutableListOf<PathResult>()
        var stopped = false
        val failed = mutableSetOf<String>()
        for (folder in wanted) {
            val path = join(destination, folder)
            val result = when {
                !isSafe(folder) -> PathResult(path, BulkOutcome.FAILED, error = INVALID_PATH)
                serverUrl == null || token == null ->
                    PathResult(path, BulkOutcome.FAILED, error = "Not connected")
                stopped -> PathResult(path, BulkOutcome.NOT_SENT)
                // Not sent: below a file the server answers 500, which would stop the run.
                folder.substringBeforeLast('/', "") in failed ->
                    PathResult(path, BulkOutcome.FAILED, error = NO_PARENT)
                else -> createFolder(serverUrl, token, path)
            }
            if (result.outcome == BulkOutcome.UNKNOWN) stopped = true
            if (result.outcome == BulkOutcome.FAILED) failed += folder
            results += result
        }
        return results
    }

    private suspend fun createFolder(serverUrl: String, token: String, path: String): PathResult {
        val error = when (val result = retryOnRateLimit { api.createDirectory(serverUrl, token, path) }) {
            is AppResult.Success -> return PathResult(path, BulkOutcome.DONE)
            is AppResult.Failure -> result.error
        }
        val status = (error as? AppError.Http)?.status
        // 409 is fine when a folder is there, not when a file has the name.
        if (status == 409) {
            val existing = api.stat(serverUrl, token, path)
            if (existing is AppResult.Success && existing.value is StatResult.Directory) {
                return PathResult(path, BulkOutcome.DONE, status)
            }
        }
        return PathResult(path, error.outcome(), status, error = error.message())
    }

    /** Rejects paths that would leave [destination][enqueue] or name nothing. */
    private fun isSafe(relativePath: String): Boolean =
        relativePath.split('/').none { it.isBlank() || it == "." || it == ".." }

    private fun join(folder: String, child: String): String = when {
        folder.isBlank() -> child
        child.isEmpty() -> folder
        else -> "$folder/$child"
    }

    private companion object {
        const val INVALID_PATH = "Invalid file or folder name"
        const val NO_PARENT = "The parent folder couldn't be created"
    }
}
