import Foundation
import Shared
import SwiftUI

/// Checkmark shown on a row or cell while selecting.
struct SelectionMark: View {
    let selected: Bool

    var body: some View {
        Image(systemName: selected ? "checkmark.circle.fill" : "circle")
            .font(.system(size: 20, weight: .medium))
            .foregroundStyle(selected ? Color.foundryAccent : Color.foundryInkTertiary)
            .frame(width: FoundryMetrics.tap, height: FoundryMetrics.tap)
            .accessibilityHidden(true)
    }
}

/// Actions for the selection in the Files listing.
struct FilesSelectionBar: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        let count = viewModel.selectedEntries.count
        let total = viewModel.browseState.visibleItems.count
        VStack(spacing: 4) {
            FoundryRule()
            HStack {
                Text("\(count) selected")
                    .font(FoundryType.mono(12, weight: .medium, relativeTo: .caption))
                    .foregroundStyle(Color.foundryInkSecondary)
                Spacer()
                FoundryButton(title: count == total ? "Select none" : "Select all", variant: .text) {
                    viewModel.selectedPaths = count == total
                        ? []
                        : Set(viewModel.browseState.visibleItems.map { $0.path })
                }
                FoundryButton(title: "Done", variant: .text) { viewModel.stopSelecting() }
            }
            .padding(.horizontal, 16)
            HStack(spacing: 0) {
                action("Move", "folder") { viewModel.requestBulkTransfer(isCopy: false) }
                action("Copy", "doc.on.doc") { viewModel.requestBulkTransfer(isCopy: true) }
                action("Duplicate", "plus.square.on.square") { viewModel.duplicateSelection() }
                action("Trash", "trash", tint: .foundryDanger) { viewModel.requestTrashSelection() }
            }
            .disabled(count == 0 || viewModel.bulkBusy != nil)
            .opacity(count == 0 || viewModel.bulkBusy != nil ? 0.4 : 1)
        }
        .padding(.bottom, 6)
        .background(Color.foundrySurface)
    }

    private func action(
        _ title: String,
        _ systemImage: String,
        tint: Color = .foundryAccent,
        perform: @escaping () -> Void
    ) -> some View {
        Button(action: perform) {
            VStack(spacing: 3) {
                Image(systemName: systemImage)
                    .font(.system(size: 18, weight: .medium))
                Text(title)
                    .font(.caption2.weight(.semibold))
                    .lineLimit(1)
            }
            .foregroundStyle(tint)
            .frame(maxWidth: .infinity, minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 8))
    }
}

/// Every item a bulk operation or folder upload could not handle.
struct BulkReportSheet: View {
    @ObservedObject var viewModel: AppViewModel
    let report: BulkReport

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12) {
                    if !report.message.isEmpty {
                        FoundryBanner(tone: .error, message: report.message)
                    }
                    ForEach(report.lines) { line in
                        VStack(alignment: .leading, spacing: 3) {
                            Text(line.name)
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(Color.foundryInk)
                            Text(line.detail)
                                .font(.footnote)
                                .foregroundStyle(Color.foundryInkSecondary)
                        }
                        .accessibilityElement(children: .combine)
                        FoundryRule()
                    }
                    if let retry = report.retry {
                        Text("Some names are already taken. Replace applies to files and keeps the old content as a version.")
                            .font(.footnote)
                            .foregroundStyle(Color.foundryInkSecondary)
                        FoundryButton(title: "Keep both", variant: .tonal, fullWidth: true) {
                            run(retry, conflict: .rename)
                        }
                        FoundryButton(title: "Replace", variant: .secondary, fullWidth: true) {
                            run(retry, conflict: .replace)
                        }
                    }
                }
                .padding(20)
            }
            .background(Color.foundrySurface.ignoresSafeArea())
            .navigationTitle(report.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { viewModel.bulkReport = nil }
                }
            }
        }
    }

    private func run(_ retry: BulkReport.Retry, conflict: BulkConflict) {
        viewModel.bulkReport = nil
        viewModel.transferItems(retry.paths, to: retry.destination, isCopy: retry.isCopy, conflict: conflict)
    }
}
