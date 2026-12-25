package com.sonicstarsolutions.rustyfiles.app.upload

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One name conflict to put in front of the user. */
sealed interface NameConflict {
    val filename: String
    val destination: String

    /** Not queued yet: the name was found to be taken before queuing. */
    data class Staged(val upload: StagedUpload) : NameConflict {
        override val filename get() = upload.filename
        override val destination get() = upload.destination
    }

    /** Queued without asking, then refused by the server. */
    data class Queued(
        val id: String,
        override val filename: String,
        override val destination: String,
    ) : NameConflict
}

/** A null choice on [UploadIntake.resolve] means Skip. */
typealias ConflictChoice = UploadConflict?

/**
 * The only way into the upload queue. Lives for the whole process, so rotation does not
 * interrupt it, and never replaces a file unless the user chose Replace.
 */
class UploadIntake(
    private val uploadManager: UploadManager,
    private val store: StagedUploadStore,
    private val scope: CoroutineScope,
    private val onQueued: () -> Unit,
) {
    private val mutex = Mutex()

    private val _stagedConflicts = MutableStateFlow<List<NameConflict.Staged>>(emptyList())
    val stagedConflicts: StateFlow<List<NameConflict.Staged>> = _stagedConflicts.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    /** Copies each source into the cache with [stage], then queues or asks. */
    fun <T> add(destination: String, sources: List<T>, stage: suspend (T) -> String?) {
        scope.launch {
            var unreadable = 0
            for (source in sources) {
                val path = stage(source)
                if (path == null) unreadable += 1 else store.add(StagedUpload(path, destination))
            }
            if (unreadable > 0) _notices.emit("Couldn't read $unreadable file(s)")
            process()
        }
    }

    /** Picks up files staged before the process died. */
    fun resume() {
        scope.launch { process() }
    }

    /** Applies the user's choice to every conflict in [conflicts]. */
    fun resolve(conflicts: List<NameConflict>, choice: ConflictChoice) {
        scope.launch {
            mutex.withLock {
                val outcome = Outcome()
                for (conflict in conflicts) {
                    when (conflict) {
                        is NameConflict.Staged -> resolveStaged(conflict, choice, outcome)
                        is NameConflict.Queued -> resolveQueued(conflict, choice, outcome)
                    }
                }
                finish(outcome)
            }
        }
    }

    /** Forgets staged files; used by the disconnect wipe. */
    suspend fun clear() = mutex.withLock {
        store.clear()
        _stagedConflicts.value = emptyList()
    }

    private suspend fun process() = mutex.withLock {
        uploadManager.reload()
        val queuedPaths = uploadManager.uploads.value.mapTo(mutableSetOf()) { it.localPath }
        // Queued just before the process died, but not yet dropped from the store.
        store.all().filter { it.localPath in queuedPaths }.forEach(store::remove)

        val outcome = Outcome()
        val conflicts = mutableListOf<NameConflict.Staged>()
        for ((destination, items) in store.all().groupBy { it.destination }) {
            val pending = uploadManager.uploads.value
                .filter {
                    it.destination == destination &&
                        (it.state == UploadState.QUEUED ||
                            it.state == UploadState.UPLOADING ||
                            it.state == UploadState.PAUSED)
                }
                .map { it.filename }
            val onServer = when (
                val result = uploadManager.existingNames(destination, items.map { it.filename })
            ) {
                is AppResult.Success -> result.value
                // Offline: queue with FAIL and ask when the server refuses the name.
                is AppResult.Failure -> emptySet()
            }
            val (free, taken) = splitByName(items, onServer + pending)
            conflicts += taken.map(NameConflict::Staged)
            for (item in free) {
                if (!queue(item, UploadConflict.FAIL, outcome)) conflicts += NameConflict.Staged(item)
            }
        }
        _stagedConflicts.value = conflicts
        finish(outcome)
    }

    private suspend fun resolveStaged(
        conflict: NameConflict.Staged,
        choice: ConflictChoice,
        outcome: Outcome,
    ) {
        if (conflict.upload !in store.all()) return
        if (choice == null) {
            store.remove(conflict.upload)
            val file = File(conflict.upload.localPath)
            file.delete()
            file.parentFile?.delete()
        } else {
            queue(conflict.upload, choice, outcome)
        }
        _stagedConflicts.value -= conflict
    }

    private suspend fun resolveQueued(
        conflict: NameConflict.Queued,
        choice: ConflictChoice,
        outcome: Outcome,
    ) {
        if (uploadManager.uploads.value.none { it.id == conflict.id && it.isNameConflict }) return
        if (choice == null) {
            uploadManager.remove(conflict.id)
        } else {
            uploadManager.resolveConflict(conflict.id, choice)
            outcome.queued += 1
        }
    }

    /** Returns false when the file has to be asked about first. */
    private suspend fun queue(
        item: StagedUpload,
        conflict: UploadConflict,
        outcome: Outcome,
    ): Boolean {
        var candidate = item
        var number = 1
        while (true) {
            val result = uploadManager.enqueue(candidate.localPath, candidate.destination, conflict)
            val task = when (result) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> {
                    store.remove(candidate)
                    outcome.failure = result.error.message()
                    return true
                }
            }
            if (task.localPath == candidate.localPath) {
                store.remove(candidate)
                outcome.queued += 1
                return true
            }
            // The queue treats a pending upload with the same name and size as this one and
            // would drop this file, so make room for it according to the choice.
            when (conflict) {
                UploadConflict.FAIL -> return false
                UploadConflict.REPLACE -> uploadManager.remove(task.id)
                UploadConflict.RENAME -> {
                    number += 1
                    candidate = renamed(candidate, numberedName(item.filename, number)) ?: run {
                        outcome.failure = "Couldn't copy ${item.filename}"
                        return true
                    }
                }
            }
        }
    }

    /** Moves a staged file under a new name, recording the copy before dropping the original. */
    private fun renamed(item: StagedUpload, filename: String): StagedUpload? = runCatching {
        val source = File(item.localPath)
        val directory = File(source.parentFile?.parentFile, UUID.randomUUID().toString())
        val target = source.copyTo(File(directory, filename))
        val copy = item.copy(localPath = target.absolutePath)
        store.add(copy)
        store.remove(item)
        source.delete()
        source.parentFile?.delete()
        copy
    }.getOrNull()

    private suspend fun finish(outcome: Outcome) {
        val queued = outcome.queued
        val failure = outcome.failure
        if (queued > 0) {
            _notices.emit(
                when {
                    failure != null -> "Queued $queued file(s); last error: $failure"
                    queued == 1 -> "Queued 1 file"
                    else -> "Queued $queued files"
                },
            )
            uploadManager.start()
            onQueued()
        } else if (failure != null) {
            _notices.emit("Upload failed: $failure")
        }
    }

    private class Outcome {
        var queued = 0
        var failure: String? = null
    }
}
