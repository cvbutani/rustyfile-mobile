import Foundation
import Shared
import SwiftUI
import UIKit
import UniformTypeIdentifiers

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
            systemImage: "folder.badge.gearshape",
            title: "Move to…",
            subtitle: "Choose a destination folder"
        ) {
            dismissThen { viewModel.requestMove(target.fileEntry) }
        }

        FoundryActionRow(
            systemImage: "link",
            title: "Share link",
            subtitle: "Anyone with the link can view and download"
        ) {
            dismissThen { viewModel.requestShare(path: target.path, name: target.name) }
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

// MARK: - Share link

struct ShareRequest: Identifiable {
    let path: String
    let name: String
    var id: String { path }
}

/// Creates a share link and copies it. The address cannot be asked for again.
struct ShareLinkSheet: View {
    @ObservedObject var viewModel: AppViewModel
    let request: ShareRequest

    @State private var password = ""
    @State private var expiresInHours: Int32 = 0
    @State private var downloadLimit = ""

    private var creating: Bool { viewModel.shareState?.creating ?? false }

    var body: some View {
        NavigationStack {
            Form {
                if let link = viewModel.shareState?.createdLink {
                    Section {
                        Text(link)
                            .font(FoundryType.mono(12, relativeTo: .caption))
                            .textSelection(.enabled)
                        Button("Copy link") {
                            // Kept off other devices: whoever holds the link can open the files.
                            UIPasteboard.general.setItems(
                                [[UTType.plainText.identifier: link]],
                                options: [.localOnly: true]
                            )
                            viewModel.postNotice("Link copied")
                            viewModel.shareRequest = nil
                        }
                    } footer: {
                        Text("Anyone with this link can view and download. Copy it now: it cannot be shown again.")
                    }
                } else {
                    Section {
                        SecureField("Password (optional)", text: $password)
                            .textContentType(.newPassword)
                        Picker("Expires after", selection: $expiresInHours) {
                            Text("Never").tag(Int32(0))
                            Text("1 day").tag(Int32(24))
                            Text("7 days").tag(Int32(168))
                            Text("30 days").tag(Int32(720))
                        }
                        TextField("Download limit (optional)", text: $downloadLimit)
                            .keyboardType(.numberPad)
                    }
                    Section {
                        Button(creating ? "Creating…" : "Create link") {
                            viewModel.createShare(
                                path: request.path,
                                password: password,
                                expiresInHours: expiresInHours,
                                downloadLimit: downloadLimit
                            )
                        }
                        .disabled(creating)
                    } footer: {
                        if let error = viewModel.shareState?.createError {
                            Text(error).foregroundStyle(Color.foundryDanger)
                        }
                    }
                }
            }
            .navigationTitle("Share \(request.name)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") { viewModel.shareRequest = nil }
                }
            }
        }
    }
}

