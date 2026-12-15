import AVKit
import Foundation
import SwiftUI
import UIKit
import UniformTypeIdentifiers
import Shared

struct ContentView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        NavigationStack {
            if viewModel.session == nil {
                LoginView(viewModel: viewModel)
            } else {
                BrowseView(viewModel: viewModel)
                    .navigationDestination(isPresented: $viewModel.showingLibrary) {
                        LibraryView(viewModel: viewModel)
                    }
            }
        }
    }
}

private struct LoginView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("RustyFile")
                .font(.largeTitle.bold())
            Text("Connect to your server")
                .font(.headline)
                .foregroundStyle(.tint)

            TextField(
                "Server URL",
                text: Binding(
                    get: { viewModel.loginState.serverUrl },
                    set: { viewModel.onServerUrlChange($0) }
                )
            )
            .textFieldStyle(.roundedBorder)
            .keyboardType(.URL)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()

            SecureField(
                "API token",
                text: Binding(
                    get: { viewModel.loginState.token },
                    set: { viewModel.onTokenChange($0) }
                )
            )
            .textFieldStyle(.roundedBorder)

            if let error = viewModel.loginState.error {
                Text(error)
                    .font(.footnote)
                    .foregroundStyle(.red)
            }

            Button {
                viewModel.connect()
            } label: {
                Text(viewModel.loginState.connecting ? "CONNECTING..." : "CONNECT")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .disabled(!viewModel.loginState.canConnect)

            Text("Create a token in the RustyFile web UI: Settings → API Tokens.")
                .font(.footnote)
                .foregroundStyle(.secondary)

            Spacer()
        }
        .padding(24)
        .navigationTitle("Connect")
        .task { await viewModel.observeLoginState() }
    }
}

