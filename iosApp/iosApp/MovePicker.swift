import Foundation
import Shared
import SwiftUI

/// The items waiting for a destination folder.
struct MoveRequest: Identifiable {
    let id = UUID()
    let entries: [FileEntryDto]
    var isCopy = false
    /// Bulk requests run through `BulkOperations` after the picker closes.
    var isBulk = false
}

/// Folder picker for "Move to…" and "Copy to…", including the single-move name-conflict choice.
struct MovePickerSheet: View {
    @ObservedObject var viewModel: AppViewModel
    let request: MoveRequest

    @State private var folder = ""
    @State private var folders: [FileEntryDto] = []
    @State private var loading = true
    @State private var moving = false
    @State private var loadError: String?
    @State private var moveError: String?
    @State private var conflict: MoveResultConflict?
    /// Folder the conflict was reported for; the resolution must target this one.
    @State private var conflictFolder = ""
    @State private var reloadToken = 0

    private var mover: FileMover { viewModel.container.fileMover }

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    Text(folder.isEmpty ? "ROOT" : "/\(folder)")
                        .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .truncationMode(.head)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 10)
                    if let moveError {
                        FoundryBanner(tone: .error, title: "Couldn't move", message: moveError)
                            .padding(.horizontal, 16)
                            .padding(.bottom, 8)
                    }
                    if !folder.isEmpty {
                        FoundryActionRow(systemImage: "arrow.turn.left.up", title: "Up one folder") {
                            folder = parent(of: folder)
                        }
                        .disabled(moving)
                        .padding(.horizontal, 8)
                    }
                    folderList
                }
            }
            .background(Color.foundrySurface.ignoresSafeArea())
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { viewModel.moveRequest = nil }
                        .disabled(moving)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(request.isCopy ? "Copy here" : "Move here") { confirm() }
                        .disabled(moving || loading || !canConfirm)
                }
            }
        }
        .interactiveDismissDisabled(moving)
        .task(id: "\(folder)|\(reloadToken)") { await load() }
        .alert("Name already taken", isPresented: conflictBinding, presenting: conflict) { found in
            Button("Keep both") { move(.keepBoth, into: conflictFolder) }
            if found.canReplace {
                Button("Replace permanently", role: .destructive) { move(.replacePermanently, into: conflictFolder) }
            }
            Button("Cancel", role: .cancel) {}
        } message: { found in
            if found.canReplace {
                Text("“\(found.destination)” already exists. Replacing destroys it permanently: it does not go to the trash and no version is kept.")
            } else {
                Text("“\(found.destination)” already exists.")
            }
        }
    }

    @ViewBuilder
    private var folderList: some View {
        if loading {
            FoundrySkeletonList(rows: 4, leadingInset: 20)
        } else if let loadError {
            FoundryBanner(
                tone: .error,
                title: "Couldn't load folders",
                message: loadError,
                actionTitle: "Try again",
                action: { reloadToken += 1 }
            )
            .padding(.horizontal, 16)
        } else if folders.isEmpty {
            Text("No folders here.")
                .font(.subheadline)
                .foregroundStyle(Color.foundryInkSecondary)
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
        } else {
            ForEach(folders, id: \.path) { item in
                // A folder cannot go into itself or its own subtree.
                let blocked = request.entries.contains { $0.isDir && $0.path == item.path }
                FoundryActionRow(systemImage: "folder", title: item.name, showsChevron: !blocked) {
                    folder = item.path
                }
                .disabled(blocked || moving)
                .opacity(blocked ? 0.4 : 1)
                .padding(.horizontal, 8)
            }
        }
    }

    private var conflictBinding: Binding<Bool> {
        Binding(get: { conflict != nil }, set: { if !$0 { conflict = nil } })
    }

    private var title: String {
        let verb = request.isCopy ? "Copy" : "Move"
        if request.isBulk { return "\(verb) \(viewModel.itemCount(request.entries.count))" }
        return "\(verb) “\(request.entries.first?.name ?? "")”"
    }

    private var canConfirm: Bool {
        if request.isCopy {
            // Copying beside the source is allowed, copying a folder into itself is not.
            return !request.entries.contains {
                $0.isDir && (folder == $0.path || folder.hasPrefix($0.path + "/"))
            }
        }
        return request.entries.allSatisfy { mover.canMoveInto(entry: $0, folder: folder) }
    }

    private func confirm() {
        guard request.isBulk else {
            move(.fail, into: folder)
            return
        }
        let paths = request.entries.map { $0.path }
        let destination = folder
        viewModel.moveRequest = nil
        viewModel.transferItems(paths, to: destination, isCopy: request.isCopy, conflict: .fail)
    }

    private func parent(of path: String) -> String {
        guard let slash = path.lastIndex(of: "/") else { return "" }
        return String(path[..<slash])
    }

    @MainActor
    private func load() async {
        loading = true
        loadError = nil
        moveError = nil
        do {
            let result = try await mover.folders(path: folder)
            guard !Task.isCancelled else { return }
            if let success = result as? AppResultSuccess<AnyObject>,
               let items = success.value as? [FileEntryDto] {
                folders = items
            } else {
                folders = []
                loadError = viewModel.failureMessage(result) ?? "Try again."
            }
        } catch {
            guard !Task.isCancelled else { return }
            folders = []
            loadError = error.localizedDescription
        }
        loading = false
    }

    private func move(_ resolution: MoveConflict, into destination: String) {
        guard !moving, let entry = request.entries.first else { return }
        conflict = nil
        moveError = nil
        moving = true
        Task { @MainActor in
            defer { moving = false }
            do {
                let result = try await mover.move(entry: entry, folder: destination, conflict: resolution)
                switch onEnum(of: result) {
                case .moved:
                    viewModel.finishMove()
                case .conflict(let found):
                    conflictFolder = destination
                    conflict = found
                case .failed(let failure):
                    moveError = viewModel.message(for: failure.error)
                }
            } catch {
                moveError = error.localizedDescription
            }
        }
    }
}
