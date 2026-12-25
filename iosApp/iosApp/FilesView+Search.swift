import Foundation
import Shared
import SwiftUI
import UniformTypeIdentifiers

extension FilesView {
    // MARK: Search state machine

    @ViewBuilder
    var searchContent: some View {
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

    func searchingState(query: String) -> some View {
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

    func emptySearchState(query: String) -> some View {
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
    func searchHitRow(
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
}
