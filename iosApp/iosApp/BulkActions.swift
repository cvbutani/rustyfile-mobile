import Foundation
import Shared
import SwiftUI

/// What a finished bulk operation could not do, shown item by item.
struct BulkReport: Identifiable {
    struct Line: Identifiable {
        let id = UUID()
        let name: String
        let detail: String
    }

    /// The refused-because-taken items of a copy or move, offered again with another policy.
    struct Retry {
        let paths: [String]
        let destination: String
        let isCopy: Bool
    }

    let id = UUID()
    let title: String
    var message: String
    let lines: [Line]
    var retry: Retry? = nil

    static let unknownMessage =
        "The server may still be working. Check the result before trying again; nothing is retried automatically."
}

extension AppViewModel {
    // MARK: - Selection

    func startSelecting() {
        selectedPaths = []
    }

    func stopSelecting() {
        selectedPaths = nil
    }

    func toggleSelection(_ path: String) {
        guard var selection = selectedPaths else { return }
        if selection.remove(path) == nil { selection.insert(path) }
        selectedPaths = selection
    }

    /// The selected entries of the folder on screen.
    var selectedEntries: [FileEntryDto] {
        guard let selection = selectedPaths else { return [] }
        return browseState.visibleItems.filter { selection.contains($0.path) }
    }

    func toggleTrashSelection(_ id: Int64) {
        guard var selection = selectedTrashIds else { return }
        if selection.remove(id) == nil { selection.insert(id) }
        selectedTrashIds = selection
    }

    var selectedTrashEntries: [TrashEntryDto] {
        guard let selection = selectedTrashIds else { return [] }
        return libraryState.trash.filter { selection.contains($0.id) }
    }

    /// Drops every bulk selection, prompt and report; results still in flight are ignored.
    func resetBulkState() {
        bulkEpoch += 1
        selectedPaths = nil
        selectedTrashIds = nil
        trashItemsPrompt = nil
        restorePrompt = nil
        emptyTrashPrompt = nil
        bulkReport = nil
        bulkBusy = nil
    }

    // MARK: - Copy, move, duplicate, delete

    func requestBulkTransfer(isCopy: Bool) {
        let entries = selectedEntries
        guard !entries.isEmpty, bulkBusy == nil else { return }
        moveRequest = MoveRequest(entries: entries, isCopy: isCopy, isBulk: true)
    }

    /// Copies the selection next to itself under numbered names.
    func duplicateSelection() {
        let paths = selectedEntries.map { $0.path }
        guard !paths.isEmpty else { return }
        transferItems(paths, to: browseState.path, isCopy: true, conflict: .rename)
    }

    /// `paths` and `destination` are fixed by the caller when the user confirms.
    func transferItems(_ paths: [String], to destination: String, isCopy: Bool, conflict: BulkConflict) {
        guard bulkBusy == nil else { return }
        let verb = isCopy ? "copy" : "move"
        runBulk(isCopy ? "Copying \(itemCount(paths.count))…" : "Moving \(itemCount(paths.count))…") {
            let result = try await self.container.bulkOperations.copyOrMove(
                paths: paths,
                destination: destination,
                conflict: conflict,
                isCopy: isCopy
            )
            return {
                var report = self.pathReport(result, title: "Couldn't \(verb) everything")
                if report == nil {
                    self.notice = "\(isCopy ? "Copied" : "Moved") \(self.itemCount(paths.count))"
                } else if !result.outcomeUnknown {
                    let taken = result.items
                        .filter { $0.status?.intValue == 409 }
                        .map { $0.path }
                    if !taken.isEmpty, conflict == .fail {
                        report?.retry = BulkReport.Retry(paths: taken, destination: destination, isCopy: isCopy)
                    }
                }
                self.bulkReport = report
            }
        }
    }

    func requestTrashSelection() {
        let paths = selectedEntries.map { $0.path }
        guard !paths.isEmpty, bulkBusy == nil else { return }
        trashItemsPrompt = paths
    }

    func trashItems(_ paths: [String]) {
        trashItemsPrompt = nil
        guard bulkBusy == nil else { return }
        runBulk("Moving \(itemCount(paths.count)) to trash…") {
            let result = try await self.container.bulkOperations.deleteItems(paths: paths, permanent: false)
            return { self.bulkReport = self.pathReport(result, title: "Couldn't move everything to trash") }
        }
    }

