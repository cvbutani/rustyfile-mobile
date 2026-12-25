import AVFoundation
import BackgroundTasks
import Combine
import Foundation
import Security
import Shared
import SwiftUI

extension AppViewModel {
    // MARK: - Library

    func refreshLibrary() {
        container.libraryStateHolder.refresh()
    }

    func refreshActivity() {
        container.activityStateHolder.refresh()
    }

    func loadOlderActivity() {
        container.activityStateHolder.loadOlder()
    }

    // MARK: - Tags and comments

    func refreshTags() {
        container.annotationsStateHolder.refresh()
    }

    func setTagFilter(_ id: Int64?) {
        container.annotationsStateHolder.setFilter(tagId: id.map { KotlinLong(value: $0) })
    }

    func openDetails(path: String) {
        container.annotationsStateHolder.open(path: path)
    }

    func closeDetails() {
        container.annotationsStateHolder.close()
    }

    func setTagged(_ id: Int64, on: Bool) {
        container.annotationsStateHolder.setTagged(tagId: id, on: on)
    }

    func createTag(name: String, color: String) {
        container.annotationsStateHolder.createTag(name: name, color: color)
    }

    func saveComment(id: Int64?, body: String) {
        if let id {
            container.annotationsStateHolder.editComment(id: id, body: body)
        } else {
            container.annotationsStateHolder.addComment(body: body)
        }
    }

    func deleteComment(_ id: Int64) {
        container.annotationsStateHolder.deleteComment(id: id)
    }

    func refreshShares() {
        container.shareStateHolder.refresh()
    }

    func requestShare(path: String, name: String) {
        container.shareStateHolder.dismissCreate()
        shareRequest = ShareRequest(path: path, name: name)
    }

    func createShare(path: String, password: String, expiresInHours: Int32, downloadLimit: String) {
        container.shareStateHolder.create(
            path: path,
            password: password,
            expiresInHours: expiresInHours,
            downloadLimit: downloadLimit
        )
    }

    func revokeShare(id: Int64) {
        container.shareStateHolder.revoke(id: id)
    }

    func toggleFavorite(path: String, announce: Bool = false) {
        let wasFavourite = libraryState.favorites.contains(path)
        container.libraryStateHolder.toggleFavorite(path: path)
        FoundryHaptics.light()
        if announce {
            let name = foundryBasename(path)
            notice = wasFavourite ? "Removed \(name) from favourites" : "Added \(name) to favourites"
        }
    }

    func loadVersions(path: String) {
        container.libraryStateHolder.loadVersions(path: path)
    }

    /// "Version history" from the file actions sheet: switches to Library → Versions
    /// with the path filled in and loaded.
    func openVersionHistory(path: String) {
        pendingTrashRestore = nil
        libraryPrompt = nil
        versionsLookupPath = path
        librarySection = .versions
        selectedTab = .library
        container.libraryStateHolder.loadVersions(path: path)
    }

    /// Loads versions for the path currently typed in the Versions lookup field.
    func loadVersionsFromLookup() {
        let trimmed = versionsLookupPath.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        container.libraryStateHolder.loadVersions(path: trimmed)
    }

    /// Opens a favourite/recent path from Library: the current listing is checked first, then
    /// the parent directory is loaded and the item is opened using its real type
    /// (folder navigates in; text/image/video/audio open their viewer; other files download).
    func openFromLibrary(path: String) {
        container.browseStateHolder.clearSearch()
        let normalizedTarget = foundryNormalizedPath(path)
        if let entry = browseState.items.first(where: { foundryNormalizedPath($0.path) == normalizedTarget }) {
            pendingLibraryOpen = nil
            performPrimaryAction(on: FileActionTarget(entry: entry))
            selectedTab = .files
            return
        }
        pendingLibraryOpen = path
        selectedTab = .files
        container.browseStateHolder.open(path: foundryNormalizedPath(foundryParentPath(path)))
    }

