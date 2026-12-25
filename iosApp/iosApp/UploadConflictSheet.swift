import Foundation
import Shared
import SwiftUI

/// One upload whose name is taken in its destination.
struct UploadConflictItem: Identifiable {
    enum Source {
        /// Sandboxed copy that has not been queued yet.
        case picked(URL)
        /// Queued upload the server refused (`UploadTask.isNameConflict`).
        case failed(taskId: String)
    }

    let id: String
    let filename: String
    let destination: String
    let source: Source
}

/// Replace / Keep both / Skip for the first waiting upload conflict.
struct UploadConflictSheet: View {
    @ObservedObject var viewModel: AppViewModel
    @State private var applyToAll = false

    var body: some View {
        ScrollView {
            if let item = viewModel.uploadConflicts.first {
                content(item, waiting: viewModel.uploadConflicts.count)
            }
        }
        .background(Color.foundrySurface.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func content(_ item: UploadConflictItem, waiting: Int) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Name already taken")
                .font(.headline)
                .foregroundStyle(Color.foundryInk)
                .accessibilityAddTraits(.isHeader)

            HStack(spacing: 12) {
                FoundryTypeTile(
                    kind: FoundryFileKind.classify(name: item.filename, isDir: false, mimeType: nil),
                    size: 42
                )
                VStack(alignment: .leading, spacing: 3) {
                    Text(item.filename)
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(Color.foundryInk)
                        .lineLimit(2)
                        .truncationMode(.middle)
                    Text(foundryDisplayPath(item.destination))
                        .font(FoundryType.mono(11, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
            }

            Text("Replace keeps the old content as a version. Keep both saves the new file under a numbered name.")
                .font(.footnote)
                .foregroundStyle(Color.foundryInkSecondary)
                .fixedSize(horizontal: false, vertical: true)

            if waiting > 1 {
                Toggle("Apply to all \(waiting) conflicts", isOn: $applyToAll)
                    .font(.callout)
                    .foregroundStyle(Color.foundryInk)
                    .tint(Color.foundryAccent)
                    .frame(minHeight: 44)
            }

            FoundryButton(title: "Replace", variant: .primary, fullWidth: true) {
                choose(.replace)
            }
            FoundryButton(title: "Keep both", variant: .tonal, fullWidth: true) {
                choose(.rename)
            }
            FoundryButton(title: "Skip", variant: .secondary, fullWidth: true) {
                choose(nil)
            }

            FoundryRule()
            FoundryButton(title: "Cancel", variant: .text, fullWidth: true) {
                viewModel.cancelUploadConflicts()
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 24)
        .padding(.bottom, 10)
    }

    private func choose(_ conflict: UploadConflict?) {
        viewModel.resolveUploadConflicts(conflict, applyToAll: applyToAll)
        applyToAll = false
    }
}
