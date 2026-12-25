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

    var searchScopePicker: some View {
        Picker(
            "Search in",
            selection: Binding(
                get: { viewModel.browseState.searchScope },
                set: { viewModel.setSearchScope($0) }
            )
        ) {
            Text("Names").tag(SearchScope.names)
            Text("Content").tag(SearchScope.content)
            Text("Both").tag(SearchScope.both)
        }
        .pickerStyle(.segmented)
        .frame(maxWidth: isRegular ? FoundryMetrics.searchMaxWidth : .infinity)
        .padding(.horizontal, gutter)
        .padding(.bottom, 8)
    }

    private var searchScopeDescription: String {
        switch state.searchScope {
        case .names: return "Search is looking at file and folder names."
        case .content: return "Search is looking at file contents."
        case .both: return "Search is looking at names and file contents."
        }
    }

    /// The server's excerpt with matched terms highlighted; nil for name-only matches.
    func snippetText(_ hit: SearchHitDto) -> AttributedString? {
        let segments = hit.snippetSegments
        guard !segments.isEmpty else { return nil }
        var result = AttributedString()
        for segment in segments {
            var run = AttributedString(segment.text.replacingOccurrences(of: "\n", with: " "))
            run.foregroundColor = segment.highlighted ? Color.foundryAccent : Color.foundryInkSecondary
            if segment.highlighted {
                run.backgroundColor = Color.foundryAccentTint
            }
            result.append(run)
        }
        return result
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
            message: "Try a shorter query, or check the spelling. \(searchScopeDescription)",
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
            snippet: snippetText(hit),
            thumbnail: ThumbnailRequest(entry: target.fileEntry, loader: viewModel.container.thumbnailLoader),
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
