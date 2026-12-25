import SwiftUI

@main
struct RustyDriveApp: App {
    @StateObject private var viewModel: AppViewModel
    @Environment(\.scenePhase) private var scenePhase

    init() {
        // Build the view model now, not on first `body` evaluation: its init registers the
        // BGTaskScheduler handlers, which must exist before launch finishes. A background
        // launch may never evaluate `body`, and iOS aborts on a task with no handler.
        let model = AppViewModel()
        _viewModel = StateObject(wrappedValue: model)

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
