import SwiftUI

@main
struct RustyFileApp: App {
    @StateObject private var viewModel = AppViewModel()
    @Environment(\.scenePhase) private var scenePhase

    init() {
        // Barlow Condensed large titles; every bar background / Liquid Glass treatment stays system-owned.
        FoundryAppearance.configure()
    }

    var body: some Scene {
        WindowGroup {
            ContentView(viewModel: viewModel)
                .preferredColorScheme(viewModel.preferredColorScheme)
                .task { await viewModel.start() }
                .onChange(of: scenePhase) { phase in
                    if phase == .active {
                        viewModel.resumeUploads()
                    }
                }
        }
    }
}
