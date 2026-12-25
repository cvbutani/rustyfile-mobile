import AVFoundation
import BackgroundTasks
import Combine
import Foundation
import Security
import Shared
import SwiftUI

extension AppViewModel {
    // MARK: - File actions

    func requestNewFolder() {
        namePromptText = ""
        namePrompt = BrowseNamePrompt(
            kind: .newFolder,
            title: "New folder",
            fieldLabel: "Folder name",
            confirmTitle: "Create folder"
        )
    }

    func requestRename(path: String, name: String) {
        namePromptText = name
        namePrompt = BrowseNamePrompt(
            kind: .rename(path: path),
            title: "Rename",
            fieldLabel: "New name",
            confirmTitle: "Rename"
        )
    }

    func cancelNamePrompt() {
        namePrompt = nil
        namePromptText = ""
    }

    /// Inline validation for the New folder / Rename alert (blank, `/`, duplicates, unchanged).
    /// `nil` means the value can be confirmed.
    var namePromptValidationError: String? {
        guard let prompt = namePrompt else { return nil }
        let trimmed = namePromptText.trimmingCharacters(in: .whitespacesAndNewlines)
        switch prompt.kind {
        case .newFolder:
            if trimmed.isEmpty { return "Enter a folder name." }
            if trimmed.contains("/") { return "Folder names cannot contain /." }
            if browseState.items.contains(where: { $0.name.lowercased() == trimmed.lowercased() }) {
                return "A file or folder with that name already exists here."
            }
            return nil
        case .rename(let path):
            if trimmed.isEmpty { return "Enter a new name." }
            if trimmed.contains("/") { return "Names cannot contain /." }
            let clash = browseState.items.first(where: { $0.name.lowercased() == trimmed.lowercased() })
            if let clash, clash.path != path {
                return "A file or folder with that name already exists here."
            }
            let currentName = path.split(separator: "/").last.map(String.init) ?? path
            if trimmed == currentName { return "Enter a different name." }
            return nil
        }
    }

    var isNamePromptValid: Bool {
        namePrompt != nil && namePromptValidationError == nil
    }

    /// Alert message: the inline validation error when present, otherwise context copy.
    var namePromptMessage: String {
        guard let prompt = namePrompt else { return "" }
        if let error = namePromptValidationError {
            return error
        }
        switch prompt.kind {
        case .newFolder:
            let location = browseState.path.isEmpty ? "Root" : "/\(browseState.path)"
            return "Creates a folder inside \(location)."
        case .rename(let path):
            return "Currently at \(path)."
        }
    }

    func confirmNamePrompt() {
        guard isNamePromptValid, let prompt = namePrompt else { return }
        let trimmed = namePromptText.trimmingCharacters(in: .whitespacesAndNewlines)
        namePrompt = nil
        namePromptText = ""
        switch prompt.kind {
        case .newFolder:
            container.browseStateHolder.createDirectory(name: trimmed)
        case .rename(let path):
            let parent: String
            if let slash = path.lastIndex(of: "/") {
                parent = String(path[..<slash])
            } else {
                parent = ""
            }
            let destination = parent.isEmpty ? trimmed : "\(parent)/\(trimmed)"
            if destination != path {
                container.browseStateHolder.rename(path: path, destination: destination)
            }
        }
    }

    func requestDelete(path: String) {
        deletePrompt = BrowseDeletePrompt(path: path)
    }

    func confirmDeletePrompt(_ prompt: BrowseDeletePrompt) {
        deletePrompt = nil
        container.browseStateHolder.delete(path: prompt.path)
    }

    func cancelDeletePrompt() {
        deletePrompt = nil
    }

    func extractArchive(path: String) {
        container.browseStateHolder.extractArchive(path: path)
    }

    func downloadArchive(path: String, name: String) {
        guard let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else {
            notice = "Archive download failed: Documents directory is unavailable"
            return
        }
        let fallback = path.split(separator: "/").last.map(String.init) ?? "archive"
        let baseName = safeFileName(name: name.isEmpty ? fallback : name, fallback: "archive")
        let archiveName = baseName.lowercased().hasSuffix(".zip") ? baseName : "\(baseName).zip"
        let target = documents.appendingPathComponent(archiveName).path
        notice = "Downloading \(archiveName)…"

        Task { @MainActor in
            _ = try? await container.downloadManager.enqueue(
                serverPath: path,
                targetPath: target,
                filename: archiveName,
                destinationLabel: "Documents",
                totalBytes: Int64(0),
                archive: true,
                ephemeral: false,
                preview: false
            )
            container.downloadManager.start()
        }
    }
}