private struct BrowseView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        let state = viewModel.browseState
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 12) {
                Button("Up") { viewModel.up() }
                    .disabled(state.path.isEmpty)
                Button("Refresh") { viewModel.refresh() }
                Spacer()
                Button("Disconnect", role: .destructive) { viewModel.disconnect() }
            }
            .padding(.horizontal, 16)

            breadcrumbs(state.breadcrumbs)

            searchField

            if let notice = viewModel.notice {
                NoticeBanner(message: notice, onDismiss: { viewModel.clearNotice() })
            }

            if !viewModel.uploads.isEmpty {
                UploadsPanel(
                    uploads: viewModel.uploads,
                    onRetry: { viewModel.retryUpload(id: $0) },
                    onRemove: { viewModel.removeUpload(id: $0) }
                )
            }

            if let error = state.error {
                Text(error)
                    .font(.footnote)
                    .foregroundStyle(.red)
                    .padding(.horizontal, 16)
            }

            content(for: state)
        }
        .padding(.top, 8)
        .navigationTitle("Browse")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                Button("Upload") {
                    viewModel.presentUploadImporter()
                }
                Button("New folder") {
                    viewModel.requestNewFolder()
                }
                Button("Library") {
                    viewModel.openLibrary()
                }
            }
        }
        .task {
            viewModel.refresh()
            await viewModel.observeBrowseState()
        }
        .task { await viewModel.observeUploads() }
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
        .sheet(item: $viewModel.editor) { _ in
            EditorView(viewModel: viewModel)
        }
        .fullScreenCover(item: $viewModel.imagePreview) { _ in
            ImagePreviewView(viewModel: viewModel)
        }
        .fullScreenCover(item: $viewModel.mediaPlayer) { _ in
            MediaPlayerView(viewModel: viewModel)
        }
        .alert(
            viewModel.namePrompt?.title ?? "",
            isPresented: Binding(
                get: { viewModel.namePrompt != nil },
                set: { isPresented in
                    if !isPresented {
                        viewModel.cancelNamePrompt()
                    }
                }
            )
        ) {
            TextField(
                viewModel.namePrompt?.fieldLabel ?? "Name",
                text: Binding(
                    get: { viewModel.namePromptText },
                    set: { viewModel.namePromptText = $0 }
                )
            )
            Button(viewModel.namePrompt?.confirmTitle ?? "OK") {
                viewModel.confirmNamePrompt()
            }
            Button("Cancel", role: .cancel) {
                viewModel.cancelNamePrompt()
            }
        }
        .alert(item: $viewModel.deletePrompt) { prompt in
            Alert(
                title: Text("Move to trash?"),
                message: Text("“\(prompt.path)” can be restored from the Library’s Trash tab."),
                primaryButton: .destructive(Text("Delete")) {
                    viewModel.confirmDeletePrompt(prompt)
                },
                secondaryButton: .cancel(Text("Cancel")) {
                    viewModel.cancelDeletePrompt()
                }
            )
        }
    }

    private func breadcrumbs(_ crumbs: [Breadcrumb]) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                ForEach(crumbs.indices, id: \.self) { index in
                    Button(crumbs[index].name) {
                        viewModel.open(path: crumbs[index].path)
                    }
                    .font(.footnote.weight(.semibold))
                    .buttonStyle(.borderless)
                    if index < crumbs.count - 1 {
                        Text("/")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }

    private var searchField: some View {
        HStack(spacing: 8) {
            TextField(
                "Search files…",
                text: Binding(
                    get: { viewModel.browseState.searchQuery },
                    set: { viewModel.onSearchQueryChange($0) }
                )
            )
            .textFieldStyle(.roundedBorder)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()

            if !viewModel.browseState.searchQuery.isEmpty {
                Button("Clear") {
                    viewModel.clearSearch()
                }
                .font(.footnote)
            }
        }
        .padding(.horizontal, 16)
    }

    @ViewBuilder
    private func content(for state: BrowseUiState) -> some View {
        if state.loading {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let results = state.searchResults {
            SearchResultsView(
                results: results,
                searching: state.searching,
                onTap: { viewModel.onSearchHitTap($0) },
                onRename: { viewModel.requestRename(path: $0.path, name: $0.name) },
                onDelete: { viewModel.requestDelete(path: $0.path) },
                onDownload: { viewModel.download(path: $0.path) },
                onDownloadArchive: { viewModel.downloadArchive(path: $0.path, name: $0.name) },
                onExtract: { viewModel.extractArchive(path: $0.path) }
            )
        } else {
            EntryListView(
                items: state.items,
                nextCursor: state.nextCursor,
                loadingMore: state.loadingMore,
                onTap: { viewModel.onEntryTap($0) },
                onLoadMore: { viewModel.loadMore() },
                onRename: { viewModel.requestRename(path: $0.path, name: $0.name) },
                onDelete: { viewModel.requestDelete(path: $0.path) },
                onDownload: { viewModel.download(path: $0.path) },
                onDownloadArchive: { viewModel.downloadArchive(path: $0.path, name: $0.name) },
                onExtract: { viewModel.extractArchive(path: $0.path) }
            )
        }
    }
}

private struct NoticeBanner: View {
    let message: String
    let onDismiss: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Text(message)
                .font(.footnote)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button("OK", action: onDismiss)
                .font(.footnote.weight(.semibold))
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color(uiColor: .secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 8))
        .padding(.horizontal, 16)
    }
}

private struct UploadsPanel: View {
    let uploads: [UploadTask]
    let onRetry: (String) -> Void
    let onRemove: (String) -> Void

    var body: some View {
        Group {
            if uploads.count <= 2 {
                rows
            } else {
                ScrollView {
                    rows
                }
                .frame(maxHeight: 190)
            }
        }
    }

    private var rows: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(uploads, id: \.id) { task in
                UploadRow(
                    task: task,
                    onRetry: { onRetry(task.id) },
                    onRemove: { onRemove(task.id) }
                )
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 4)
    }
}

private struct UploadRow: View {
    let task: UploadTask
    let onRetry: () -> Void
    let onRemove: () -> Void