    func handlePendingLibraryOpen(_ state: BrowseUiState) {
        guard let target = pendingLibraryOpen, !state.loading else { return }
        let parent = foundryNormalizedPath(foundryParentPath(target))
        guard foundryNormalizedPath(state.path) == parent else { return }
        pendingLibraryOpen = nil
        if state.error != nil { return }
        let normalizedTarget = foundryNormalizedPath(target)
        if let entry = state.items.first(where: { foundryNormalizedPath($0.path) == normalizedTarget }) {
            performPrimaryAction(on: FileActionTarget(entry: entry))
        } else {
            notice = "Couldn't find \(target)"
        }
    }

    /// Starts a trash restore without renaming. If the shared state holder publishes a
    /// failure, `observeLibraryState` offers the rename fallback.
    func restoreTrash(id: Int64, originalPath: String) {
        libraryPrompt = nil
        pendingTrashRestore = PendingTrashRestore(
            id: id,
            originalPath: originalPath,
            baselineError: libraryState.error,
            prompted: false
        )
        container.libraryStateHolder.restoreTrash(id: id, rename: false)
    }

    func requestPurgeTrash(id: Int64, originalPath: String) {
        libraryPrompt = LibraryPrompt(
            title: "Delete forever?",
            message: "“\(originalPath)” will be permanently deleted. This cannot be undone.",
            confirmTitle: "Delete forever",
            confirmIsDestructive: true,
            action: .purgeTrash(trashId: id, name: foundryBasename(originalPath))
        )
    }

    func requestRestoreVersion(id: Int64, version: Int64, path: String) {
        libraryPrompt = LibraryPrompt(
            title: "Restore this version?",
            message: "“\(path)” will be replaced by version v\(version). The current copy stays in history.",
            confirmTitle: "Restore",
            confirmIsDestructive: false,
            action: .restoreVersion(versionId: id, version: version)
        )
    }

    func confirmLibraryPrompt(_ prompt: LibraryPrompt) {
        libraryPrompt = nil
        switch prompt.action {
        case .restoreTrashRenamed(let trashId):
            if var pending = pendingTrashRestore, pending.id == trashId {
                pending.prompted = true
                pending.baselineError = libraryState.error
                pendingTrashRestore = pending
            }
            container.libraryStateHolder.restoreTrash(id: trashId, rename: true)
        case .purgeTrash(let trashId, let name):
            container.libraryStateHolder.purgeTrash(id: trashId)
            notice = "Deleted \(name) forever"
        case .restoreVersion(let versionId, let version):
            container.libraryStateHolder.restoreVersion(id: versionId)
            notice = "Restored version v\(version)"
        }
    }

    func cancelLibraryPrompt() {
        libraryPrompt = nil
        pendingTrashRestore = nil
        if libraryState.error != nil {
            // LibraryStateHolder does not have a clearError intent; refresh resets `error`
            // so the next failed restore publishes a fresh state update.
            container.libraryStateHolder.refresh()
        }
    }

    /// LibraryUiState carries only a human-readable error string (no error code), so
    /// any failed restore is treated as a possible path conflict and offers a rename.
    func handlePendingTrashRestore(_ state: LibraryUiState) {
        guard var pending = pendingTrashRestore else { return }
        let stillInTrash = state.trash.contains { entry in entry.id == pending.id }
        if !stillInTrash {
            // Restored successfully (the trash list refreshed without this entry).
            pendingTrashRestore = nil
            notice = "Restored \(foundryBasename(pending.originalPath))"
            if state.error != nil {
                // Clear the stale error left by the earlier conflict response.
                container.libraryStateHolder.refresh()
            }
            return
        }
        guard !pending.prompted, !state.loading, let error = state.error, error != pending.baselineError else {
            return
        }
        pending.prompted = true
        pendingTrashRestore = pending
        libraryPrompt = LibraryPrompt(
            title: "Restore conflict",
            message: "Restoring “\(pending.originalPath)” failed: \(error)\n\nRestore it with a new name instead?",
            confirmTitle: "Restore with new name",
            confirmIsDestructive: false,
            action: .restoreTrashRenamed(trashId: pending.id)
        )
    }
}
