package com.sonicstarsolutions.rustyfiles.app.upload

import com.sonicstarsolutions.rustyfiles.app.bulk.BulkReport
import com.sonicstarsolutions.rustyfiles.app.bulk.count
import com.sonicstarsolutions.rustyfiles.app.bulk.reason
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.transfers.FolderUploader
import com.sonicstarsolutions.rustyfiles.shared.transfers.LocalUpload
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

data class FolderConflict(
    val folder: StagedFolder,
    /** Relative paths whose name is taken. */
    val taken: Set<String>,
)

/** A null choice on [UploadIntake.resolve] means Skip. */
typealias ConflictChoice = UploadConflict?

/**
 * The only way into the upload queue. Lives for the whole process, so rotation does not
 * interrupt it, and never replaces a file unless the user chose Replace.
 */
class UploadIntake(
    private val uploadManager: UploadManager,
    private val ledger: StagingLedger,
    private val stagingRoot: File,
    private val scope: CoroutineScope,
    private val serverUrl: () -> String?,
    private val onQueued: () -> Unit,
    private val folderUploader: FolderUploader,
    /** Folders were created on the server, which no upload completion will announce. */
    private val onFoldersCreated: () -> Unit,
) {
    private val mutex = Mutex()

    /** Parent of every job, so [clear] can stop the ones in flight. */
    private val jobs = SupervisorJob(scope.coroutineContext[Job])

    private val _stagedConflicts = MutableStateFlow<List<NameConflict.Staged>>(emptyList())
    val stagedConflicts: StateFlow<List<NameConflict.Staged>> = _stagedConflicts.asStateFlow()

    /** Folder uploads with taken names, waiting for Replace / Keep both / Skip. */
    private val _folderConflicts = MutableStateFlow<List<FolderConflict>>(emptyList())
    val folderConflicts: StateFlow<List<FolderConflict>> = _folderConflicts.asStateFlow()

    private val _report = MutableStateFlow<BulkReport?>(null)
    val report: StateFlow<BulkReport?> = _report.asStateFlow()

    /** A channel, so a notice raised before the UI collects is not lost. */
    private val _notices = Channel<String>(Channel.BUFFERED)
    val notices: Flow<String> = _notices.receiveAsFlow()

    /** Copies each source into its own sandbox with [stage], then queues or asks. */
    fun <T> add(destination: String, sources: List<T>, stage: suspend (T, File) -> String?) {
        val server = serverUrl() ?: return
        val directories = sources.map { File(stagingRoot, UUID.randomUUID().toString()) }
        val paths = directories.map { it.absolutePath }
        val reserved = ledger.reserve(paths)
        scope.launch(jobs) {
            var unreadable = 0
            try {
                if (!ledger.recordCopying(reserved, paths)) return@launch
                for ((source, directory) in sources.zip(directories)) {
                    val path = stage(source, directory)
                    ensureActive()
                    if (path == null) {
                        unreadable += 1
                        directory.deleteRecursively()
                    }
                    val upload = path?.let { StagedUpload(it, destination, server) }
                    if (!ledger.finishCopy(reserved, directory.absolutePath, upload)) return@launch
                }
            } finally {
                ledger.release(paths)
            }
            if (unreadable > 0) _notices.send("Couldn't read $unreadable file(s)")
            process()
        }
    }

    /**
     * Copies a whole picked folder into the sandbox, then queues it or asks about taken names.
     * Nothing is queued unless the copying finished.
     */
    fun <T> addFolder(
        destination: String,
        scan: suspend () -> FolderScan<T>?,
        stage: suspend (T, File) -> String?,
    ) {
        val server = serverUrl() ?: return
        // Recorded while listing, so a process death there is reported too.
        val directories = mutableListOf(File(stagingRoot, UUID.randomUUID().toString()).absolutePath)
        val reserved = ledger.reserve(directories)
        scope.launch(jobs) {
            try {
                if (!ledger.recordCopying(reserved, directories)) return@launch
                val found = scan()
                if (found == null) {
                    ledger.finishFolder(reserved, directories, null)
                    _notices.send("Couldn't read that folder")
                    return@launch
                }
                val targets = found.files.map { File(stagingRoot, UUID.randomUUID().toString()) }
                val paths = targets.map { it.absolutePath }
                ledger.reserve(paths)
                directories += paths
                if (!ledger.recordCopying(reserved, paths)) return@launch

                val files = mutableListOf<LocalUpload>()
                val unreadable = mutableListOf<String>()
                for ((entry, directory) in found.files.zip(targets)) {
                    val (source, relativePath) = entry
                    val path = stage(source, directory)
                    ensureActive()
                    if (path == null) {
                        unreadable += "$relativePath: couldn't be read"
                        directory.deleteRecursively()
                    } else {
                        files += LocalUpload(path, relativePath)
                    }
                }
                val first = files.firstOrNull()?.relativePath ?: found.emptyFolders.firstOrNull()
                val folder = first?.let {
                    StagedFolder(
                        id = UUID.randomUUID().toString(),
                        name = it.substringBefore('/'),
                        destination = destination,
                        serverUrl = server,
                        files = files,
                        emptyFolders = found.emptyFolders,
                    )
                }
                if (!ledger.finishFolder(reserved, directories, folder)) return@launch
                if (unreadable.isNotEmpty() || found.unreadableFolders > 0) {
                    val folders = if (found.unreadableFolders > 0) {
                        listOf("${count(found.unreadableFolders, "folder")} couldn't be listed")
                    } else {
                        emptyList()
                    }
                    _report.value = BulkReport("Some of the folder wasn't read", folders + unreadable)
                }
            } finally {
                ledger.release(directories)
            }
            process()
        }
    }

    /** A null [choice] is Skip: the taken files are left out, the rest is uploaded. */
    fun resolveFolder(conflict: FolderConflict, choice: ConflictChoice) {
        scope.launch(jobs) {
            mutex.withLock {
                val folder = ledger.folders().firstOrNull { it.id == conflict.folder.id } ?: return@withLock
                val (skipped, kept) = folder.files.partition { choice == null && it.relativePath in conflict.taken }
                val chosen = folder.copy(
                    files = kept,
                    conflict = choice ?: UploadConflict.FAIL,
                    taken = conflict.taken,
                )
                // Recorded before queuing, so a restart goes on with the same answer.
                ledger.update(chosen)
                skipped.forEach { delete(it.localPath) }
                _folderConflicts.value -= conflict
                val outcome = Outcome()
                queueFolder(chosen, outcome)
                finish(outcome)
            }
        }
    }

    fun dismissReport() {
        _report.value = null
    }

    /** Picks up files staged before the process died. */
    fun resume() {
        scope.launch(jobs) { process() }
    }

    /** Applies the user's choice to every conflict in [conflicts]. */
    fun resolve(conflicts: List<NameConflict>, choice: ConflictChoice) {
        scope.launch(jobs) {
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

    /** Stops work in flight and forgets staged files; used by the disconnect wipe. */
    suspend fun clear() {
        ledger.cancel()
        jobs.cancelChildren()
        mutex.withLock {
            withContext(Dispatchers.IO) { ledger.clear() }
            _stagedConflicts.value = emptyList()
            _folderConflicts.value = emptyList()
            _report.value = null
        }
    }

    private suspend fun process() = mutex.withLock {
        val interrupted = ledger.takeInterrupted()
        if (interrupted.isNotEmpty()) {
            interrupted.forEach { File(it).deleteRecursively() }
            _notices.send("Some files weren't copied before the app closed. Pick them again.")
        }

        uploadManager.reload()
        val queuedPaths = uploadManager.uploads.value.mapTo(mutableSetOf()) { it.localPath }
        // Queued just before the process died, but not yet dropped from the ledger.
        ledger.staged().filter { it.localPath in queuedPaths }.forEach(ledger::remove)
        val server = serverUrl() ?: return@withLock
        ledger.staged().filter { it.serverUrl != server }.forEach(::discard)

        val outcome = Outcome()
        val conflicts = mutableListOf<NameConflict.Staged>()
        for ((destination, items) in ledger.staged().groupBy { it.destination }) {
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
            for (item in free) queue(item, UploadConflict.FAIL, outcome)
        }
        _stagedConflicts.value = conflicts
        processFolders(server, outcome)
        finish(outcome)
    }

    private suspend fun processFolders(server: String, outcome: Outcome) {
        val asking = mutableListOf<FolderConflict>()
        for (folder in ledger.folders()) {
            when {
                folder.serverUrl != server -> {
                    ledger.remove(folder)
                    folder.files.forEach { delete(it.localPath) }
                }
                folder.conflict != null -> queueFolder(folder, outcome)
                else -> {
                    val taken = when (val result = folderUploader.existing(folder.destination, folder.files)) {
                        is AppResult.Success -> result.value
                        // Offline: queue with FAIL and ask when the server refuses a name.
                        is AppResult.Failure -> emptySet()
                    }
                    if (taken.isEmpty()) {
                        val chosen = folder.copy(conflict = UploadConflict.FAIL)
                        ledger.update(chosen)
                        queueFolder(chosen, outcome)
                    } else {
                        asking += FolderConflict(folder, taken)
                    }
                }
            }
        }
        _folderConflicts.value = asking
    }

    private suspend fun queueFolder(folder: StagedFolder, outcome: Outcome) {
        val queuedPaths = uploadManager.uploads.value.mapTo(mutableSetOf()) { it.localPath }
        // Some may have been queued, or even uploaded, just before the process died.
        val waiting = folder.files.filter { it.localPath !in queuedPaths && File(it.localPath).exists() }
        val result = folderUploader.enqueue(
            folder.destination,
            waiting,
            folder.emptyFolders,
            folder.conflict ?: UploadConflict.FAIL,
            folder.taken,
        )
        ledger.remove(folder)
        outcome.queued += result.files.count { it.task != null }
        val problems = result.files.filter { it.task == null }.map { "${it.relativePath}: ${it.error}" } +
            result.folders.filter { it.outcome != BulkOutcome.DONE }
                .map { "${it.path}/: ${reason(it.outcome, it.status, it.error)}" }
        if (problems.isNotEmpty()) {
            _report.value = BulkReport(
                title = "Problems uploading ${folder.name}",
                lines = _report.value?.lines.orEmpty() + problems,
                outcomeUnknown = result.folders.any { it.outcome == BulkOutcome.UNKNOWN },
            )
        }
        if (result.folders.isNotEmpty()) onFoldersCreated()
        // No upload will finish to confirm a folder that holds no files.
        if (folder.files.isEmpty() && problems.isEmpty()) _notices.send("Uploaded ${folder.name}")
    }

    private fun delete(localPath: String) {
        val file = File(localPath)
        file.delete()
        file.parentFile?.delete()
    }

    private fun discard(upload: StagedUpload) {
        ledger.remove(upload)
        val file = File(upload.localPath)
        file.delete()
        file.parentFile?.delete()
    }

    private suspend fun resolveStaged(
        conflict: NameConflict.Staged,
        choice: ConflictChoice,
        outcome: Outcome,
    ) {
        if (conflict.upload !in ledger.staged()) return
        if (choice == null) discard(conflict.upload) else queue(conflict.upload, choice, outcome)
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

    private suspend fun queue(item: StagedUpload, conflict: UploadConflict, outcome: Outcome) {
        when (val result = uploadManager.enqueue(item.localPath, item.destination, conflict)) {
            is AppResult.Success -> outcome.queued += 1
            is AppResult.Failure -> outcome.failure = result.error.message()
        }
        ledger.remove(item)
    }

    private suspend fun finish(outcome: Outcome) {
        val queued = outcome.queued
        val failure = outcome.failure
        if (queued > 0) {
            _notices.send(
                when {
                    failure != null -> "Queued $queued file(s); last error: $failure"
                    queued == 1 -> "Queued 1 file"
                    else -> "Queued $queued files"
                },
            )
            uploadManager.start()
            onQueued()
        } else if (failure != null) {
            _notices.send("Upload failed: $failure")
        }
    }

    private class Outcome {
        var queued = 0
        var failure: String? = null
    }
}