    // MARK: - Trash

    func restoreItems(_ entries: [TrashEntryDto], rename: Bool) {
        restorePrompt = nil
        guard !entries.isEmpty, bulkBusy == nil else { return }
        pendingTrashRestore = nil
        let ids = entries.map { KotlinLong(longLong: $0.id) }
        let names = Dictionary(entries.map { ($0.id, $0.originalPath) }, uniquingKeysWith: { first, _ in first })
        runBulk("Restoring \(itemCount(entries.count))…") {
            let result = try await self.container.bulkOperations.restoreItems(ids: ids, rename: rename)
            return {
                let report = self.trashReport(result, names: names, title: "Couldn't restore everything")
                if report == nil { self.notice = "Restored \(self.itemCount(entries.count))" }
                self.bulkReport = report
            }
        }
    }

    func emptyTrash() {
        emptyTrashPrompt = nil
        guard bulkBusy == nil else { return }
        pendingTrashRestore = nil
        let names = Dictionary(
            libraryState.trash.map { ($0.id, $0.originalPath) },
            uniquingKeysWith: { first, _ in first }
        )
        runBulk("Emptying trash…") {
            let result = try await self.container.bulkOperations.emptyTrash()
            return {
                let report = self.trashReport(result, names: names, title: "Couldn't empty the trash")
                if report == nil { self.notice = "Trash emptied" }
                self.bulkReport = report
            }
        }
    }

    // MARK: - Helpers

    func itemCount(_ count: Int) -> String {
        count == 1 ? "1 item" : "\(count) items"
    }

    /// Runs one operation at a time; `operation` returns how to present its result.
    private func runBulk(_ label: String, _ operation: @escaping @MainActor () async throws -> (() -> Void)) {
        bulkBusy = label
        selectedPaths = nil
        selectedTrashIds = nil
        let epoch = bulkEpoch
        Task { @MainActor in
            do {
                let present = try await operation()
                guard epoch == bulkEpoch else { return }
                present()
            } catch {
                guard epoch == bulkEpoch else { return }
                // The request may have left the device, so the outcome is not known.
                bulkReport = BulkReport(
                    title: "No answer",
                    message: "\(error.localizedDescription)\n\(BulkReport.unknownMessage)",
                    lines: []
                )
            }
            bulkBusy = nil
            container.browseStateHolder.onFilesChanged()
            refreshLibrary()
        }
    }

    private func pathReport(_ result: PathBulkResult, title: String) -> BulkReport? {
        let lines = result.items.filter { $0.outcome != .done }.map {
            BulkReport.Line(name: $0.path, detail: outcomeDetail($0.outcome, error: $0.error))
        }
        return report(title: title, lines: lines, error: result.error, unknown: result.outcomeUnknown)
    }

    private func trashReport(_ result: TrashBulkResult, names: [Int64: String], title: String) -> BulkReport? {
        let lines = result.items.filter { $0.outcome != .done }.map {
            BulkReport.Line(
                name: names[$0.id] ?? $0.path ?? "Item \($0.id)",
                detail: outcomeDetail($0.outcome, error: $0.error)
            )
        }
        return report(title: title, lines: lines, error: result.error, unknown: result.outcomeUnknown)
    }

    private func report(title: String, lines: [BulkReport.Line], error: String?, unknown: Bool) -> BulkReport? {
        guard !lines.isEmpty || error != nil || unknown else { return nil }
        let message = [error, unknown ? BulkReport.unknownMessage : nil]
            .compactMap { $0 }
            .joined(separator: "\n")
        return BulkReport(title: title, message: message, lines: lines)
    }

    private func outcomeDetail(_ outcome: BulkOutcome, error: String?) -> String {
        if outcome == .unknown { return "No answer; it may have been done" }
        if outcome == .notSent { return "Not sent" }
        return error ?? "Failed"
    }
}

private extension BulkOperations {
    func copyOrMove(
        paths: [String],
        destination: String,
        conflict: BulkConflict,
        isCopy: Bool
    ) async throws -> PathBulkResult {
        if isCopy {
            return try await doCopyItems(paths: paths, destination: destination, conflict: conflict)
        }
        return try await moveItems(paths: paths, destination: destination, conflict: conflict)
    }
}
