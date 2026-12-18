import Foundation
import Shared
import SwiftUI
import UniformTypeIdentifiers

struct FilesView: View {
    @ObservedObject var viewModel: AppViewModel
    @Binding var showingOverflow: Bool
    @Binding var showingDisconnectConfirm: Bool
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// Anchors the iPad popover to the tapped row (regular width).
    @State private var actionTarget: FileActionTarget?
    /// Phone / compact sheet presentation of the file actions.
    @State private var sheetTarget: FileActionTarget?
    @State private var didInitialRefresh = false
    @FocusState private var searchFocused: Bool

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var state: BrowseUiState { viewModel.browseState }
    private var favorites: [String] { viewModel.libraryState.favorites }
    private var gutter: CGFloat { isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter }

    var body: some View {
        VStack(spacing: 0) {
            filesHeader
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    breadcrumbRail
                    searchField
                        .padding(.bottom, 10)
                    content
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .scrollDismissesKeyboard(.interactively)
            .refreshable {
                viewModel.refresh()
            }
        }
        .background(Color.foundryGround.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .confirmationDialog(
            "Open in another app?",
            isPresented: externalOpenPromptBinding,
            titleVisibility: .visible,
            presenting: viewModel.externalOpenPrompt
        ) { prompt in
            Button("Open externally") {
                viewModel.confirmExternalOpen(prompt)
            }
            Button("Cancel", role: .cancel) {
                viewModel.cancelExternalOpen()
            }
        } message: { prompt in
            Text("\(prompt.name) will be downloaded to this device and opened in another app. That app may access the file.")
        }
        .alert("Disconnect server?", isPresented: $showingDisconnectConfirm) {
            Button("Disconnect", role: .destructive) {
                viewModel.disconnect()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("The stored token will be removed from this device. Your files on the server are not changed.")
        }
        .sheet(item: $sheetTarget) { target in
            FileActionSheet(
                viewModel: viewModel,
                target: target,
                isPopover: false,
                onDismiss: { sheetTarget = nil }
            )
            .presentationDetents([.height(actionSheetHeight(for: target)), .large])
            .presentationDragIndicator(.visible)
        }
        .fileImporter(
            isPresented: $viewModel.showingUploadImporter,
            allowedContentTypes: [.data],
            allowsMultipleSelection: true
        ) { result in
            switch result {
            case .success(let urls):
                Task { @MainActor in
                    viewModel.enqueueUploads(urls)
                }
            case .failure(let error):
                Task { @MainActor in
                    viewModel.postNotice("File picker failed: \(error.localizedDescription)")
                }
            }
        }
        .task {
            if !didInitialRefresh {
                didInitialRefresh = true
                viewModel.refresh()
            }
        }
        .onChange(of: horizontalSizeClass) { _ in
            actionTarget = nil
            sheetTarget = nil
            showingOverflow = false
        }
        .onChange(of: viewModel.browseState.path) { _ in
            actionTarget = nil
            sheetTarget = nil
        }
    }

    // MARK: - Header (custom so the R emblem / back button share one animated leading slot)

    private var filesHeader: some View {
        HStack(spacing: 6) {
            leadingSlot
            Text("Files")
                .font(FoundryType.display(40, weight: .semibold, relativeTo: .largeTitle, maxScale: 1.12))
                .foregroundStyle(Color.foundryInk)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                .accessibilityAddTraits(.isHeader)
            Spacer(minLength: 8)
            headerActions
        }
        .padding(.leading, gutter)
        .padding(.trailing, gutter)
        .padding(.top, isRegular ? 4 : 0)
        .padding(.bottom, 2)
    }

    private var leadingSlot: some View {
        ZStack {
            if isInsideFolder {
                Button {
                    if hasActiveSearchQuery {
                        viewModel.clearSearch()
                    } else {
                        viewModel.up()
                    }
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(Color.foundryAccent)
                        .frame(width: 44, height: 44)
                        .background(
                            RoundedRectangle(cornerRadius: 13, style: .continuous)
                                .fill(Color.foundryAccentTint)
                        )
                        .contentShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                }
                .buttonStyle(
                    FoundryPressStyle(
                        pressedBackground: Color.foundryAccentTint.opacity(0.75),
                        cornerRadius: 13
                    )
                )
                .accessibilityLabel(hasActiveSearchQuery ? "Clear search and return to folder" : "Go up one folder")
                .transition(.scale(scale: 0.72).combined(with: .opacity))
            } else {
                FoundryEmblem(size: 28)
                    .frame(width: 44, height: 44)
                    .transition(.scale(scale: 0.72).combined(with: .opacity))
            }
        }
        .frame(width: 44, height: 44)
        .animation(
            reduceMotion ? nil : .spring(response: 0.36, dampingFraction: 0.76),
            value: isInsideFolder
        )
    }

    private var headerActions: some View {
        HStack(spacing: 0) {
            headerActionButton(systemName: "plus", label: "Upload") {
                viewModel.presentUploadImporter()
            }
            headerActionButton(systemName: "folder.badge.plus", label: "New folder") {
                viewModel.requestNewFolder()
            }
            headerActionButton(systemName: "ellipsis.circle", label: "More options") {
                showingOverflow = true
            }
        }
        .background(Capsule(style: .continuous).fill(Color.foundrySurface))
        .overlay(
            Capsule(style: .continuous)
                .stroke(Color.foundryRule.opacity(0.55), lineWidth: 0.8)
        )
        .shadow(color: Color.black.opacity(0.10), radius: 10, x: 0, y: 4)
    }

    private func headerActionButton(
        systemName: String,
        label: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 19, weight: .medium))
                .foregroundStyle(Color.foundryAccent)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 22))
        .accessibilityLabel(label)
    }

    // MARK: - Breadcrumb rail

    private var breadcrumbRail: some View {
        let crumbs = state.breadcrumbs
        return ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 1) {
                    ForEach(crumbs.indices, id: \.self) { index in
                        let crumb = crumbs[index]
                        let isCurrent = index == crumbs.count - 1
                        Button {
                            viewModel.open(path: crumb.path)
                        } label: {
                            // Uppercase the string instead of using `.textCase`: the environment
                            // transform also uppercased the button's accessibility label.
                            Text(crumb.name.uppercased())
                                .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                                .tracking(0.6)
                                .foregroundStyle(isCurrent ? Color.foundryAccent : Color.foundryInkSecondary)
                                .lineLimit(1)
                                .padding(.horizontal, 6)
                                .frame(minWidth: 44, minHeight: 44, alignment: .leading)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 6))
                        .id(crumb.path)
                        .accessibilityLabel("Breadcrumb \(crumb.name)")
                        .accessibilityAddTraits(isCurrent ? [.isSelected] : [])

                        if index < crumbs.count - 1 {
                            Text("/")
                                .font(FoundryType.mono(11, relativeTo: .caption))
                                .foregroundStyle(Color.foundryRuleStrong)
                                .accessibilityHidden(true)
                        }
                    }
                }
                .padding(.horizontal, isRegular ? 20 : 10)
            }
            .onChange(of: state.path) { _ in
                if let last = state.breadcrumbs.last {
                    proxy.scrollTo(last.path, anchor: .trailing)
                }
            }
        }
        .padding(.bottom, 4)
    }

    // MARK: - Solid search field (content layer — never glassed)

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(Color.foundryInkTertiary)
                .accessibilityHidden(true)

            TextField(
                "",
                text: Binding(
                    get: { viewModel.browseState.searchQuery },
                    set: { viewModel.onSearchQueryChange($0) }
                ),
                prompt: Text("Search files and folders").foregroundColor(Color.foundryInkTertiary)
            )
            .font(.body)
            .foregroundStyle(Color.foundryInk)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .submitLabel(.search)
            .focused($searchFocused)
            .accessibilityLabel("Search files and folders")

            if !state.searchQuery.isEmpty {
                Button {
                    // Keep focus: resigning the field right after clearing makes UIKit push the
                    // stale text back through the binding, which restarts the old search.
                    viewModel.clearSearch()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .frame(width: 40, height: 40)
                        .background(Circle().fill(Color.foundrySurfaceRaised))
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundryRule.opacity(0.5), cornerRadius: 22))
                .accessibilityLabel("Clear search")
            }
        }
        .padding(.leading, 12)
        .padding(.trailing, state.searchQuery.isEmpty ? 12 : 2)
        .frame(minHeight: FoundryMetrics.searchHeight)
        .background(
            RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius, style: .continuous)
                .fill(Color.foundrySurface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius, style: .continuous)
                .stroke(searchFocused ? Color.foundryAccent : Color.foundryRule, lineWidth: searchFocused ? 1.5 : 1)
        )
        .background(
            RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius + 3, style: .continuous)
                .stroke(Color.foundryAccentTint, lineWidth: searchFocused ? 3 : 0)
                .padding(.horizontal, -3)
                .padding(.vertical, -3)
        )
        .frame(maxWidth: isRegular ? FoundryMetrics.searchMaxWidth : .infinity)
        .padding(.horizontal, gutter)
    }

    // MARK: - Content

    private var externalOpenPromptBinding: Binding<Bool> {
        Binding(
            get: { viewModel.externalOpenPrompt != nil },
            set: { presented in
                if !presented {
                    viewModel.cancelExternalOpen()
                }
            }
        )
    }

    private var isInsideFolder: Bool {
        !state.path.trimmingCharacters(in: CharacterSet(charactersIn: "/ ")).isEmpty
    }

    private var hasActiveSearchQuery: Bool {
        !state.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private var isSearchMode: Bool {
        state.searchResults != nil || hasActiveSearchQuery
    }

    private var activeUploads: [UploadTask] {
        viewModel.uploadingUploads
    }

    private var showTicker: Bool {
        guard activeUploads.first != nil else { return false }
        if isSearchMode {
            let results = state.searchResults ?? []
            return !state.searching && state.error == nil && !results.isEmpty
        }
        return !state.loading && state.error == nil && !state.items.isEmpty
    }

    @ViewBuilder
    private var tickerSlot: some View {
        if showTicker, let first = activeUploads.first {
            FoundryUploadTicker(
                task: first,
                additionalCount: max(0, activeUploads.count - 1),
                onTap: { viewModel.selectedTab = .transfers }
            )
            .frame(maxWidth: isRegular ? FoundryMetrics.searchMaxWidth : .infinity)
            .padding(.horizontal, gutter)
            .padding(.bottom, 8)
        }
    }

    @ViewBuilder
    private var content: some View {
        if isSearchMode {
            searchContent
        } else {
            folderContent
        }
    }

    // MARK: Folder state machine

    @ViewBuilder
    private var folderContent: some View {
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

    private func offlineBanner(_ message: String) -> some View {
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
    private var ledger: some View {
        let dirs = state.items.filter { $0.isDir }
        let files = state.items.filter { !$0.isDir }
        if isRegular {
            tabletLedger(dirs: dirs, files: files)
        } else {
            phoneLedger(dirs: dirs, files: files)
        }
        loadMoreFooter
    }

    @ViewBuilder
    private func phoneLedger(dirs: [FileEntryDto], files: [FileEntryDto]) -> some View {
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
                trailing: "Name · Size",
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
    private func tabletLedger(dirs: [FileEntryDto], files: [FileEntryDto]) -> some View {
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
                        trailing: "Name · Size",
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

    private func rowMeta(for entry: FileEntryDto) -> String {
        if entry.isDir {
            return entry.modified.isEmpty ? "Folder" : "Folder · \(entry.modified)"
        }
        let sizeText = formatBytes(entry.size)
        return entry.modified.isEmpty ? sizeText : "\(sizeText) · \(entry.modified)"
    }

    @ViewBuilder
    private func entryRow(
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
            isFavourite: favorites.contains(entry.path),
            showsChevron: entry.isDir,
            minHeight: minHeight,
            leadingInset: leadingInset,
            trailingInset: trailingInset,
            onTap: { viewModel.onEntryTap(entry) },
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

    // MARK: Search state machine

    @ViewBuilder
    private var searchContent: some View {
        let query = state.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        if state.searching || state.searchResults == nil {
            searchingState(query: query)
        } else if let error = state.error, (state.searchResults ?? []).isEmpty {
            FoundryBanner(
                tone: .error,
                title: "Couldn't search",
                message: error,
                actionTitle: "Try again",
                action: { viewModel.onSearchQueryChange(state.searchQuery) }
            )
            .padding(.horizontal, gutter)
            .padding(.top, 8)
            emptySearchState(query: query)
        } else if let results = state.searchResults, results.isEmpty {
            emptySearchState(query: query)
        } else if let results = state.searchResults {
            tickerSlot
            FoundryLedgerHeader(
                label: "Results · \(results.count)",
                trailing: "For “\(query)”",
                leadingInset: gutter,
                trailingInset: gutter
            )
            if isRegular {
                LazyVGrid(
                    columns: [
                        GridItem(.flexible(), spacing: 26, alignment: .top),
                        GridItem(.flexible(), spacing: 26, alignment: .top),
                    ],
                    alignment: .leading,
                    spacing: 0
                ) {
                    ForEach(results, id: \.path) { hit in
                        searchHitRow(
                            hit,
                            minHeight: FoundryMetrics.rowMinHeightTablet,
                            leadingInset: 14,
                            trailingInset: 4
                        )
                    }
                }
                .padding(.horizontal, 12)
            } else {
                ForEach(results, id: \.path) { hit in
                    searchHitRow(
                        hit,
                        minHeight: FoundryMetrics.rowMinHeightPhone,
                        leadingInset: FoundryMetrics.gutter,
                        trailingInset: 2
                    )
                }
            }
        }
    }

    private func searchingState(query: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 9) {
                ProgressView()
                    .controlSize(.small)
                    .tint(Color.foundryAccent)
                Text("Searching for “\(query)”…")
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .tracking(0.6)
                    .textCase(.uppercase)
                    .foregroundStyle(Color.foundryInkSecondary)
                    .lineLimit(2)
            }
            .padding(.horizontal, gutter)
            .padding(.top, 12)
            .padding(.bottom, 4)
            .accessibilityElement(children: .combine)
            FoundrySkeletonList(rows: 4, leadingInset: gutter)
        }
    }

    private func emptySearchState(query: String) -> some View {
        FoundryEmptyState(
            icon: "magnifyingglass",
            tone: .neutral,
            style: .screen,
            title: "No matches for “\(query)”",
            message: "Try a shorter name, or check the spelling. Search looks at file and folder names across your server.",
            primaryTitle: "Clear search",
            primaryAction: { viewModel.clearSearch() },
            horizontalActions: isRegular
        )
    }

    @ViewBuilder
    private func searchHitRow(
        _ hit: SearchHitDto,
        minHeight: CGFloat,
        leadingInset: CGFloat,
        trailingInset: CGFloat
    ) -> some View {
        let target = FileActionTarget(hit: hit)
        FoundryLedgerRow(
            kind: target.kind,
            name: hit.name,
            meta: target.searchMetaLine,
            highlightQuery: state.searchQuery,
            isFavourite: favorites.contains(hit.path),
            showsChevron: hit.isDir,
            minHeight: minHeight,
            leadingInset: leadingInset,
            trailingInset: trailingInset,
            onTap: { viewModel.onSearchHitTap(hit) },
            onMenu: { presentMenu(for: target) }
        )
        .popover(
            isPresented: popoverBinding(for: hit.path),
            attachmentAnchor: .rect(.bounds),
            arrowEdge: .top
        ) {
            if let active = actionTarget, active.path == hit.path {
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

    // MARK: - Load more footer

    @ViewBuilder
    private var loadMoreFooter: some View {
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

    // MARK: - Actions presentation helpers

    private func presentMenu(for target: FileActionTarget) {
        if isRegular {
            actionTarget = target
        } else {
            sheetTarget = target
        }
    }

    private func popoverBinding(for path: String) -> Binding<Bool> {
        Binding(
            get: { isRegular && actionTarget?.path == path },
            set: { presented in
                if !presented, actionTarget?.path == path {
                    actionTarget = nil
                }
            }
        )
    }

    private func actionSheetHeight(for target: FileActionTarget) -> CGFloat {
        var rows = 3 // Rename, Favourite, Move to Trash
        if target.isDir {
            rows += 2 // Open folder, Download ZIP
        } else {
            rows += 3 // Download, Open externally, Version history
            if target.isDocument { rows += 1 } // Preview document
            if target.isExtractable { rows += 1 }
        }
        let header: CGFloat = 104
        let cancel: CGFloat = 82
        let rowHeight: CGFloat = 64
        let total = header + CGFloat(rows) * rowHeight + cancel + 20
        return min(max(total, 340), 640)
    }
}

// MARK: - Files overflow menu (iPad top-right popup) + native iPhone sheet

struct FilesOverflowMenu: View {
    let onRefresh: () -> Void
    let onDisconnect: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black
                .opacity(0.001)
                .ignoresSafeArea()
                .contentShape(Rectangle())
                .onTapGesture { onDismiss() }
                .accessibilityHidden(true)

            regularPopup
                .padding(.top, 48)
                .padding(.trailing, 10)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// Matches the design's anchored `.popup` under the top-right toolbar: no scrim tint,
    /// 214pt surface card, 46pt rows, divider before the danger action.
    private var regularPopup: some View {
        VStack(alignment: .leading, spacing: 0) {
            FoundryOverflowButton(title: "Refresh folder", systemImage: "arrow.clockwise", action: onRefresh)
            Rectangle()
                .fill(Color.foundryRule)
                .frame(height: 1)
                .padding(.horizontal, 4)
                .padding(.vertical, 5)
            FoundryOverflowButton(
                title: "Disconnect server",
                systemImage: "wifi.slash",
                destructive: true,
                action: onDisconnect
            )
        }
        .padding(6)
        .frame(width: 214, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(Color.foundrySurface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(Color.foundryRule, lineWidth: 1)
        )
        .shadow(color: Color.black.opacity(0.16), radius: 18, x: 0, y: 8)
        .accessibilityElement(children: .contain)
    }
}

/// Phone overflow menu presented in a native `.sheet`, matching the row action sheet.
struct FilesOverflowSheet: View {
    let onNewFolder: () -> Void
    let onRefresh: () -> Void
    let onDisconnect: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                FoundrySheetActionButton(title: "New folder", systemImage: "folder.badge.plus", action: onNewFolder)
                FoundrySheetActionButton(title: "Refresh folder", systemImage: "arrow.clockwise", action: onRefresh)
                FoundrySheetActionButton(
                    title: "Disconnect server",
                    systemImage: "wifi.slash",
                    destructive: true,
                    action: onDisconnect
                )
            }
            .padding(.horizontal, 8)
            .padding(.top, 6)
            .padding(.bottom, 2)

            cancelRow
        }
        .background(Color.foundrySurface.ignoresSafeArea())
    }

    private var cancelRow: some View {
        VStack(spacing: 0) {
            FoundryRule()
                .padding(.top, 6)
            Button(action: onDismiss) {
                Text("Cancel")
                    .font(.callout.weight(.semibold))
                    .foregroundStyle(Color.foundryInk)
                    .frame(maxWidth: .infinity)
                    .frame(minHeight: 54)
                    .background(
                        RoundedRectangle(cornerRadius: 11, style: .continuous)
                            .fill(Color.foundrySurfaceRaised)
                    )
                    .contentShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
            }
            .buttonStyle(FoundryTactileButtonStyle())
            .padding(.horizontal, 8)
            .padding(.top, 8)
            .padding(.bottom, 10)
        }
    }
}

private struct FoundryOverflowButton: View {
    let title: String
    let systemImage: String
    var destructive: Bool = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: systemImage)
                    .font(.system(size: 14, weight: .medium))
                    .frame(width: 18)
                    .accessibilityHidden(true)
                Text(title)
                    .font(.system(size: 14.5, weight: .medium))
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .foregroundStyle(destructive ? Color.foundryDanger : Color.foundryInk)
            .padding(.horizontal, 12)
            .frame(minHeight: 46)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 8))
    }
}

private struct FoundrySheetActionButton: View {
    let title: String
    let systemImage: String
    var destructive: Bool = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 13) {
                Image(systemName: systemImage)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(destructive ? Color.foundryDanger : Color.foundryInkSecondary)
                    .frame(width: 38, height: 38)
                    .background(
                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                            .fill(destructive ? Color.foundryDangerTint : Color.foundrySurfaceRaised)
                    )
                    .accessibilityHidden(true)
                Text(title)
                    .font(.system(size: 15.5, weight: .medium))
                    .foregroundStyle(destructive ? Color.foundryDanger : Color.foundryInk)
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 12)
            .frame(minHeight: 58)
            .contentShape(Rectangle())
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 11))
    }
}

