import Foundation
import Shared
import SwiftUI

/// Device-local listing preferences, kept across disconnect.
enum ListingPreferences {
    private static let fieldKey = "files.sort.field"
    private static let orderKey = "files.sort.descending"
    private static let gridKey = "files.view.grid"

    static let sortFields: [(field: SortField, key: String, label: String)] = [
        (.name, "name", "Name"),
        (.size, "size", "Size"),
        (.modified, "modified", "Modified"),
        (.type, "type", "Type"),
    ]

    static var sort: FileSort {
        let defaults = UserDefaults.standard
        let stored = defaults.string(forKey: fieldKey)
        let field = sortFields.first(where: { $0.key == stored })?.field ?? .name
        return FileSort(field: field, order: defaults.bool(forKey: orderKey) ? .descending : .ascending)
    }

    static func save(field: SortField, order: SortDirection) {
        let key = sortFields.first(where: { $0.field == field })?.key ?? "name"
        UserDefaults.standard.set(key, forKey: fieldKey)
        UserDefaults.standard.set(order == .descending, forKey: orderKey)
    }

    static var isGrid: Bool {
        get { UserDefaults.standard.bool(forKey: gridKey) }
        set { UserDefaults.standard.set(newValue, forKey: gridKey) }
    }
}

extension AppViewModel {
    func setSort(field: SortField, order: SortDirection) {
        ListingPreferences.save(field: field, order: order)
        container.browseStateHolder.setSort(sort: FileSort(field: field, order: order))
    }

    func toggleGridView() {
        isGridView.toggle()
        ListingPreferences.isGrid = isGridView
    }

    func setSearchScope(_ scope: SearchScope) {
        container.browseStateHolder.setSearchScope(scope: scope)
    }

    /// Leaves the last known figures in place when the request fails.
    func refreshDiskSpace() async {
        guard let result = try? await container.libraryRepository.diskSpace(),
              let success = result as? AppResultSuccess<AnyObject>,
              let space = success.value as? DiskSpaceDto,
              session != nil else { return }
        diskSpace = space
    }

    func requestMove(_ entry: FileEntryDto) {
        moveRequest = MoveRequest(entries: [entry])
    }

    /// The ledger (not a toast) confirms a move; stale search results are dropped.
    func finishMove() {
        moveRequest = nil
        container.browseStateHolder.clearSearch()
        container.browseStateHolder.refresh()
        refreshLibrary()
    }
}
