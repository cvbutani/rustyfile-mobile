import Foundation
import Shared
import SwiftUI
import UniformTypeIdentifiers

extension FilesView {
    // MARK: Folder state machine

    @ViewBuilder
    var folderContent: some View {
        if state.loading && state.items.isEmpty {
            FoundrySkeletonList(rows: isRegular ? 8 : 6, leadingInset: gutter)
        } else if let error = state.error, state.items.isEmpty {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .danger,
                style: .screen,
                title: "Couldn't load this folder",
                message: "\(error)\nCheck your connection or server, then try again.",
                primaryTitle: "Try again",
                primaryAction: { viewModel.refresh() },
                secondaryTitle: state.path.isEmpty ? nil : "Go to Root",
                secondaryAction: state.path.isEmpty ? nil : { viewModel.open(path: "") },
                horizontalActions: isRegular
            )
            .padding(.top, isRegular ? 12 : 0)
        } else if state.onlyPaths != nil && state.visibleItems.isEmpty && state.nextCursor == nil {
            FoundryEmptyState(
                icon: "tag",
                tone: .neutral,
                style: .screen,
                title: "Nothing here has this tag",
                message: "Choose another tag, or Any tag, to see the folder.",
                primaryTitle: "Show everything",
                primaryAction: { viewModel.setTagFilter(nil) },
                horizontalActions: isRegular
            )
        } else if state.items.isEmpty {
            FoundryEmptyState(
                icon: "folder",
                tone: .neutral,
                style: .screen,
                title: "This folder is empty",
                message: "Upload a file here and it will show up in this list. Subfolders appear after they are created on the server.",
                primaryTitle: "Upload a file",
                primaryIcon: "arrow.up.to.line",
                primaryAction: { viewModel.presentUploadImporter() },
                horizontalActions: isRegular
            )
        } else {
            if let error = state.error {
                offlineBanner(error)
            }
            tickerSlot
            ledger
        }
    }

    func offlineBanner(_ message: String) -> some View {
        let cleaned = message.replacingOccurrences(of: " (showing cached files)", with: "")
        return FoundryBanner(
            tone: .warning,
            title: "Offline — showing cached files",
            message: cleaned,
            icon: "wifi.slash",
            actionTitle: "Retry",
            action: { viewModel.refresh() }
        )
        .padding(.horizontal, gutter)
        .padding(.bottom, 10)
    }

    @ViewBuilder
    var ledger: some View {
        let dirs = state.visibleItems.filter { $0.isDir }
        let files = state.visibleItems.filter { !$0.isDir }
        if viewModel.isGridView {
            gridLedger(dirs: dirs, files: files)
        } else if isRegular {
            tabletLedger(dirs: dirs, files: files)
        } else {
            phoneLedger(dirs: dirs, files: files)
        }
        loadMoreFooter
            // A tag filter covers the whole folder, not only the pages loaded so far.
            .task(id: "\(state.onlyPaths != nil) \(state.nextCursor ?? "")") {
                if state.onlyPaths != nil && state.nextCursor != nil { viewModel.loadMore() }
            }
    }

    @ViewBuilder
    func phoneLedger(dirs: [FileEntryDto], files: [FileEntryDto]) -> some View {
        if !dirs.isEmpty {
            FoundryLedgerHeader(
                label: "Folders · \(dirs.count)",
                trailing: state.error != nil ? "Cached" : nil,
                leadingInset: FoundryMetrics.gutter,
                trailingInset: FoundryMetrics.gutter
            )
            ForEach(dirs, id: \.path) { entry in
                entryRow(
                    entry,
                    minHeight: FoundryMetrics.rowMinHeightPhone,
                    leadingInset: FoundryMetrics.gutter,
                    trailingInset: 2
                )
            }
        }
        if !files.isEmpty {
            FoundryLedgerHeader(
                label: "Files · \(files.count)",
                trailing: sortSummary,
                leadingInset: FoundryMetrics.gutter,
                trailingInset: FoundryMetrics.gutter
            )
            ForEach(files, id: \.path) { entry in
                entryRow(
                    entry,
                    minHeight: FoundryMetrics.rowMinHeightPhone,
                    leadingInset: FoundryMetrics.gutter,
                    trailingInset: 2
                )
            }
        }
    }

    @ViewBuilder
    func tabletLedger(dirs: [FileEntryDto], files: [FileEntryDto]) -> some View {
        HStack(alignment: .top, spacing: 22) {
            if !dirs.isEmpty {
                LazyVStack(alignment: .leading, spacing: 0) {
                    FoundryLedgerHeader(
                        label: "Folders · \(dirs.count)",
                        trailing: state.error != nil ? "Cached" : nil,
                        leadingInset: 8,
                        trailingInset: 8
                    )
                    ForEach(dirs, id: \.path) { entry in
                        entryRow(
                            entry,
                            minHeight: FoundryMetrics.rowMinHeightTablet,
                            leadingInset: 16,
                            trailingInset: 4
                        )
                    }
                }
                .frame(maxWidth: .infinity, alignment: .topLeading)
            }
            if !files.isEmpty {
                LazyVStack(alignment: .leading, spacing: 0) {
                    FoundryLedgerHeader(
                        label: "Files · \(files.count)",
                        trailing: sortSummary,
                        leadingInset: 8,
                        trailingInset: 8
                    )
                    ForEach(files, id: \.path) { entry in
                        entryRow(
                            entry,
                            minHeight: FoundryMetrics.rowMinHeightTablet,
                            leadingInset: 16,
                            trailingInset: 4
                        )
                    }
                }
                .frame(maxWidth: .infinity, alignment: .topLeading)
            }
        }
        .padding(.horizontal, 18)
        .padding(.bottom, 4)
    }

    func rowMeta(for entry: FileEntryDto) -> String {
        let modified = formatModified(entry.modified)
        if entry.isDir {
            return entry.modified.isEmpty ? "Folder" : "Folder · \(modified)"
        }
        let sizeText = formatBytes(entry.size)
        return entry.modified.isEmpty ? sizeText : "\(sizeText) · \(modified)"
    }

    @ViewBuilder
    func entryRow(
        _ entry: FileEntryDto,
        minHeight: CGFloat,
        leadingInset: CGFloat,
        trailingInset: CGFloat
    ) -> some View {
        let target = FileActionTarget(entry: entry)
        FoundryLedgerRow(
            kind: target.kind,
            name: entry.name,
            meta: rowMeta(for: entry),
            thumbnail: ThumbnailRequest(entry: entry, loader: viewModel.container.thumbnailLoader),
            isFavourite: favorites.contains(entry.path),
            showsChevron: entry.isDir,
            minHeight: minHeight,
            leadingInset: leadingInset,
            trailingInset: trailingInset,
            selected: viewModel.selectedPaths?.contains(entry.path),
            onTap: { tapEntry(entry) },
            onMenu: { presentMenu(for: target) }
        )
        .popover(
            isPresented: popoverBinding(for: entry.path),
            attachmentAnchor: .rect(.bounds),
            arrowEdge: .top
        ) {
            if let active = actionTarget, active.path == entry.path {
                FileActionSheet(
                    viewModel: viewModel,
                    target: active,
                    isPopover: true,
                    onDismiss: { actionTarget = nil }
                )
                .frame(width: FoundryMetrics.popoverWidth)
            }
        }
    }

    /// Opens the entry, or toggles it while selecting.
    func tapEntry(_ entry: FileEntryDto) {
        if viewModel.selectedPaths != nil {
            viewModel.toggleSelection(entry.path)
        } else {
            viewModel.onEntryTap(entry)
        }
    }

    // MARK: - Load more footer

    @ViewBuilder
    var loadMoreFooter: some View {
        if state.nextCursor != nil {
            HStack {
                Spacer(minLength: 0)
                FoundryButton(
                    title: state.loadingMore ? "Loading…" : "Load more",
                    variant: .secondary,
                    isLoading: state.loadingMore,
                    minHeight: 44,
                    horizontalPadding: 18,
                    action: { viewModel.loadMore() }
                )
                .disabled(state.loadingMore)
                .accessibilityLabel(state.loadingMore ? "Loading more files" : "Load more files")
                Spacer(minLength: 0)
            }
            .padding(.horizontal, gutter)
            .padding(.top, 16)
            .padding(.bottom, 28)
        } else {
            Color.clear
                .frame(height: 24)
                .accessibilityHidden(true)
        }
    }
}
