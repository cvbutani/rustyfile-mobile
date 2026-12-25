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

    /// Copies picked documents into the app sandbox, queues them for the current
    /// browse directory, starts processing, and submits the background continuation task.
    func enqueueUploads(_ urls: [URL]) {
        guard !urls.isEmpty else { return }
        // Capture the current browse directory once for the whole batch.
        let targetDirectory = container.browseStateHolder.state.value.path

        Task { @MainActor in
            var queued = 0
            var lastFailure: String?
            for url in urls {
                do {
                    let localURL = try await copyToUploadSandbox(url)
                    let result = try await container.uploadManager.enqueue(
                        localPath: localURL.path,
                        destination: targetDirectory
                    )
                    if uploadTaskValue(result) != nil {
                        queued += 1
                    } else {
                        lastFailure = failureMessage(result) ?? "Unknown error"
                        try? FileManager.default.removeItem(at: localURL.deletingLastPathComponent())
                    }
                } catch {
                    lastFailure = error.localizedDescription
                }
            }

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
