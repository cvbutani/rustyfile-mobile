import Foundation
import Shared
import SwiftUI

extension FilesView {
    // MARK: - Sort and view controls

    var listingControls: some View {
        HStack(spacing: 0) {
            Menu {
                Picker("Sort by", selection: sortFieldBinding) {
                    ForEach(ListingPreferences.sortFields, id: \.key) { option in
                        Text(option.label).tag(option.field)
                    }
                }
                .pickerStyle(.inline)
                Picker("Order", selection: sortOrderBinding) {
                    Text("Ascending").tag(SortDirection.ascending)
                    Text("Descending").tag(SortDirection.descending)
                }
                .pickerStyle(.inline)
            } label: {
                Image(systemName: "arrow.up.arrow.down")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Color.foundryAccent)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Sort, \(sortSummary)")

            tagFilterMenu

            if !state.items.isEmpty {
                Button {
                    if viewModel.selectedPaths == nil {
                        viewModel.startSelecting()
                    } else {
                        viewModel.stopSelecting()
                    }
                } label: {
                    Image(systemName: viewModel.selectedPaths == nil ? "checkmark.circle" : "checkmark.circle.fill")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(Color.foundryAccent)
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 22))
                .accessibilityLabel(viewModel.selectedPaths == nil ? "Select items" : "Stop selecting")
            }

            Button {
                viewModel.toggleGridView()
            } label: {
                Image(systemName: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(Color.foundryAccent)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 22))
            .accessibilityLabel(viewModel.isGridView ? "Show as list" : "Show as grid")
        }
    }

    @ViewBuilder
    private var tagFilterMenu: some View {
        if let annotations = viewModel.annotationsState, !annotations.tags.isEmpty {
            Menu {
                Button("Any tag") { viewModel.setTagFilter(nil) }
                ForEach(annotations.tags, id: \.id) { tag in
                    Button {
                        viewModel.setTagFilter(tag.id)
                    } label: {
                        if annotations.filter?.int64Value == tag.id {
                            Label(tag.name, systemImage: "checkmark")
                        } else {
                            Text(tag.name)
                        }
                    }
                }
            } label: {
                Image(systemName: annotations.filter == nil ? "tag" : "tag.fill")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Color.foundryAccent)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Filter by tag")
        }
    }

    private var sortFieldBinding: Binding<SortField> {
        Binding(
            get: { viewModel.browseState.sort.field },
            set: { viewModel.setSort(field: $0, order: viewModel.browseState.sort.order) }
        )
    }

    private var sortOrderBinding: Binding<SortDirection> {
        Binding(
            get: { viewModel.browseState.sort.order },
            set: { viewModel.setSort(field: viewModel.browseState.sort.field, order: $0) }
        )
    }

    /// Ledger header note, for example "Size ↓".
    var sortSummary: String {
        let field = ListingPreferences.sortFields.first(where: { $0.field == state.sort.field })?.label ?? "Name"
        return "\(field) \(state.sort.order == .descending ? "↓" : "↑")"
    }

    // MARK: - Grid

    @ViewBuilder
    func gridLedger(dirs: [FileEntryDto], files: [FileEntryDto]) -> some View {
        if !dirs.isEmpty {
            FoundryLedgerHeader(
                label: "Folders · \(dirs.count)",
                trailing: state.error != nil ? "Cached" : nil,
                leadingInset: gutter,
                trailingInset: gutter
            )
            grid(dirs)
        }
        if !files.isEmpty {
            FoundryLedgerHeader(
                label: "Files · \(files.count)",
                trailing: sortSummary,
                leadingInset: gutter,
                trailingInset: gutter
            )
            grid(files)
        }
    }

    private func grid(_ entries: [FileEntryDto]) -> some View {
        LazyVGrid(
            columns: [GridItem(.adaptive(minimum: isRegular ? 156 : 104), spacing: 10, alignment: .top)],
            alignment: .leading,
            spacing: 12
        ) {
            ForEach(entries, id: \.path) { entry in
                gridCell(entry)
            }
        }
        .padding(.horizontal, gutter)
        .padding(.vertical, 10)
    }

    private func gridCell(_ entry: FileEntryDto) -> some View {
        let target = FileActionTarget(entry: entry)
        let isFavourite = favorites.contains(entry.path)
        let selected = viewModel.selectedPaths?.contains(entry.path)
        return ZStack(alignment: .topTrailing) {
            Button {
                tapEntry(entry)
            } label: {
                VStack(spacing: 6) {
                    FoundryThumbnailTile(
                        kind: target.kind,
                        size: isRegular ? 132 : 88,
                        request: ThumbnailRequest(entry: entry, loader: viewModel.container.thumbnailLoader),
                        pixels: 300
                    )
                    .padding(.top, 14)
                    Text(entry.name)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .multilineTextAlignment(.center)
                    Text(entry.isDir ? "Folder" : formatBytes(entry.size))
                        .font(FoundryType.mono(10.5, relativeTo: .caption2))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(1)
                }
                .padding(8)
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
            }
            .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurface, cornerRadius: 8))
            .accessibilityElement(children: .combine)
            .accessibilityLabel(
                "\(entry.name), \(target.typeLabel), \(rowMeta(for: entry))\(isFavourite ? ", favourite" : "")"
            )
            .accessibilityAddTraits(selected == true ? [.isSelected] : [])

            if let selected {
                SelectionMark(selected: selected)
                    .allowsHitTesting(false)
            } else {
                Button {
                    presentMenu(for: target)
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(Color.foundryInkTertiary)
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Actions for \(entry.name)")
            }
        }
        .overlay(alignment: .topLeading) {
            if isFavourite {
                Image(systemName: "star.fill")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(Color.foundryAccent)
                    .padding(8)
                    .accessibilityHidden(true)
            }
        }
        .overlay(
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .stroke(Color.foundryRule, lineWidth: 1)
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
}
