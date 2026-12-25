import Foundation
import Shared
import SwiftUI
import UniformTypeIdentifiers

struct FilesView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) var horizontalSizeClass
    @Environment(\.dynamicTypeSize) var dynamicTypeSize
    @Environment(\.accessibilityReduceMotion) var reduceMotion

    /// Anchors the iPad popover to the tapped row (regular width).
    @State var actionTarget: FileActionTarget?
    /// Phone / compact sheet presentation of the file actions.
    @State var sheetTarget: FileActionTarget?
    @State var showingSettings = false
    @State var didInitialRefresh = false
    @FocusState var searchFocused: Bool

    var isRegular: Bool { horizontalSizeClass == .regular }
    var state: BrowseUiState { viewModel.browseState }
    var favorites: [String] { viewModel.libraryState.favorites }
    var gutter: CGFloat { isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter }

    private var detailsBinding: Binding<Bool> {
        Binding(
            get: { viewModel.annotationsState?.path != nil },
            set: { if !$0 { viewModel.closeDetails() } }
        )
    }

    var body: some View {
        VStack(spacing: 0) {
            filesHeader
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 0) {
                        breadcrumbRail
                        if !isSearchMode {
                            listingControls
                                .padding(.trailing, gutter - 8)
                        }
                    }
                    searchField
                        .padding(.bottom, 10)
                    if isSearchMode || searchFocused {
                        searchScopePicker
                    }
                    content
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .scrollDismissesKeyboard(.interactively)
            .refreshable {
                viewModel.refresh()
            }
            .safeAreaInset(edge: .bottom, spacing: 0) {
                if viewModel.selectedPaths != nil && !isSearchMode {
                    FilesSelectionBar(viewModel: viewModel)
                }
            }
            .confirmationDialog(
                "Move to trash?",
                isPresented: trashItemsBinding,
                titleVisibility: .visible,
                presenting: viewModel.trashItemsPrompt
            ) { paths in
                Button("Move to trash", role: .destructive) { viewModel.trashItems(paths) }
                Button("Cancel", role: .cancel) {}
            } message: { paths in
                Text("\(viewModel.itemCount(paths.count)) can be restored from Library → Trash.")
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
        .navigationDestination(isPresented: $showingSettings) {
            SettingsView(viewModel: viewModel)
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
        // On a separate view so it does not compete with the action sheet above.
        .background(
            Color.clear.sheet(item: $viewModel.moveRequest) { request in
                MovePickerSheet(viewModel: viewModel, request: request)
            }
        )
        .background(
            Color.clear.sheet(isPresented: detailsBinding) {
                DetailsSheet(viewModel: viewModel)
            }
        )
        .background(
            Color.clear.sheet(item: $viewModel.shareRequest) { request in
                ShareLinkSheet(viewModel: viewModel, request: request)
            }
        )
        // Tags follow renames and other people's changes.
        .task(id: state.items.map(\.path)) { viewModel.refreshTags() }
        // One importer for both: SwiftUI honours only one `fileImporter` per view.
        .fileImporter(
            isPresented: $viewModel.showingUploadImporter,
            allowedContentTypes: viewModel.uploadImporterPicksFolder ? [.folder] : [.data],
            allowsMultipleSelection: !viewModel.uploadImporterPicksFolder
        ) { result in
            switch result {
            case .success(let urls):
                Task { @MainActor in
                    if viewModel.uploadImporterPicksFolder {
                        if let folder = urls.first { viewModel.enqueueFolderUpload(folder) }
                    } else {
                        viewModel.enqueueUploads(urls)
                    }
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
        }
        .onChange(of: viewModel.browseState.path) { _ in
            actionTarget = nil
            sheetTarget = nil
            viewModel.stopSelecting()
        }
        .onChange(of: isSearchMode) { searching in
            if searching { viewModel.stopSelecting() }
        }
    }

    private var trashItemsBinding: Binding<Bool> {
        Binding(
            get: { viewModel.trashItemsPrompt != nil },
            set: { if !$0 { viewModel.trashItemsPrompt = nil } }
        )
    }

    // MARK: - Header (custom so the R emblem / back button share one animated leading slot)

    var filesHeader: some View {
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

    var leadingSlot: some View {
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

    var headerActions: some View {
        HStack(spacing: 0) {
            Menu {
                Button {
                    viewModel.presentUploadImporter()
                } label: {
                    Label("Upload files", systemImage: "doc")
                }
                Button {
                    viewModel.presentFolderImporter()
                } label: {
                    Label("Upload folder", systemImage: "folder")
                }
                .disabled(viewModel.bulkBusy != nil)
            } label: {
                Image(systemName: "plus")
                    .font(.system(size: 19, weight: .medium))
                    .foregroundStyle(Color.foundryAccent)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Upload")
            headerActionButton(systemName: "folder.badge.plus", label: "New folder") {
                viewModel.requestNewFolder()
            }
            headerActionButton(systemName: "gearshape", label: "Settings") {
                showingSettings = true
            }
        }
        .background(Capsule(style: .continuous).fill(Color.foundrySurface))
        .overlay(
            Capsule(style: .continuous)
                .stroke(Color.foundryRule.opacity(0.55), lineWidth: 0.8)
        )
        .shadow(color: Color.black.opacity(0.10), radius: 10, x: 0, y: 4)
    }

    func headerActionButton(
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

    var breadcrumbRail: some View {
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

    var searchField: some View {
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

    var externalOpenPromptBinding: Binding<Bool> {
        Binding(
            get: { viewModel.externalOpenPrompt != nil },
            set: { presented in
                if !presented {
                    viewModel.cancelExternalOpen()
                }
            }
        )
    }

    var isInsideFolder: Bool {
        !state.path.trimmingCharacters(in: CharacterSet(charactersIn: "/ ")).isEmpty
    }

    var hasActiveSearchQuery: Bool {
        !state.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var isSearchMode: Bool {
        state.searchResults != nil || hasActiveSearchQuery
    }

    var activeUploads: [UploadTask] {
        viewModel.uploadingUploads
    }

    var showTicker: Bool {
        guard activeUploads.first != nil else { return false }
        if isSearchMode {
            let results = state.searchResults ?? []
            return !state.searching && state.error == nil && !results.isEmpty
        }
        return !state.loading && state.error == nil && !state.items.isEmpty
    }

    @ViewBuilder
    var tickerSlot: some View {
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
    var content: some View {
        if isSearchMode {
            searchContent
        } else {
            folderContent
        }
    }

    // MARK: - Actions presentation helpers

    func presentMenu(for target: FileActionTarget) {
        if isRegular {
            actionTarget = target
        } else {
            sheetTarget = target
        }
    }

    func popoverBinding(for path: String) -> Binding<Bool> {
        Binding(
            get: { isRegular && actionTarget?.path == path },
            set: { presented in
                if !presented, actionTarget?.path == path {
                    actionTarget = nil
                }
            }
        )
    }

    func actionSheetHeight(for target: FileActionTarget) -> CGFloat {
        var rows = 5 // Rename, Move, Share, Favourite, Move to Trash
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