    var body: some View {
        // Avoid comparing Kotlin enum values directly in Swift: derive the visible state
        // from `String(describing:)`, which works whether SKIE exports UploadState as a
        // Swift enum or a Kotlin class wrapper.
        let stateText = uploadStateLabel(task.state)
        let rawState = String(describing: task.state).lowercased()
        let isFailed = rawState.contains("failed")
        let progress = max(0, min(1, Double(task.progress)))

        VStack(alignment: .leading, spacing: 3) {
            HStack(spacing: 8) {
                Text(task.filename)
                    .font(.footnote.weight(.medium))
                    .lineLimit(1)
                    .truncationMode(.middle)
                Spacer(minLength: 4)
                Text("\(Int((progress * 100).rounded(.down)))%")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(.secondary)
                Text(stateText)
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(isFailed ? Color.red : Color.secondary)
            }
            ProgressView(value: progress)
                .tint(isFailed ? Color.red : Color.accentColor)
            HStack(spacing: 8) {
                Text("\(formatBytes(task.uploadedBytes)) / \(formatBytes(task.totalBytes))")
                    .font(.caption2.monospacedDigit())
                    .foregroundStyle(.secondary)
                Spacer()
                if isFailed {
                    Button("Retry", action: onRetry)
                        .font(.caption.weight(.semibold))
                        .buttonStyle(.borderless)
                }
                Button("Remove", role: .destructive, action: onRemove)
                    .font(.caption.weight(.semibold))
                    .buttonStyle(.borderless)
            }
            if let error = task.error, !error.isEmpty {
                Text(error)
                    .font(.caption2)
                    .foregroundStyle(.red)
                    .lineLimit(2)
            }
        }
        .padding(.vertical, 4)
        .padding(.horizontal, 8)
        .background(Color(uiColor: .secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}

private func uploadStateLabel(_ state: UploadState) -> String {
    let raw = String(describing: state).lowercased()
    if raw.contains("uploading") { return "Uploading" }
    if raw.contains("queued") { return "Queued" }
    if raw.contains("paused") { return "Paused" }
    if raw.contains("completed") { return "Completed" }
    if raw.contains("failed") { return "Failed" }
    if raw.contains("cancel") { return "Canceled" }
    return String(describing: state)
}

private struct EntryListView: View {
    let items: [FileEntryDto]
    let nextCursor: String?
    let loadingMore: Bool
    let onTap: (FileEntryDto) -> Void
    let onLoadMore: () -> Void
    let onRename: (FileEntryDto) -> Void
    let onDelete: (FileEntryDto) -> Void
    let onDownload: (FileEntryDto) -> Void
    let onDownloadArchive: (FileEntryDto) -> Void
    let onExtract: (FileEntryDto) -> Void

    var body: some View {
        if items.isEmpty {
            Text("Empty directory")
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            List {
                ForEach(items, id: \.path) { entry in
                    Button {
                        onTap(entry)
                    } label: {
                        EntryRow(
                            name: entry.name,
                            isDir: entry.isDir,
                            size: entry.size,
                            mime: entry.mimeType,
                            subtitle: nil
                        )
                    }
                    .buttonStyle(.plain)
                    .contextMenu {
                        EntryActionMenu(
                            name: entry.name,
                            isDir: entry.isDir,
                            onRename: { onRename(entry) },
                            onDelete: { onDelete(entry) },
                            onDownload: { onDownload(entry) },
                            onDownloadArchive: { onDownloadArchive(entry) },
                            onExtract: { onExtract(entry) }
                        )
                    }
                    .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                        Button(role: .destructive) {
                            onDelete(entry)
                        } label: {
                            Label("Delete", systemImage: "trash")
                        }
                        Button {
                            onRename(entry)
                        } label: {
                            Label("Rename", systemImage: "pencil")
                        }
                    }
                    .swipeActions(edge: .leading, allowsFullSwipe: false) {
                        if entry.isDir {
                            Button {
                                onDownloadArchive(entry)
                            } label: {
                                Label("ZIP", systemImage: "doc.zipper")
                            }
                            .tint(.blue)
                        } else {
                            Button {
                                onDownload(entry)
                            } label: {
                                Label("Download", systemImage: "arrow.down.circle")
                            }
                            .tint(.blue)
                        }
                    }
                }
                if nextCursor != nil {
                    Button {
                        onLoadMore()
                    } label: {
                        HStack {
                            Spacer()
                            if loadingMore {
                                ProgressView()
                                Text("Loading…")
                                    .font(.footnote)
                                    .foregroundStyle(.secondary)
                            } else {
                                Text("Load more")
                                    .font(.footnote.weight(.semibold))
                            }
                            Spacer()
                        }
                    }
                    .buttonStyle(.plain)
                    .disabled(loadingMore)
                }
            }
            .listStyle(.plain)
        }
    }
}

private struct SearchResultsView: View {
    let results: [SearchHitDto]
    let searching: Bool
    let onTap: (SearchHitDto) -> Void
    let onRename: (SearchHitDto) -> Void
    let onDelete: (SearchHitDto) -> Void
    let onDownload: (SearchHitDto) -> Void
    let onDownloadArchive: (SearchHitDto) -> Void
    let onExtract: (SearchHitDto) -> Void

    var body: some View {
        if searching && results.isEmpty {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if results.isEmpty {
            Text("No results")
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            List {
                if searching {
                    HStack(spacing: 8) {
                        ProgressView()
                        Text("Searching…")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                ForEach(results, id: \.path) { hit in
                    Button {
                        onTap(hit)
                    } label: {
                        EntryRow(
                            name: hit.name,
                            isDir: hit.isDir,
                            size: hit.size,
                            mime: hit.mimeType,
                            subtitle: hit.path
                        )
                    }
                    .buttonStyle(.plain)
                    .contextMenu {
                        EntryActionMenu(
                            name: hit.name,
                            isDir: hit.isDir,
                            onRename: { onRename(hit) },
                            onDelete: { onDelete(hit) },
                            onDownload: { onDownload(hit) },
                            onDownloadArchive: { onDownloadArchive(hit) },
                            onExtract: { onExtract(hit) }
                        )
                    }
                    .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                        Button(role: .destructive) {
                            onDelete(hit)
                        } label: {
                            Label("Delete", systemImage: "trash")
                        }
                        Button {
                            onRename(hit)
                        } label: {
                            Label("Rename", systemImage: "pencil")
                        }
                    }
                }
            }
            .listStyle(.plain)
        }
    }
}

private func isExtractableArchiveName(_ name: String) -> Bool {
    let lower = name.lowercased()
    return lower.hasSuffix(".zip") || lower.hasSuffix(".tar.gz") || lower.hasSuffix(".tgz")
}

private struct EntryActionMenu: View {
    let name: String
    let isDir: Bool
    let onRename: () -> Void
    let onDelete: () -> Void
    let onDownload: () -> Void
    let onDownloadArchive: () -> Void
    let onExtract: () -> Void

    var body: some View {
        Button {
            onRename()
        } label: {
            Label("Rename", systemImage: "pencil")
        }
        Button(role: .destructive) {
            onDelete()
        } label: {
            Label("Delete", systemImage: "trash")
        }
        if isDir {
            Button {
                onDownloadArchive()
            } label: {
                Label("Download ZIP", systemImage: "doc.zipper")
            }
        } else {
            Button {
                onDownload()
            } label: {
                Label("Download", systemImage: "arrow.down.circle")
            }
        }
        if isExtractableArchiveName(name) {
            Button {
                onExtract()
            } label: {
                Label("Extract here", systemImage: "archivebox")
            }
        }
    }
}

private struct EntryRow: View {
    let name: String
    let isDir: Bool
    let size: Int64
    let mime: String?
    let subtitle: String?

    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            Text(isDir ? "DIR" : "FILE")
                .font(.caption2.monospaced().weight(.semibold))
                .foregroundStyle(isDir ? Color.accentColor : Color.secondary)
                .frame(width: 38, alignment: .leading)

            VStack(alignment: .leading, spacing: 2) {
                Text(name)
                    .lineLimit(1)
                if let mime = mime, !mime.isEmpty {
                    Text(mime)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                if let subtitle = subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
            }

            Spacer(minLength: 8)

            if !isDir {
                Text(formatBytes(size))
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 2)
        .contentShape(Rectangle())
    }
}

private func formatBytes(_ bytes: Int64) -> String {
    if bytes < 1024 { return "\(bytes) B" }
    let units = ["KB", "MB", "GB", "TB"]
    var value = Double(bytes)
    var unit = -1
    repeat {
        value /= 1024
        unit += 1
    } while value >= 1024 && unit < units.count - 1
    let formatted = value >= 10 ? String(Int(value)) : String(format: "%.1f", value)
    return "\(formatted) \(units[unit])"
}

private struct EditorView: View {
    @ObservedObject var viewModel: AppViewModel

    private var saveDisabled: Bool {
        guard let editor = viewModel.editor else { return true }
        return editor.loading || editor.saving
    }

    var body: some View {
        NavigationStack {
            Group {
                if let editor = viewModel.editor {
                    VStack(alignment: .leading, spacing: 8) {
                        if let error = editor.error {
                            Text(error)
                                .font(.footnote)
                                .foregroundStyle(.red)
                                .padding(.horizontal, 12)
                        }
                        if editor.loading {
                            ProgressView()
                                .frame(maxWidth: .infinity, maxHeight: .infinity)
                        } else {
                            TextEditor(
                                text: Binding(
                                    get: { viewModel.editor?.content ?? "" },
                                    set: { viewModel.updateEditorContent($0) }
                                )
                            )
                            .font(.system(.body, design: .monospaced))
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .padding(.horizontal, 8)
                        }
                    }
                    .padding(.top, 8)
                } else {
                    EmptyView()
                }
            }
            .navigationTitle(viewModel.editor?.path ?? "Editor")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Back") {
                        viewModel.closeEditor()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(viewModel.editor?.saving == true ? "Saving…" : "Save") {
                        viewModel.saveEditor()
                    }
                    .disabled(saveDisabled)
                }
            }
        }
    }
}

private struct ImagePreviewView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button("Back") {
                    viewModel.closeImagePreview()
                }
                Spacer()
                Text(viewModel.imagePreview?.path ?? "")
                    .font(.footnote)
                    .lineLimit(1)
                    .truncationMode(.middle)
                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)

