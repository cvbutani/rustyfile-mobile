import Foundation
import Shared
import SwiftUI

struct LibraryView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var versionsCleared = false
    @FocusState private var versionsFieldFocused: Bool
    @State private var revoking: ShareDto?

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var state: LibraryUiState { viewModel.libraryState }
    private var gutter: CGFloat { isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter }

    var body: some View {
        VStack(spacing: 0) {
            Picker("Library section", selection: $viewModel.librarySection) {
                Text("Favourites").tag(LibrarySection.favourites)
                Text("Recent").tag(LibrarySection.recent)
                Text("Trash").tag(LibrarySection.trash)
                Text("Versions").tag(LibrarySection.versions)
                Text("Activity").tag(LibrarySection.activity)
                Text("Links").tag(LibrarySection.links)
            }
            .pickerStyle(.segmented)
            .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
            .padding(.horizontal, gutter)
            .padding(.top, 10)
            .padding(.bottom, 8)

            if let stats = state.stats {
                FoundryStatsStrip(stats: stats, trashCount: state.trash.count)
                    .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
                    .padding(.horizontal, gutter)
            }

            if let total = viewModel.diskSpace?.diskTotalBytes?.int64Value,
               let free = viewModel.diskSpace?.diskFreeBytes?.int64Value,
               total > 0 {
                FoundryStorageMeter(free: free, total: total)
                    .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
                    .padding(.horizontal, gutter)
            }

            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    if viewModel.librarySection != .activity, viewModel.librarySection != .links, let error = state.error, !error.isEmpty {
                        errorBanner(error)
                    }
                    sectionContent
                }
                .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
                .frame(maxWidth: .infinity)
                .padding(.bottom, 28)
            }
            .refreshable {
                if viewModel.librarySection == .activity {
                    viewModel.refreshActivity()
                } else if viewModel.librarySection == .links {
                    viewModel.refreshShares()
                } else {
                    viewModel.refreshLibrary()
                }
                await viewModel.refreshDiskSpace()
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if viewModel.librarySection == .trash && viewModel.selectedTrashIds != nil {
                trashSelectionBar
            }
        }
        .confirmationDialog(
            "Delete forever?",
            isPresented: emptyTrashBinding,
            titleVisibility: .visible,
            presenting: viewModel.emptyTrashPrompt
        ) { _ in
            Button("Empty trash", role: .destructive) { viewModel.emptyTrash() }
            Button("Cancel", role: .cancel) {}
        } message: { count in
            Text("Everything in the trash (\(viewModel.itemCount(count))) will be permanently deleted. This cannot be undone.")
        }
        .confirmationDialog(
            "Revoke link?",
            isPresented: Binding(get: { revoking != nil }, set: { if !$0 { revoking = nil } }),
            titleVisibility: .visible,
            presenting: revoking
        ) { share in
            Button("Revoke", role: .destructive) { viewModel.revokeShare(id: share.id) }
            Button("Cancel", role: .cancel) {}
        } message: { share in
            Text("Anyone who has the link to \(ShareWording.shared.title(share: share)) loses access.")
        }
        .onChange(of: viewModel.librarySection) { section in
            viewModel.selectedTrashIds = nil
            if section != .versions { viewModel.refreshLibrary() }
            if section == .activity { viewModel.refreshActivity() }
            if section == .links { viewModel.refreshShares() }
        }
        .background(Color.foundryGround.ignoresSafeArea())
        .navigationTitle("Library")
        .foundryScreenTitle()
        .task {
            viewModel.refreshLibrary()
            if viewModel.librarySection == .activity { viewModel.refreshActivity() }
            if viewModel.librarySection == .links { viewModel.refreshShares() }
            await viewModel.refreshDiskSpace()
        }
        .task(id: state.versionsPath) {
            if let loaded = state.versionsPath, !loaded.isEmpty {
                if viewModel.versionsLookupPath != loaded {
                    viewModel.versionsLookupPath = loaded
                }
                versionsCleared = false
            }
        }
        .onChange(of: viewModel.versionsLookupPath) { newValue in
            if !newValue.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                versionsCleared = false
            }
        }
    }

    // MARK: - Error banner

    private func errorBanner(_ message: String) -> some View {
        FoundryBanner(
            tone: .error,
            title: "Something went wrong",
            message: message,
            actionTitle: "Try again",
            action: {
                if viewModel.librarySection == .versions,
                   !viewModel.versionsLookupPath.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    viewModel.loadVersionsFromLookup()
                } else {
                    viewModel.refreshLibrary()
                }
            }
        )
        .padding(.horizontal, 16)
        .padding(.top, 12)
    }

    // MARK: - Sections

    @ViewBuilder
    private var sectionContent: some View {
        switch viewModel.librarySection {
        case .favourites:
            if state.loading && state.favorites.isEmpty {
                FoundrySkeletonList(rows: 4, leadingInset: 16)
            } else {
                favouritesSection
            }
        case .recent:
            if state.loading && state.recent.isEmpty {
                FoundrySkeletonList(rows: 4, leadingInset: 16)
            } else {
                recentSection
            }
        case .trash:
            if state.loading && state.trash.isEmpty {
                FoundrySkeletonList(rows: 4, leadingInset: 16)
            } else {
                trashSection
            }
        case .versions:
            versionsSection
        case .activity:
            activitySection
        case .links:
            linksSection
        }
    }

    // MARK: Activity

    @ViewBuilder
    private var activitySection: some View {
        if let activity = viewModel.activityState, !activity.entries.isEmpty {
            FoundryLedgerHeader(
                label: "Activity",
                trailing: "Newest first",
                leadingInset: 16,
                trailingInset: 16
            )
            ForEach(activity.entries, id: \.id) { entry in
                activityRow(entry)
            }
            activityFooter(activity)
        } else if viewModel.activityState?.loading ?? true {
            FoundrySkeletonList(rows: 4, leadingInset: 16)
        } else if viewModel.activityState?.unsupported == true {
            FoundryEmptyState(
                icon: "clock",
                tone: .rust,
                style: .inline,
                title: "Activity unavailable",
                message: ActivityWording.shared.unsupportedMessage
            )
        } else if let error = viewModel.activityState?.error {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .rust,
                style: .inline,
                title: "Couldn't load activity",
                message: error,
                primaryTitle: "Try again",
                primaryAction: { viewModel.refreshActivity() }
            )
        } else {
            FoundryEmptyState(
                icon: "clock",
                tone: .rust,
                style: .inline,
                title: "No activity yet",
                message: "Sign-ins and file changes appear here."
            )
        }
    }

    private func activityRow(_ entry: ActivityEntryDto) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text("\(entry.username) \(ActivityWording.shared.describe(entry: entry))")
                .font(.callout)
                .foregroundStyle(Color.foundryInk)
            Text("\(formatTimestamp(entry.ts)) · \(ActivityWording.shared.clientLabel(client: entry.client))")
                .font(FoundryType.mono(11.5, relativeTo: .caption))
                .foregroundStyle(Color.foundryInkSecondary)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay(alignment: .bottom) { FoundryRule() }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private func activityFooter(_ activity: ActivityUiState) -> some View {
        VStack(spacing: 8) {
            if let error = activity.error {
                Text(error)
                    .font(.footnote)
                    .foregroundStyle(Color.foundryDanger)
            }
            if activity.loadingOlder {
                ProgressView()
                    .tint(Color.foundryAccent)
            } else if activity.nextBefore != nil {
                Button("Show older") { viewModel.loadOlderActivity() }
                    .buttonStyle(.bordered)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(16)
    }

    // MARK: Links

    @ViewBuilder
    private var linksSection: some View {
        if let shares = viewModel.shareState, !shares.shares.isEmpty {
            FoundryLedgerHeader(
                label: "Links · \(shares.shares.count)",
                trailing: "Newest first",
                leadingInset: 16,
                trailingInset: 16
            )
            if let error = shares.error {
                Text(error)
                    .font(.footnote)
                    .foregroundStyle(Color.foundryDanger)
                    .padding(.horizontal, 16)
            }
            ForEach(shares.shares, id: \.id) { share in
                shareRow(share)
            }
        } else if viewModel.shareState?.loading ?? true {
            FoundrySkeletonList(rows: 4, leadingInset: 16)
        } else if viewModel.shareState?.unsupported == true {
            FoundryEmptyState(
                icon: "link",
                tone: .rust,
                style: .inline,
                title: "Links unavailable",
                message: ShareWording.shared.unsupportedMessage
            )
        } else if let error = viewModel.shareState?.error {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .rust,
                style: .inline,
                title: "Couldn't load links",
                message: error,
                primaryTitle: "Try again",
                primaryAction: { viewModel.refreshShares() }
            )
        } else {
            FoundryEmptyState(
                icon: "link",
                tone: .rust,
                style: .inline,
                title: "No links yet",
                message: "Create one from a file or folder's actions."
            )
        }
    }

    private func shareRow(_ share: ShareDto) -> some View {
        let title = ShareWording.shared.title(share: share)
        let summary = ShareWording.shared.summary(share: share, nowSeconds: Int64(Date().timeIntervalSince1970))
        // A nullable Kotlin Long, resolved as for `sizeBytes` in the trash rows.
        let expires = share.expiresAt
            .flatMap { Int64("\($0)") }
            .map { " · Expires \(formatTimestamp($0))" } ?? ""
        return HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                    .font(.callout)
                    .foregroundStyle(Color.foundryInk)
                Text(summary + expires)
                    .font(FoundryType.mono(11.5, relativeTo: .caption))
                    .foregroundStyle(Color.foundryInkSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            FoundryIconButton(
                systemImage: "trash",
                accessibilityLabel: "Revoke the link to \(title)",
                tint: .foundryDanger,
                iconSize: 15,
                pressedBackground: .foundryDangerTint,
                action: { revoking = share }
            )
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .overlay(alignment: .bottom) { FoundryRule() }
    }

    // MARK: Favourites

    @ViewBuilder
    private var favouritesSection: some View {
        if state.favorites.isEmpty {
            FoundryEmptyState(
                icon: "star",
                tone: .rust,
                style: .inline,
                title: "Nothing pinned yet",
                message: "Star a file or folder from its actions sheet and it will wait here.",
                primaryTitle: "Browse files",
                primaryAction: { viewModel.browseFilesFromEmptyState() }
            )
        } else {
            FoundryLedgerHeader(
                label: "Pinned · \(state.favorites.count)",
                trailing: "Tap to open",
                leadingInset: 16,
                trailingInset: 16
            )
            ForEach(state.favorites, id: \.self) { path in
                favouriteRow(path)
            }
        }
    }

    private func favouriteRow(_ path: String) -> some View {
        let name = foundryBasename(path)
        let parent = foundryParentPath(path)
        let kind = knownKind(path: path)
        return FoundrySimpleRow(
            kind: kind,
            name: name,
            metaLines: [parent.isEmpty ? "In root" : parent],
            onTap: { viewModel.openFromLibrary(path: path) }
        ) {
            FoundryIconButton(
                systemImage: "star.fill",
                accessibilityLabel: "Remove \(name) from favourites",
                tint: .foundryAccent,
                iconSize: 15,
                action: { viewModel.toggleFavorite(path: path, announce: true) }
            )
        }
    }

    // MARK: Recent

    @ViewBuilder
    private var recentSection: some View {
        if state.recent.isEmpty {
            FoundryEmptyState(
                icon: "clock",
                tone: .neutral,
                style: .inline,
                title: "No recent activity",
                message: "Files you open or edit appear here so you can get back to them quickly.",
                primaryTitle: "Browse files",
                primaryAction: { viewModel.browseFilesFromEmptyState() }
            )
        } else {
            FoundryLedgerHeader(
                label: "Recent · \(state.recent.count)",
                trailing: "Newest first",
                leadingInset: 16,
                trailingInset: 16
            )
            ForEach(state.recent, id: \.path) { entry in
                recentRow(entry)
            }
        }
    }

    private func recentRow(_ entry: RecentEntryDto) -> some View {
        let name = foundryBasename(entry.path)
        let loweredKind = entry.kind.lowercased()
        let isDirHint = loweredKind == "dir" || loweredKind == "folder" || loweredKind == "directory"
        let kind = knownKind(path: entry.path, isDirHint: isDirHint)
        let starred = state.favorites.contains(entry.path)
        let kindLabel: String
        if entry.kind.isEmpty {
            kindLabel = "File"
        } else {
            kindLabel = entry.kind.replacingOccurrences(of: "_", with: " ").capitalized
        }
        return FoundrySimpleRow(
            kind: kind,
            name: name,
            metaLines: ["\(kindLabel) · \(formatTimestamp(entry.ts))"],
            onTap: { viewModel.openFromLibrary(path: entry.path) }
        ) {
            FoundryIconButton(
                systemImage: starred ? "star.fill" : "star",
                accessibilityLabel: starred ? "Remove \(name) from favourites" : "Add \(name) to favourites",
                tint: starred ? .foundryAccent : .foundryInkTertiary,
                iconSize: 15,
                action: { viewModel.toggleFavorite(path: entry.path) }
            )
        }
    }

    // MARK: Trash

    @ViewBuilder
    private var trashSection: some View {
        if state.trash.isEmpty {
            FoundryEmptyState(
                icon: "trash",
                tone: .neutral,
                style: .inline,
                title: "Trash is empty",
                message: "Files deleted from the web UI wait here until you restore them or remove them for good.",
                primaryTitle: "Browse files",
                primaryAction: { viewModel.browseFilesFromEmptyState() }
            )
        } else {
            FoundryLedgerHeader(
                label: "In trash · \(state.trash.count)",
                trailing: "Restore or delete",
                leadingInset: 16,
                trailingInset: 16
            )
            HStack {
                FoundryButton(title: viewModel.selectedTrashIds == nil ? "Select" : "Done", variant: .text) {
                    viewModel.selectedTrashIds = viewModel.selectedTrashIds == nil ? [] : nil
                }
                Spacer()
                FoundryButton(title: "Empty trash", variant: .dangerText) {
                    viewModel.emptyTrashPrompt = state.trash.count
                }
                .disabled(viewModel.bulkBusy != nil)
            }
            ForEach(state.trash, id: \.id) { entry in
                trashRow(entry)
            }
        }
    }

    private func trashRow(_ entry: TrashEntryDto) -> some View {
        let name = foundryBasename(entry.originalPath)
        // `sizeBytes` is a nullable Kotlin Long; resolve it through its string value so this
        // compiles whether SKIE exports `Int64?` or `KotlinLong?`.
        let sizeText: String = entry.sizeBytes
            .flatMap { Int64("\($0)") }
            .map { formatBytes($0) } ?? formatBytes(0)
        let kind = FoundryFileKind.classify(name: name, isDir: entry.isDir, mimeType: nil)
        let meta = "\(entry.isDir ? "Folder" : sizeText) · Deleted \(formatTimestamp(entry.trashedAt))"
        let selected = viewModel.selectedTrashIds?.contains(entry.id)
        return FoundrySimpleRow(
            kind: kind,
            name: name,
            metaLines: [entry.originalPath, meta],
            tappable: selected != nil,
            onTap: { viewModel.toggleTrashSelection(entry.id) }
        ) {
            if let selected {
                Button {
                    viewModel.toggleTrashSelection(entry.id)
                } label: {
                    SelectionMark(selected: selected)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Select \(name)")
                .accessibilityAddTraits(selected ? [.isSelected] : [])
            } else {
            HStack(spacing: 0) {
                FoundryIconButton(
                    systemImage: "arrow.counterclockwise",
                    accessibilityLabel: "Restore \(name)",
                    tint: .foundryInk,
                    iconSize: 15,
                    action: { viewModel.restoreTrash(id: entry.id, originalPath: entry.originalPath) }
                )
                FoundryIconButton(
                    systemImage: "trash",
                    accessibilityLabel: "Delete \(name) forever",
                    tint: .foundryDanger,
                    iconSize: 15,
                    pressedBackground: .foundryDangerTint,
                    action: { viewModel.requestPurgeTrash(id: entry.id, originalPath: entry.originalPath) }
                )
            }
            }
        }
    }

    private var trashSelectionBar: some View {
        let count = viewModel.selectedTrashEntries.count
        return HStack {
            Text("\(count) selected")
                .font(FoundryType.mono(12, weight: .medium, relativeTo: .caption))
                .foregroundStyle(Color.foundryInkSecondary)
            Spacer()
            FoundryButton(title: "Select all", variant: .text) {
                viewModel.selectedTrashIds = Set(state.trash.map { $0.id })
            }
            FoundryButton(title: "Restore", variant: .primary) {
                viewModel.restorePrompt = viewModel.selectedTrashEntries
            }
            .disabled(count == 0 || viewModel.bulkBusy != nil)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .background(Color.foundrySurface)
        .confirmationDialog(
            "Restore items?",
            isPresented: restoreBinding,
            titleVisibility: .visible,
            presenting: viewModel.restorePrompt
        ) { entries in
            Button("Restore") { viewModel.restoreItems(entries, rename: false) }
            Button("Restore, renaming taken names") { viewModel.restoreItems(entries, rename: true) }
            Button("Cancel", role: .cancel) {}
        } message: { entries in
            Text("\(viewModel.itemCount(entries.count)) will return to where they were.")
        }
    }

    private var restoreBinding: Binding<Bool> {
        Binding(
            get: { viewModel.restorePrompt != nil },
            set: { if !$0 { viewModel.restorePrompt = nil } }
        )
    }

    private var emptyTrashBinding: Binding<Bool> {
        Binding(
            get: { viewModel.emptyTrashPrompt != nil },
            set: { if !$0 { viewModel.emptyTrashPrompt = nil } }
        )
    }

    // MARK: Versions

    @ViewBuilder
    private var versionsSection: some View {
        lookupRow
        versionsBody
    }

    private var canLoadVersions: Bool {
        !viewModel.versionsLookupPath.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !state.loading
    }

    private var lookupRow: some View {
        HStack(spacing: 8) {
            HStack(spacing: 8) {
                Image(systemName: "doc.text")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(versionsFieldFocused ? Color.foundryAccent : Color.foundryInkTertiary)
                    .accessibilityHidden(true)
                TextField(
                    "",
                    text: $viewModel.versionsLookupPath,
                    prompt: Text("/README.md").foregroundColor(Color.foundryInkTertiary)
                )
                .font(.subheadline)
                .foregroundStyle(Color.foundryInk)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.go)
                .focused($versionsFieldFocused)
                .onSubmit { viewModel.loadVersionsFromLookup() }
                .accessibilityLabel("File path")
            }
            .padding(.horizontal, 10)
            .frame(minHeight: FoundryMetrics.lookupHeight)
            .background(
                RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius, style: .continuous)
                    .fill(Color.foundrySurface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius, style: .continuous)
                    .stroke(versionsFieldFocused ? Color.foundryAccent : Color.foundryRule, lineWidth: versionsFieldFocused ? 1.5 : 1)
            )
            .background(
                RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius + 3, style: .continuous)
                    .stroke(Color.foundryAccentTint, lineWidth: versionsFieldFocused ? 3 : 0)
                    .padding(.horizontal, -3)
                    .padding(.vertical, -3)
            )

            Button {
                viewModel.loadVersionsFromLookup()
            } label: {
                ZStack {
                    if state.loading {
                        ProgressView()
                            .controlSize(.small)
                            .tint(Color.foundryOnAccent)
                    } else {
                        Text("Load")
                            .font(.subheadline.weight(.semibold))
                    }
                }
                .foregroundStyle(Color.foundryOnAccent)
                .frame(minWidth: 64, minHeight: FoundryMetrics.lookupHeight)
                .background(
                    RoundedRectangle(cornerRadius: FoundryMetrics.fieldRadius, style: .continuous)
                        .fill(Color.foundryAccent)
                )
                .opacity(canLoadVersions ? 1 : 0.4)
            }
            .buttonStyle(FoundryTactileButtonStyle())
            .disabled(!canLoadVersions)
            .accessibilityLabel(state.loading ? "Loading version history" : "Load version history")
        }
        .padding(.horizontal, 16)
        .padding(.top, 12)
        .padding(.bottom, 4)
    }

    @ViewBuilder
    private var versionsBody: some View {
        let loadedPath = state.versionsPath
        let showLoaded = !versionsCleared && loadedPath != nil

        if state.loading && state.versions.isEmpty {
            FoundrySkeletonList(rows: 4, leadingInset: 16)
        } else if showLoaded, let path = loadedPath {
            if state.versions.isEmpty {
                FoundryEmptyState(
                    icon: "clock.arrow.circlepath",
                    tone: .neutral,
                    style: .inline,
                    title: "No earlier versions",
                    message: "Only the current copy of \(path) is on record. Restore points appear here after edits from any device.",
                    primaryTitle: "Choose another file",
                    primaryAction: {
                        versionsCleared = true
                        viewModel.versionsLookupPath = ""
                        versionsFieldFocused = true
                    }
                )
            } else {
                FoundryLedgerHeader(
                    label: "History · \(state.versions.count)",
                    trailing: path,
                    leadingInset: 16,
                    trailingInset: 16
                )
                // The server lists prior copies only, so none of these is the current file.
                ForEach(state.versions, id: \.id) { version in
                    versionRow(version)
                }
            }
        } else {
            FoundryEmptyState(
                icon: "clock.arrow.circlepath",
                tone: .rust,
                style: .inline,
                title: "See what changed",
                message: "Pick a file from Files or enter its path above to load earlier versions. The current file is never replaced without a restore step.",
                primaryTitle: "Pick from Files",
                primaryAction: { viewModel.browseFilesFromEmptyState() }
            )
        }
    }

    private func versionRow(_ version: VersionDto) -> some View {
        HStack(alignment: .center, spacing: 12) {
            Text("v\(version.version)")
                .font(FoundryType.display(25, weight: .semibold, relativeTo: .title3))
                .foregroundStyle(Color.foundryInk)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .frame(width: 48, alignment: .leading)
                .accessibilityLabel("Version \(version.version)")

            VStack(alignment: .leading, spacing: 3) {
                Text(formatBytes(version.sizeBytes))
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Color.foundryInk)
                Text(formatTimestamp(version.createdAt))
                    .font(FoundryType.mono(11.5, relativeTo: .caption))
                    .foregroundStyle(Color.foundryInkSecondary)
                    .lineLimit(1)
                    .truncationMode(.middle)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Button {
                viewModel.requestRestoreVersion(id: version.id, version: version.version, path: version.path)
            } label: {
                Text("Restore")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Color.foundryAccent)
                    .frame(minWidth: 44, minHeight: 44)
                    .padding(.horizontal, 4)
                    .contentShape(Rectangle())
            }
            .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 10))
            .accessibilityLabel("Restore version \(version.version)")
        }
        .padding(.leading, 16)
        .padding(.trailing, 8)
        .padding(.vertical, 10)
        .frame(minHeight: 64)
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }

    // MARK: - Helpers

    /// Best-effort kind for a Library path: uses the loaded listing when available, then
    /// falls back to the file name / MIME-less classification.
    private func knownKind(path: String, isDirHint: Bool = false) -> FoundryFileKind {
        let normalized = foundryNormalizedPath(path)
        if let item = viewModel.browseState.items.first(where: { foundryNormalizedPath($0.path) == normalized }) {
            return FoundryFileKind.classify(name: item.name, isDir: item.isDir, mimeType: item.mimeType)
        }
        return FoundryFileKind.classify(name: foundryBasename(path), isDir: isDirHint, mimeType: nil)
    }
}
