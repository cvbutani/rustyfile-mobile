import Foundation
import SwiftUI
import UIKit
import Shared

struct ContentView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        NavigationStack {
            if viewModel.session == nil {
                LoginView(viewModel: viewModel)
            } else {
                BrowseView(viewModel: viewModel)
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
        .task { await viewModel.observeBrowseState() }
        .sheet(item: $viewModel.editor) { _ in
            EditorView(viewModel: viewModel)
        }
        .fullScreenCover(item: $viewModel.imagePreview) { _ in
            ImagePreviewView(viewModel: viewModel)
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
                onTap: { viewModel.onSearchHitTap($0) }
            )
        } else {
            EntryListView(
                items: state.items,
                nextCursor: state.nextCursor,
                loadingMore: state.loadingMore,
                onTap: { viewModel.onEntryTap($0) },
                onLoadMore: { viewModel.loadMore() }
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

private struct EntryListView: View {
    let items: [FileEntryDto]
    let nextCursor: String?
    let loadingMore: Bool
    let onTap: (FileEntryDto) -> Void
    let onLoadMore: () -> Void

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
                }
            }
            .listStyle(.plain)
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
