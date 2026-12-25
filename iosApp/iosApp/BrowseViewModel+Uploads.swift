import AVFoundation
import BackgroundTasks
import Combine
import Foundation
import Security
import Shared
import SwiftUI

extension AppViewModel {
    // MARK: - Uploads

    func presentUploadImporter() {
        showingUploadImporter = true
    }

    /// Copies picked documents into the app sandbox and queues them for the current
    /// browse directory. Files whose name is already taken wait for the user's choice.
    func enqueueUploads(_ urls: [URL]) {
        guard !urls.isEmpty else { return }
        // Capture the current browse directory once for the whole batch.
        let targetDirectory = container.browseStateHolder.state.value.path

        Task { @MainActor in
            var copies: [URL] = []
            var lastFailure: String?
            for url in urls {
                do {
                    copies.append(try await copyToUploadSandbox(url))
                } catch {
                    lastFailure = error.localizedDescription
                }
            }

            // Empty when the server cannot be asked (offline): everything is queued with
            // `.fail`, and a refused name is asked about once the upload runs.
            var taken: Set<String> = []
            if !copies.isEmpty,
               let result = try? await container.uploadManager.existingNames(
                   destination: targetDirectory,
                   filenames: copies.map { $0.lastPathComponent }
               ),
               let success = result as? AppResultSuccess<AnyObject>,
               let names = success.value as? Set<String> {
                taken = names
            }

            var queued = 0
            // Also catches two picked files sharing one name.
            var claimed: Set<String> = []
            var conflicts: [UploadConflictItem] = []
            for localURL in copies {
                let name = localURL.lastPathComponent
                if taken.contains(name) || claimed.contains(name) {
                    conflicts.append(UploadConflictItem(
                        id: localURL.path,
                        filename: name,
                        destination: targetDirectory,
                        source: .picked(localURL)
                    ))
                    continue
                }
                claimed.insert(name)
                if let failure = await queueUpload(localURL, destination: targetDirectory, conflict: .fail) {
                    lastFailure = failure
                } else {
                    queued += 1
                }
            }

            finishQueuing(queued: queued, lastFailure: lastFailure)
            uploadConflicts.append(contentsOf: conflicts)
        }
    }

    /// Applies the user's choice to the first waiting conflict, or to all of them.
    /// A nil `conflict` means Skip.
    func resolveUploadConflicts(_ conflict: UploadConflict?, applyToAll: Bool) {
        let count = applyToAll ? uploadConflicts.count : min(1, uploadConflicts.count)
        guard count > 0 else { return }
        let items = Array(uploadConflicts.prefix(count))
        uploadConflicts.removeFirst(count)

        Task { @MainActor in
            var queued = 0
            var resolved = false
            var lastFailure: String?
            for item in items {
                switch item.source {
                case .picked(let localURL):
                    guard let conflict else {
                        discardUploadCopy(localURL)
                        continue
                    }
                    if let failure = await queueUpload(localURL, destination: item.destination, conflict: conflict) {
                        lastFailure = failure
                    } else {
                        queued += 1
                    }
                case .failed(let taskId):
                    do {
                        if let conflict {
                            try await container.uploadManager.resolveConflict(id: taskId, conflict: conflict)
                            resolved = true
                        } else {
                            try await container.uploadManager.remove(id: taskId)
                        }
                    } catch {
                        lastFailure = error.localizedDescription
                    }
                }
            }

            finishQueuing(queued: queued, lastFailure: lastFailure)
            if resolved {
                container.uploadManager.start()
                UploadScheduler.shared.schedule()
            }
        }
    }

    /// Closes the prompt without deciding: unqueued files are dropped, and refused
    /// uploads stay in Transfers.
    func cancelUploadConflicts() {
        for item in uploadConflicts {
            if case .picked(let localURL) = item.source {
                discardUploadCopy(localURL)
            }
        }
        uploadConflicts = []
    }

    /// Re-opens the prompt for a refused upload (Transfers).
    func askAboutUploadConflict(_ task: UploadTask) {
        guard !uploadConflicts.contains(where: { $0.id == task.id }) else { return }
        askedUploadConflictIds.insert(task.id)
        uploadConflicts.append(UploadConflictItem(
            id: task.id,
            filename: task.filename,
            destination: task.destination,
            source: .failed(taskId: task.id)
        ))
    }

    /// Asks once about each newly refused upload and drops prompts that no longer apply.
    func syncUploadConflicts(_ tasks: [UploadTask]) {
        let refused = tasks.filter { $0.isNameConflict }
        let refusedIds = Set(refused.map { $0.id })
        uploadConflicts.removeAll { item in
            if case .failed(let taskId) = item.source {
                return !refusedIds.contains(taskId)
            }
            return false
        }
        askedUploadConflictIds.formIntersection(refusedIds)
        for task in refused where !askedUploadConflictIds.contains(task.id) {
            askAboutUploadConflict(task)
        }
    }

    /// Queues one sandboxed file; returns the failure message, or nil on success.
    private func queueUpload(_ localURL: URL, destination: String, conflict: UploadConflict) async -> String? {
        do {
            let result = try await container.uploadManager.enqueue(
                localPath: localURL.path,
                destination: destination,
                conflict: conflict
            )
            if let task = uploadTaskValue(result) {
                // A pending upload of the same file was reused, so this copy is not needed.
                if task.localPath != localURL.path {
                    discardUploadCopy(localURL)
                }
                return nil
            }
            discardUploadCopy(localURL)
            return failureMessage(result) ?? "Unknown error"
        } catch {
            return error.localizedDescription
        }
    }

    private func finishQueuing(queued: Int, lastFailure: String?) {
        if queued > 0 {
            if let lastFailure {
                notice = "Queued \(queued) file(s); last error: \(lastFailure)"
            } else {
                notice = queued == 1 ? "Queued 1 file" : "Queued \(queued) files"
            }
            container.uploadManager.start()
            UploadScheduler.shared.schedule()
        } else if let lastFailure {
            notice = "Upload failed: \(lastFailure)"
        }
    }

    /// Removes the per-upload sandbox folder holding `localURL`.
    private func discardUploadCopy(_ localURL: URL) {
        try? FileManager.default.removeItem(at: localURL.deletingLastPathComponent())
    }

    /// Copies a security-scoped picker URL into Application Support and returns the
    /// sandboxed file URL. The copy runs off the main actor so large files do not jank UI.
    private func copyToUploadSandbox(_ source: URL) async throws -> URL {
        try await Task.detached(priority: .userInitiated) {
            let fileManager = FileManager.default
            let base = try uploadSandboxDirectory()
            let scoped = source.startAccessingSecurityScopedResource()
            defer {
                if scoped { source.stopAccessingSecurityScopedResource() }
            }

            let name = source.lastPathComponent.isEmpty ? "upload.bin" : source.lastPathComponent
            let folder = base.appendingPathComponent(UUID().uuidString, isDirectory: true)
            try fileManager.createDirectory(at: folder, withIntermediateDirectories: true)
            let target = folder.appendingPathComponent(name)
            do {
                try fileManager.copyItem(at: source, to: target)
                return target
            } catch {
                try? fileManager.removeItem(at: folder)
                throw error
            }
        }.value
    }

    func retryUpload(id: String) {
        Task { @MainActor in
            try? await container.uploadManager.retry(id: id)
            container.uploadManager.start()
            UploadScheduler.shared.schedule()
        }
    }

    func removeUpload(id: String) {
        Task { @MainActor in
            try? await container.uploadManager.remove(id: id)
        }
    }
}
