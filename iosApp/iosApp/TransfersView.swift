import Foundation
import Shared
import SwiftUI

struct TransfersView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var gutter: CGFloat { isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter }

    var body: some View {
        let uploading = viewModel.uploadingUploads
        let failed = viewModel.failedUploads
        let completed = viewModel.completedUploads
        let others = viewModel.otherUploads
        let downloading = viewModel.activeDownloads
        let failedDownloads = viewModel.failedDownloads
        let completedDownloads = viewModel.completedDownloads
        let activeCount = uploading.count + downloading.count
        let attentionCount = failed.count + others.count + failedDownloads.count
        let finishedCount = completed.count + completedDownloads.count
        let isEmpty = viewModel.uploads.isEmpty && viewModel.downloads.isEmpty

        VStack(spacing: 0) {
            if !isEmpty {
                FoundryTransferSummaryStrip(
                    active: activeCount,
                    attention: attentionCount,
                    finished: finishedCount
                )
                .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
                .padding(.horizontal, gutter)
                .padding(.bottom, 2)
            }

            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    if isEmpty {
                        FoundryEmptyState(
                            icon: "arrow.up.arrow.down",
                            tone: .rust,
                            style: .screen,
                            title: "Queue is clear",
                            message: "Uploads and downloads you start from Files show up here. Interrupted uploads resume from the last chunk.",
                            primaryTitle: "Browse files",
                            primaryAction: { viewModel.browseFilesFromEmptyState() },
                            horizontalActions: isRegular
                        )
                        .padding(.top, isRegular ? 24 : 12)
                    } else {
                        if !uploading.isEmpty {
                            FoundrySectionHeader(
                                title: "Uploading",
                                trailing: uploading.count == 1 ? "1 active" : "\(uploading.count) active"
                            )
                            ForEach(uploading, id: \.id) { task in
                                transferRow(task, phase: .uploading)
                            }
                        }
                        if !downloading.isEmpty {
                            FoundrySectionHeader(
                                title: "Downloading",
                                trailing: downloading.count == 1 ? "1 active" : "\(downloading.count) active"
                            )
                            ForEach(downloading, id: \.id) { task in
                                downloadRow(task, phase: .uploading)
                            }
                        }
                        if !failed.isEmpty || !others.isEmpty || !failedDownloads.isEmpty {
                            FoundrySectionHeader(
                                title: "Needs attention",
                                trailing: attentionCount == 1 ? "1 waiting" : "\(attentionCount) waiting"
                            )
                            ForEach(failed, id: \.id) { task in
                                transferRow(task, phase: .failed)
                            }
                            ForEach(others, id: \.id) { task in
                                transferOtherRow(task)
                            }
                            ForEach(failedDownloads, id: \.id) { task in
                                downloadRow(task, phase: .failed)
                            }
                        }
                        if !completed.isEmpty || !completedDownloads.isEmpty {
                            FoundrySectionHeader(
                                title: "Finished",
                                trailing: finishedCount == 1 ? "1 done" : "\(finishedCount) done"
                            )
                            ForEach(completed, id: \.id) { task in
                                transferRow(task, phase: .completed)
                            }
                            ForEach(completedDownloads, id: \.id) { task in
                                downloadRow(task, phase: .completed)
                            }
                        }
                    }
                }
                .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
                .frame(maxWidth: .infinity)
                .padding(.bottom, 28)
            }
        }
        .background(Color.foundryGround.ignoresSafeArea())
        .navigationTitle("Transfers")
        .foundryScreenTitle()
        .onAppear { viewModel.resumeUploads() }
    }

    // MARK: - Download row

    private func downloadRow(_ task: DownloadTask, phase: FoundryPourPhase) -> some View {
        let progress = phase == .completed ? 1.0 : max(0, min(1, Double(task.progress)))
        let hasTotal = task.totalBytes > 0
        let percent: Int?
        if hasTotal {
            percent = Int((progress * 100).rounded())
        } else if phase == .completed {
            percent = 100
        } else {
            percent = nil
        }
        let kind = FoundryFileKind.classify(name: task.filename, isDir: false, mimeType: nil)
        let destination = task.destinationLabel
        let sizeText: String
        if hasTotal {
            sizeText = "\(formatBytes(task.downloadedBytes)) of \(formatBytes(task.totalBytes))"
        } else {
            sizeText = "\(formatBytes(task.downloadedBytes)) downloaded"
        }
        let pourLabel: String
        switch phase {
        case .completed:
            if task.preview {
                pourLabel = "Previewed \(task.filename)"
            } else if task.ephemeral {
                pourLabel = "Opened \(task.filename)"
            } else {
                pourLabel = "Downloaded \(task.filename)"
            }
        case .failed:
            pourLabel = "Download failed \(task.filename)"
        case .uploading:
            pourLabel = "Downloading \(task.filename)"
        }

        return HStack(alignment: .top, spacing: 12) {
            FoundryTypeTile(kind: kind, size: 34)
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(task.filename)
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(phase == .completed ? Color.foundryInkSecondary : Color.foundryInk)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .multilineTextAlignment(.leading)
                    Spacer(minLength: 4)
                    if let percent {
                        Text("\(percent)%")
                            .font(FoundryType.mono(12, weight: .medium, relativeTo: .caption))
                            .foregroundStyle(Color.foundryInk)
                    }
                }
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(destination)
                        .font(FoundryType.mono(11, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                    Spacer(minLength: 4)
                    Text(sizeText)
                        .font(FoundryType.mono(11, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .padding(.top, 3)
                .padding(.bottom, 9)

                FoundryPourLine(
                    progress: progress,
                    phase: phase,
                    compact: false,
                    accessibilityTitle: pourLabel
                )
                .padding(.bottom, 8)

                downloadStateLine(task, phase: phase)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 14)
        .padding(.bottom, 15)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }

    @ViewBuilder
    private func downloadStateLine(_ task: DownloadTask, phase: FoundryPourPhase) -> some View {
        switch phase {
        case .uploading:
            let queued = foundryDownloadIsQueued(task)
            HStack(spacing: 5) {
                Image(systemName: "arrow.down.to.line")
                    .font(.system(size: 11, weight: .semibold))
                    .accessibilityHidden(true)
                Text(queued
                    ? "Queued · waiting to start"
                    : "Downloading · saving to \(task.destinationLabel)")
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .tracking(0.2)
                    .textCase(.uppercase)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(Color.foundryAccent)
            .accessibilityElement(children: .combine)
            .accessibilityLabel(queued
                ? "Queued, waiting to start"
                : "Downloading, saving to \(task.destinationLabel)")

        case .failed:
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 5) {
                    Image(systemName: "exclamationmark.circle")
                        .font(.system(size: 11, weight: .semibold))
                        .accessibilityHidden(true)
                    Text("Download failed")
                        .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                        .tracking(0.2)
                        .textCase(.uppercase)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .foregroundStyle(Color.foundryDanger)
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Download failed")

                if let error = task.error, !error.isEmpty {
                    Text(error)
                        .font(.footnote)
                        .foregroundStyle(Color.foundryInkSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 6)
                }

                HStack(spacing: 4) {
                    Button {
                        viewModel.retryDownload(id: task.id)
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "arrow.clockwise")
                                .font(.system(size: 12, weight: .semibold))
                            Text("Retry")
                                .font(.footnote.weight(.semibold))
                        }
                        .foregroundStyle(Color.foundryAccent)
                        .frame(minHeight: 44)
                        .padding(.horizontal, 10)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 10))
                    .accessibilityLabel("Retry downloading \(task.filename)")

                    Button {
                        viewModel.removeDownload(id: task.id)
                    } label: {
                        Text("Remove")
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(Color.foundryDanger)
                            .frame(minHeight: 44)
                            .padding(.horizontal, 10)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(FoundryPressStyle(pressedBackground: .foundryDangerTint, cornerRadius: 10))
                    .accessibilityLabel("Remove \(task.filename) from queue")
                }
                .padding(.top, 4)
                .padding(.leading, -10)
            }

        case .completed:
            let status = task.preview ? "Previewed" : (task.ephemeral ? "Opened" : "Downloaded")
            let stamp = task.preview ? "VIEWED" : (task.ephemeral ? "DONE" : "SAVED")
            let spoken = task.preview
                ? "Previewed in Quick Look"
                : (task.ephemeral ? "Opened in another app" : "Downloaded to \(task.destinationLabel)")
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 5) {
                    Image(systemName: "checkmark.circle")
                        .font(.system(size: 11, weight: .semibold))
                        .accessibilityHidden(true)
                    Text("\(status) · \(task.destinationLabel)")
                        .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                        .tracking(0.2)
                        .textCase(.uppercase)
                    FoundryCastStamp(text: stamp)
                }
                .foregroundStyle(Color.foundryOk)
                .accessibilityElement(children: .combine)
                .accessibilityLabel(spoken)

                Button {
                    viewModel.removeDownload(id: task.id)
                } label: {
                    Text("Dismiss")
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .frame(minHeight: 44)
                        .padding(.horizontal, 10)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 10))
                .padding(.leading, -10)
                .padding(.top, 4)
                .accessibilityLabel("Dismiss \(task.filename)")
            }
        }
    }

    // MARK: - Transfer row

    private func transferRow(_ task: UploadTask, phase: FoundryPourPhase) -> some View {
        let progress = max(0, min(1, Double(task.progress)))
        let percent = Int((progress * 100).rounded())
        let kind = FoundryFileKind.classify(name: task.filename, isDir: false, mimeType: nil)
        let destination = foundryDisplayPath(task.destination)
        let pourLabel: String
        switch phase {
        case .completed:
            pourLabel = "Uploaded \(task.filename)"
        case .failed:
            pourLabel = "Upload failed \(task.filename)"
        case .uploading:
            pourLabel = "Uploading \(task.filename)"
        }

        return HStack(alignment: .top, spacing: 12) {
            FoundryTypeTile(kind: kind, size: 34)
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(task.filename)
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(phase == .completed ? Color.foundryInkSecondary : Color.foundryInk)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .multilineTextAlignment(.leading)
                    Spacer(minLength: 4)
                    Text("\(percent)%")
                        .font(FoundryType.mono(12, weight: .medium, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInk)
                }
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(destination)
                        .font(FoundryType.mono(11, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                    Spacer(minLength: 4)
                    Text("\(formatBytes(task.uploadedBytes)) of \(formatBytes(task.totalBytes))")
                        .font(FoundryType.mono(11, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .padding(.top, 3)
                .padding(.bottom, 9)

                FoundryPourLine(
                    progress: progress,
                    phase: phase,
                    compact: false,
                    accessibilityTitle: pourLabel
                )
                .padding(.bottom, 8)

                stateLine(task, phase: phase)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 14)
        .padding(.bottom, 15)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }

    @ViewBuilder
    private func stateLine(_ task: UploadTask, phase: FoundryPourPhase) -> some View {
        switch phase {
        case .uploading:
            let queued = foundryUploadIsQueued(task.state)
            HStack(spacing: 5) {
                Image(systemName: "arrow.up.to.line")
                    .font(.system(size: 11, weight: .semibold))
                    .accessibilityHidden(true)
                Text(queued ? "Queued · waiting to start" : "Uploading · resumable in 8 MB chunks")
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .tracking(0.2)
                    .textCase(.uppercase)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(Color.foundryAccent)
            .accessibilityElement(children: .combine)
            .accessibilityLabel(queued ? "Queued, waiting to start" : "Uploading, resumable in 8 MB chunks")

        case .failed:
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 5) {
                    Image(systemName: "exclamationmark.circle")
                        .font(.system(size: 11, weight: .semibold))
                        .accessibilityHidden(true)
                    Text("Failed · saved at chunk boundary")
                        .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                        .tracking(0.2)
                        .textCase(.uppercase)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .foregroundStyle(Color.foundryDanger)
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Failed, saved at chunk boundary")

                if let error = task.error, !error.isEmpty {
                    Text(error)
                        .font(.footnote)
                        .foregroundStyle(Color.foundryInkSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 6)
                }

                HStack(spacing: 4) {
                    Button {
                        // Retrying a refused name would only be refused again.
                        if task.isNameConflict {
                            viewModel.askAboutUploadConflict(task)
                        } else {
                            viewModel.retryUpload(id: task.id)
                        }
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "arrow.clockwise")
                                .font(.system(size: 12, weight: .semibold))
                            Text(task.isNameConflict ? "Resolve" : "Retry")
                                .font(.footnote.weight(.semibold))
                        }
                        .foregroundStyle(Color.foundryAccent)
                        .frame(minHeight: 44)
                        .padding(.horizontal, 10)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 10))
                    .accessibilityLabel(task.isNameConflict
                        ? "Resolve name conflict for \(task.filename)"
                        : "Retry uploading \(task.filename)")

                    Button {
                        viewModel.removeUpload(id: task.id)
                    } label: {
                        Text("Remove")
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(Color.foundryDanger)
                            .frame(minHeight: 44)
                            .padding(.horizontal, 10)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(FoundryPressStyle(pressedBackground: .foundryDangerTint, cornerRadius: 10))
                    .accessibilityLabel("Remove \(task.filename) from queue")
                }
                .padding(.top, 4)
                .padding(.leading, -10)
            }

        case .completed:
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 5) {
                    Image(systemName: "checkmark.circle")
                        .font(.system(size: 11, weight: .semibold))
                        .accessibilityHidden(true)
                    Text("Uploaded")
                        .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                        .tracking(0.2)
                        .textCase(.uppercase)
                    FoundryCastStamp()
                }
                .foregroundStyle(Color.foundryOk)
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Uploaded, cast to server")

                Button {
                    viewModel.removeUpload(id: task.id)
                } label: {
                    Text("Dismiss")
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .frame(minHeight: 44)
                        .padding(.horizontal, 10)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 10))
                .padding(.leading, -10)
                .padding(.top, 4)
                .accessibilityLabel("Dismiss \(task.filename)")
            }
        }
    }

    /// Rare PAUSED / CANCELED tasks (not produced by the current UploadManager). No pause or
    /// cancel controls are invented; the user can only remove the task from the queue.
    private func transferOtherRow(_ task: UploadTask) -> some View {
        let label: String
        if case .other(let value) = foundryUploadPhase(task.state) {
            label = value
        } else {
            label = "Waiting"
        }
        let kind = FoundryFileKind.classify(name: task.filename, isDir: false, mimeType: nil)
        return HStack(alignment: .top, spacing: 12) {
            FoundryTypeTile(kind: kind, size: 34)
            VStack(alignment: .leading, spacing: 5) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(task.filename)
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(Color.foundryInk)
                        .lineLimit(2)
                        .truncationMode(.middle)
                    Spacer(minLength: 4)
                    Text("\(foundryUploadPercent(task))%")
                        .font(FoundryType.mono(12, weight: .medium, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInk)
                }
                HStack(spacing: 5) {
                    Image(systemName: "exclamationmark.circle")
                        .font(.system(size: 11, weight: .semibold))
                        .accessibilityHidden(true)
                    Text(label)
                        .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                        .tracking(0.2)
                        .textCase(.uppercase)
                }
                .foregroundStyle(Color.foundryDanger)
                .accessibilityElement(children: .combine)
                .accessibilityLabel(label)

                Button {
                    viewModel.removeUpload(id: task.id)
                } label: {
                    Text("Remove")
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(Color.foundryDanger)
                        .frame(minHeight: 44)
                        .padding(.horizontal, 10)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundryDangerTint, cornerRadius: 10))
                .padding(.leading, -10)
                .accessibilityLabel("Remove \(task.filename) from queue")
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 14)
        .padding(.bottom, 15)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }
}