// MARK: - File actions sheet / popover

struct FileActionSheet: View {
    @ObservedObject var viewModel: AppViewModel
    let target: FileActionTarget
    var isPopover: Bool = false
    let onDismiss: () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    private var isFavourite: Bool {
        viewModel.libraryState.favorites.contains(target.path)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            header
            if isPopover {
                actionsList
            } else {
                // The phone sheet uses a fixed detent; scrolling keeps every action reachable
                // at large Dynamic Type sizes without clipping the list.
                ScrollView {
                    actionsList
                }
            }
            cancelRow
        }
        .background(Color.foundrySurface.ignoresSafeArea())
    }

    private var actionsList: some View {
        VStack(spacing: 0) {
            actions
        }
        .padding(.horizontal, 8)
        .padding(.top, 6)
        .padding(.bottom, 2)
    }

    private var header: some View {
        HStack(alignment: .center, spacing: 12) {
            FoundryTypeTile(kind: target.kind, size: 42)
            VStack(alignment: .leading, spacing: 3) {
                Text(target.name)
                    .font(.headline)
                    .foregroundStyle(Color.foundryInk)
                    .lineLimit(2)
                    .truncationMode(.middle)
                    .fixedSize(horizontal: false, vertical: true)
                if target.path != target.name {
                    Text(target.path)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
                Text(target.metaLine)
                    .font(FoundryType.mono(11, relativeTo: .caption))
                    .foregroundStyle(Color.foundryInkTertiary)
                    .lineLimit(2)
                    .truncationMode(.middle)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 20)
        .padding(.top, 18)
        .padding(.bottom, 16)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var actions: some View {
        if target.isDir {
            FoundryActionRow(
                systemImage: "folder",
                title: "Open folder",
                tone: .primary,
                showsChevron: true
            ) {
                dismissThen { viewModel.open(path: target.path) }
            }
            FoundryActionRow(
                systemImage: "doc.zipper",
                title: "Download ZIP",
                subtitle: "Stream this folder as a ZIP archive"
            ) {
                onDismiss()
                viewModel.downloadArchive(path: target.path, name: target.name)
            }
        } else {
            primaryOpenAction
            FoundryActionRow(
                systemImage: "arrow.down.to.line",
                title: "Download",
                subtitle: "Save a copy to this device"
            ) {
                onDismiss()
                viewModel.download(path: target.path)
            }
            FoundryActionRow(
                systemImage: "square.and.arrow.up",
                title: "Open externally",
                subtitle: "Download and open in another app"
            ) {
                dismissThen { viewModel.requestExternalOpen(path: target.path, name: target.name) }
            }
            if target.isExtractable {
                FoundryActionRow(
                    systemImage: "archivebox",
                    title: "Extract here",
                    subtitle: "Unpack next to this archive on the server"
                ) {
                    onDismiss()
                    viewModel.extractArchive(path: target.path)
                }
            }
        }

        FoundryActionRow(
            systemImage: "pencil",
            title: "Rename",
            subtitle: target.isDir ? "Rename this folder and its contents" : "Change this file name"
        ) {
            dismissThen { viewModel.requestRename(path: target.path, name: target.name) }
        }

        FoundryActionRow(
            systemImage: isFavourite ? "star.fill" : "star",
            title: isFavourite ? "Remove from favourites" : "Add to favourites",
            subtitle: isFavourite ? "Remove from Library → Favourites" : "Pin to Library → Favourites"
        ) {
            onDismiss()
            viewModel.toggleFavorite(path: target.path)
        }

        if !target.isDir {
            FoundryActionRow(
                systemImage: "clock.arrow.circlepath",
                title: "Version history",
                subtitle: "View and restore earlier copies"
            ) {
                dismissThen { viewModel.openVersionHistory(path: target.path) }
            }
        }

        FoundryRule()
            .padding(.horizontal, 12)
            .padding(.vertical, 6)

        FoundryActionRow(
            systemImage: "trash",
            title: "Move to Trash",
            subtitle: "Restorable from Library → Trash",
            tone: .danger
        ) {
            dismissThen { viewModel.requestDelete(path: target.path) }
        }
    }

    @ViewBuilder
    private var primaryOpenAction: some View {
        if target.isDocument {
            FoundryActionRow(
                systemImage: "doc.richtext",
                title: "Preview document",
                subtitle: "Open in Quick Look",
                tone: .primary,
                showsChevron: true
            ) {
                dismissThen { viewModel.performPrimaryAction(on: target) }
            }
        } else {
            primaryOpenActionForKind
        }
    }

    @ViewBuilder
    private var primaryOpenActionForKind: some View {
        switch target.kind {
        case .text:
            FoundryActionRow(
                systemImage: "doc.text",
                title: "Open in editor",
                subtitle: "Edit text and save with conflict check",
                tone: .primary,
                showsChevron: true
            ) {
                dismissThen { viewModel.performPrimaryAction(on: target) }
            }
        case .image:
            FoundryActionRow(
                systemImage: "photo",
                title: "Preview image",
                subtitle: "Open full-screen viewer",
                tone: .primary,
                showsChevron: true
            ) {
                dismissThen { viewModel.performPrimaryAction(on: target) }
            }
        case .video:
            FoundryActionRow(
                systemImage: "film",
                title: "Play video",
                subtitle: "Signed HLS stream in the native player",
                tone: .primary,
                showsChevron: true
            ) {
                dismissThen { viewModel.performPrimaryAction(on: target) }
            }
        case .audio:
            FoundryActionRow(
                systemImage: "music.note",
                title: "Play audio",
                subtitle: "Signed media URL in the native player",
                tone: .primary,
                showsChevron: true
            ) {
                dismissThen { viewModel.performPrimaryAction(on: target) }
            }
        case .folder, .archive, .file:
            EmptyView()
        }
    }

    private var cancelRow: some View {
        VStack(spacing: 0) {
            FoundryRule()
                .padding(.top, 6)
            Button(action: onDismiss) {
                Text("Cancel")
                    .font(.callout.weight(.semibold))
                    .foregroundStyle(Color.foundryInk)
                    .frame(maxWidth: .infinity)
                    .frame(minHeight: 54)
                    .background(
                        RoundedRectangle(cornerRadius: 11, style: .continuous)
                            .fill(Color.foundrySurfaceRaised)
                    )
                    .contentShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
            }
            .buttonStyle(FoundryTactileButtonStyle())
            .padding(.horizontal, 8)
            .padding(.top, 8)
            .padding(.bottom, isPopover ? 12 : 10)
        }
    }

    /// Dismisses the sheet/popover first, then runs the action so alerts and covers
    /// never try to present on top of a dismissing sheet.
    private func dismissThen(_ work: @escaping @MainActor () -> Void) {
        onDismiss()
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 380_000_000)
            work()
        }
    }
}
