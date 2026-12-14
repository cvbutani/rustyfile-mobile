import SwiftUI

@main
struct RustyFileApp: App {
    @StateObject private var viewModel = BrowseViewModel()

    var body: some Scene {
        WindowGroup {
            ContentView(viewModel: viewModel)
        }
    }
}