            if let preview = viewModel.imagePreview {
                if let error = preview.error {
                    Text(error)
                        .font(.footnote)
                        .foregroundStyle(.red)
                        .padding(16)
                    Spacer()
                } else if preview.loading {
                    ProgressView()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if let data = preview.data, let image = UIImage(data: data) {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .padding(8)
                } else {
                    Text("Cannot decode image")
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            } else {
                Spacer()
            }
        }
        .background(Color(uiColor: .systemBackground))
    }
}

private struct MediaPlayerView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button("Back") {
                    viewModel.closeMediaPlayer()
                }
                Spacer()
                VStack(spacing: 2) {
                    Text(viewModel.mediaPlayer?.path ?? "")
                        .font(.footnote)
                        .lineLimit(1)
                        .truncationMode(.middle)
                    if let media = viewModel.mediaPlayer {
                        Text(media.isVideo ? "Video" : "Audio")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)

            if let media = viewModel.mediaPlayer {
                if let error = media.error {
                    VStack(spacing: 12) {
                        Text(error)
                            .font(.footnote)
                            .foregroundStyle(.red)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 16)
                        Button("Try again") {
                            viewModel.retryMediaPlayer()
                        }
                        .buttonStyle(.borderedProminent)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if media.loading || media.url == nil {
                    ProgressView()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if let player = viewModel.activePlayer {
                    VideoPlayer(player: player)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    Text("Player unavailable")
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            } else {
                Spacer()
            }
        }
        .background(Color(uiColor: .systemBackground))
        .onDisappear {
            viewModel.cleanupMediaPlayerOnDismiss()
        }
    }
}

private struct LibraryView: View {
    @ObservedObject var viewModel: AppViewModel
    @State private var tab = 0
    @State private var versionsPath = ""

    var body: some View {
        let state = viewModel.libraryState
        VStack(spacing: 8) {
            Picker("Section", selection: $tab) {
                Text("Favorites").tag(0)
                Text("Recent").tag(1)
                Text("Trash").tag(2)
                Text("Versions").tag(3)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)

            if let stats = state.stats {
                storageStats(stats)
            }

            if let error = state.error {
                Text(error)
                    .font(.footnote)
                    .foregroundStyle(.red)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16)
            }

            if state.loading {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                switch tab {
                case 0:
                    favoritesTab(state)
                case 1:
                    recentTab(state)
                case 2:
                    trashTab(state)
                default:
                    versionsTab(state)
                }
            }
        }
        .padding(.top, 8)
        .navigationTitle("Library")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if versionsPath.isEmpty {
                versionsPath = viewModel.libraryState.versionsPath ?? ""
            }
            viewModel.refreshLibrary()
        }
        .task { await viewModel.observeLibraryState() }
        .alert(item: $viewModel.libraryPrompt) { prompt in
            alert(for: prompt)
        }
    }

    private func alert(for prompt: LibraryPrompt) -> Alert {
        let confirmAction = { viewModel.confirmLibraryPrompt(prompt) }
        let primary: Alert.Button = prompt.confirmIsDestructive
            ? Alert.Button.destructive(Text(prompt.confirmTitle), action: confirmAction)
            : Alert.Button.default(Text(prompt.confirmTitle), action: confirmAction)
        return Alert(
            title: Text(prompt.title),
            message: Text(prompt.message),
            primaryButton: primary,
            secondaryButton: .cancel(Text("Cancel")) {
                viewModel.cancelLibraryPrompt()
            }
        )
    }

    @ViewBuilder
    private func favoritesTab(_ state: LibraryUiState) -> some View {
        if state.favorites.isEmpty {
            emptyLabel("No favorites yet")
        } else {
            List {
                ForEach(state.favorites, id: \.self) { path in
                    HStack(spacing: 8) {
                        Button {
                            viewModel.openFromLibrary(path: path)
                        } label: {
                            PathRow(path: path, subtitle: nil)
                        }
                        .buttonStyle(.plain)

                        Button("Unstar") {
                            viewModel.toggleFavorite(path: path)
                        }
                        .font(.footnote.weight(.semibold))
                        .buttonStyle(.borderless)
                    }
                }
            }
            .listStyle(.plain)
        }
    }

    @ViewBuilder
    private func recentTab(_ state: LibraryUiState) -> some View {
        if state.recent.isEmpty {
            emptyLabel("No recent files")
        } else {
            List {
                ForEach(state.recent, id: \.path) { entry in
                    HStack(spacing: 8) {
                        Button {
                            viewModel.openFromLibrary(path: entry.path)
                        } label: {
                            PathRow(
                                path: entry.path,
                                subtitle: "\(entry.kind) · \(formatTimestamp(entry.ts))"
                            )
                        }
                        .buttonStyle(.plain)

                        Button(state.favorites.contains(entry.path) ? "Unstar" : "Star") {
                            viewModel.toggleFavorite(path: entry.path)
                        }
                        .font(.footnote.weight(.semibold))
                        .buttonStyle(.borderless)
                    }
                }
            }
            .listStyle(.plain)
        }
    }

    @ViewBuilder
    private func trashTab(_ state: LibraryUiState) -> some View {
        if state.trash.isEmpty {
            emptyLabel("Trash is empty")
        } else {
            List {
                ForEach(state.trash, id: \.id) { entry in
                    HStack(spacing: 8) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(entry.originalPath)
                                .lineLimit(1)
                                .truncationMode(.middle)
                            Text("\(trashKindLabel(entry)) · \(formatTimestamp(entry.trashedAt))")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        Spacer(minLength: 4)
                        Button("Restore") {
                            viewModel.restoreTrash(id: entry.id, originalPath: entry.originalPath)
                        }
                        .font(.footnote.weight(.semibold))
                        .buttonStyle(.borderless)

                        Button("Delete", role: .destructive) {
                            viewModel.requestPurgeTrash(id: entry.id, originalPath: entry.originalPath)
                        }
                        .font(.footnote.weight(.semibold))
                        .buttonStyle(.borderless)
                    }
                }
            }
            .listStyle(.plain)
        }
    }

    @ViewBuilder
    private func versionsTab(_ state: LibraryUiState) -> some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                TextField("File path", text: $versionsPath)
                    .textFieldStyle(.roundedBorder)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                Button("Load") {
                    let trimmed = versionsPath.trimmingCharacters(in: .whitespacesAndNewlines)
                    viewModel.loadVersions(path: trimmed)
                }
                .font(.footnote.weight(.semibold))
                .disabled(versionsPath.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
            .padding(.horizontal, 16)

            if state.versions.isEmpty {
                if let loadedPath = state.versionsPath {
                    emptyLabel("No versions for \(loadedPath)")
                } else {
                    emptyLabel("Enter a file path to load versions")
                }
            } else {
                List {
                    ForEach(state.versions, id: \.id) { version in
                        HStack(spacing: 8) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("v\(version.version) · \(formatBytes(version.sizeBytes))")
                                    .font(.footnote.weight(.medium))
                                Text("\(version.path) · \(formatTimestamp(version.createdAt))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                                    .truncationMode(.middle)
                            }
                            Spacer(minLength: 4)
                            Button("Restore") {
                                viewModel.requestRestoreVersion(
                                    id: version.id,
                                    version: version.version,
                                    path: version.path
                                )
                            }
                            .font(.footnote.weight(.semibold))
                            .buttonStyle(.borderless)
                        }
                    }
                }
                .listStyle(.plain)
            }
        }
    }

    private func storageStats(_ stats: SystemStatsDto) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 6) {
                Text("\(stats.files) files")
                Text("·")
                Text(formatBytes(stats.totalBytes))
            }
            .font(.caption.weight(.medium))
            HStack(spacing: 6) {
                Text("Trash \(stats.trashEntries) · \(formatBytes(stats.trashBytes))")
                Text("·")
                Text("Versions \(stats.versionEntries) · \(formatBytes(stats.versionsBytes))")
            }
            .font(.caption2)
            .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16)
    }

    private func emptyLabel(_ text: String) -> some View {
        Text(text)
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .multilineTextAlignment(.center)
            .padding(16)
    }
}

private struct PathRow: View {
    let path: String
    let subtitle: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(path)
                .lineLimit(1)
                .truncationMode(.middle)
            if let subtitle = subtitle, !subtitle.isEmpty {
                Text(subtitle)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }
}

private func trashKindLabel(_ entry: TrashEntryDto) -> String {
    if entry.isDir { return "DIR" }
    // `sizeBytes` is a nullable Kotlin Long; formatting through Optional.map keeps
    // this independent of whether SKIE exports it as Int64? or KotlinLong?.
    if let size = entry.sizeBytes.map({ "\($0) B" }) {
        return size
    }
    return "FILE"
}

private func formatTimestamp(_ seconds: Int64) -> String {
    let date = Date(timeIntervalSince1970: TimeInterval(seconds))
    return DateFormatter.localizedString(from: date, dateStyle: .medium, timeStyle: .short)
}
