import SwiftUI

@main
struct RustyFileApp: App {
    @StateObject private var viewModel = AppViewModel()

    init() {
        // Barlow Condensed large titles; every bar background / Liquid Glass treatment stays system-owned.
        FoundryAppearance.configure()
    }

    var body: some Scene {
        WindowGroup {
            ContentView(viewModel: viewModel)
                .task { await viewModel.start() }
        }
    }
}
