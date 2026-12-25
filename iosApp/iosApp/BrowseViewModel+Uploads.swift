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
        uploadImporterPicksFolder = false
        showingUploadImporter = true
    }

    func presentFolderImporter() {
        uploadImporterPicksFolder = true
        showingUploadImporter = true
    }

    /// Stages a picked folder in the app sandbox and queues it, keeping its structure and empty
    /// folders, for the current browse directory. Taken names wait for the user's choice.
    func enqueueFolderUpload(_ folder: URL) {
        guard bulkBusy == nil else {
            notice = "Wait for the current operation to finish"
            return
        }
        let destination = container.browseStateHolder.state.value.path
        let epoch = bulkEpoch
        bulkBusy = "Preparing “\(folder.lastPathComponent)”…"

        Task { @MainActor in
            let staged = await Task.detached(priority: .userInitiated) {
                stageFolder(folder)
            }.value
            guard epoch == bulkEpoch else {
                staged.files.forEach { discardUploadCopy($0.url) }
                return
            }

            var failures = staged.failures
            var unknown = false
            var queued = 0
            var conflicts: [UploadConflictItem] = []
            do {
                let all = staged.files.map { LocalUpload(localPath: $0.url.path, relativePath: $0.relativePath) }
                // Empty when the server cannot be asked: refused names are asked about later.
                var taken: Set<String> = []
                if !all.isEmpty,
                   let result = try? await container.folderUploader.existing(destination: destination, files: all),
                   let success = result as? AppResultSuccess<AnyObject>,
                   let names = success.value as? Set<String> {
                    taken = names
                }
                guard epoch == bulkEpoch else {
                    staged.files.forEach { discardUploadCopy($0.url) }
                    return
                }

                for file in staged.files where taken.contains(file.relativePath) {
                    let parent = (file.relativePath as NSString).deletingLastPathComponent
                    conflicts.append(UploadConflictItem(
                        id: file.url.path,
                        filename: file.url.lastPathComponent,
                        destination: [destination, parent].filter { !$0.isEmpty }.joined(separator: "/"),
                        source: .picked(file.url)
                    ))
                }

                let result = try await container.folderUploader.enqueue(
                    destination: destination,
                    files: all.filter { !taken.contains($0.relativePath) },
                    emptyFolders: staged.folders,
                    conflict: .fail
                )
                for folderResult in result.folders where folderResult.outcome != .done {
                    let detail: String
                    if folderResult.outcome == .unknown {
                        unknown = true
                        detail = "No answer; the folder may have been created"
                    } else if folderResult.outcome == .notSent {
                        detail = "Folder not created: not sent"
                    } else {
                        detail = folderResult.error ?? "Folder not created"
                    }
                    failures.append(BulkReport.Line(name: folderResult.path, detail: detail))
                }
                let urls = Dictionary(
                    staged.files.map { ($0.relativePath, $0.url) },
                    uniquingKeysWith: { first, _ in first }
                )
                for file in result.files {
                    if file.task != nil {
                        queued += 1
                        if let url = urls[file.relativePath] { releaseStaged(url) }
                    } else {
                        failures.append(BulkReport.Line(name: file.relativePath, detail: file.error ?? "Not queued"))
                        if let url = urls[file.relativePath] { discardUploadCopy(url) }
                    }
                }
            } catch {
                failures.append(BulkReport.Line(name: folder.lastPathComponent, detail: error.localizedDescription))
                unknown = true
                // Files may have been queued before the failure; those copies stay. If the queue
                // cannot be read, every copy stays rather than risk deleting a queued one.
                if (try? await container.uploadManager.reload()) != nil {
                    var pending: Set<String> = []
                    for await tasks in container.uploadManager.uploads {
                        pending = Set(tasks.map { $0.localPath })
                        break
                    }
                    let conflicted = Set(conflicts.map { $0.id })
                    for file in staged.files where !conflicted.contains(file.url.path) {
                        if pending.contains(file.url.path) {
                            queued += 1
                            releaseStaged(file.url)
                        } else {
                            discardUploadCopy(file.url)
                        }
                    }
                }
            }
            guard epoch == bulkEpoch else { return }

            bulkBusy = nil
            finishQueuing(queued: queued, lastFailure: nil)
            uploadConflicts.append(contentsOf: conflicts)
            if !failures.isEmpty {
                bulkReport = BulkReport(
                    title: "Folder upload problems",
                    message: unknown ? BulkReport.unknownMessage : "",
                    lines: failures
                )
            }
            container.browseStateHolder.onFilesChanged()
        }
    }

    /// Copies picked documents into the app sandbox and queues them for the current
    /// browse directory. Files whose name is already taken wait for the user's choice.
    func enqueueUploads(_ urls: [URL]) {
        guard !urls.isEmpty else { return }
        // Capture the current browse directory once for the whole batch.
        let targetDirectory = container.browseStateHolder.state.value.path
        // Goes up when local data is wiped; these files then belong to the previous user.
        let wipes = container.uploadManager.wipeCount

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

            guard wipes == container.uploadManager.wipeCount else {
                copies.forEach { discardUploadCopy($0) }
                return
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
        let wipes = container.uploadManager.wipeCount

        Task { @MainActor in
            var queued = 0
            var resolved = false
            var lastFailure: String?
            for item in items {
                guard wipes == container.uploadManager.wipeCount else { return }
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
                } else {
                    releaseStaged(localURL)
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
        releaseStaged(localURL)
        try? FileManager.default.removeItem(at: localURL.deletingLastPathComponent())
    }

    /// Ends Clear cache protection once a copy is queued (the queue protects it) or dropped.
    private func releaseStaged(_ localURL: URL) {
        StagingRegistry.shared.remove(localURL.deletingLastPathComponent().path)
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
            StagingRegistry.shared.insert(folder.path)
            do {
                try fileManager.copyItem(at: source, to: target)
                return target
            } catch {
                StagingRegistry.shared.remove(folder.path)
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

private struct StagedFolder {
    var files: [(url: URL, relativePath: String)] = []
    /// Every directory, relative to the destination; `FolderUploader` creates the ones needed.
    var folders: [String] = []
    var failures: [BulkReport.Line] = []
}

/// Copies a security-scoped folder into the upload sandbox. Each file gets its own directory,
/// like a single pick, so finishing or skipping one never removes another.
private func stageFolder(_ root: URL) -> StagedFolder {
    let fileManager = FileManager.default
    var staged = StagedFolder()
    let scoped = root.startAccessingSecurityScopedResource()
    defer {
        if scoped { root.stopAccessingSecurityScopedResource() }
    }

    let rootName = root.lastPathComponent
    let keys: [URLResourceKey] = [.isDirectoryKey, .isRegularFileKey]
    guard let base = try? uploadSandboxDirectory(),
          let enumerator = fileManager.enumerator(
              at: root,
              includingPropertiesForKeys: keys,
              options: [.producesRelativePathURLs],
              errorHandler: { url, error in
                  staged.failures.append(BulkReport.Line(name: url.lastPathComponent, detail: error.localizedDescription))
                  return true
              }
          ) else {
        staged.failures.append(BulkReport.Line(name: rootName, detail: "The folder could not be read"))
        return staged
    }
    staged.folders.append(rootName)

    for case let item as URL in enumerator {
        var source = item
        var relative = item.relativePath
        var name = item.lastPathComponent
        if name == ".DS_Store" { continue }
        // An iCloud file that is not downloaded is listed as a hidden `.name.icloud` placeholder.
        let placeholder = name.hasPrefix(".") && name.hasSuffix(".icloud")
        if placeholder {
            name = String(name.dropFirst().dropLast(".icloud".count))
            source = item.deletingLastPathComponent().appendingPathComponent(name)
            let parent = (relative as NSString).deletingLastPathComponent
            relative = (parent as NSString).appendingPathComponent(name)
        }
        let relativePath = "\(rootName)/\(relative)"
        let values = try? item.resourceValues(forKeys: Set(keys))
        if values?.isDirectory == true {
            staged.folders.append(relativePath)
            continue
        }
        guard placeholder || values?.isRegularFile == true else {
            staged.failures.append(BulkReport.Line(name: relativePath, detail: "Not a regular file"))
            continue
        }

        let holder = base.appendingPathComponent(UUID().uuidString, isDirectory: true)
        let target = holder.appendingPathComponent(name)
        StagingRegistry.shared.insert(holder.path)
        var coordinationError: NSError?
        var copyError: Error?
        do {
            try fileManager.createDirectory(at: holder, withIntermediateDirectories: true)
            // Coordinated so that a file provider downloads the file first.
            NSFileCoordinator().coordinate(readingItemAt: source, options: [], error: &coordinationError) { readable in
                do {
                    try fileManager.copyItem(at: readable, to: target)
                } catch {
                    copyError = error
                }
            }
        } catch {
            copyError = error
        }
        if let failure = copyError ?? coordinationError {
            StagingRegistry.shared.remove(holder.path)
            try? fileManager.removeItem(at: holder)
            staged.failures.append(BulkReport.Line(name: relativePath, detail: failure.localizedDescription))
        } else {
            staged.files.append((url: target, relativePath: relativePath))
        }
    }
    return staged
}
