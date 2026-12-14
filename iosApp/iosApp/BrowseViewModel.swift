import Foundation
import Shared

final class BrowseViewModel: ObservableObject {
    private let container: AppContainer
    private let stateHolder: BrowseStateHolder

    @Published private(set) var message: String = ""

    init() {
        // Phase 0: localhost for the iOS Simulator. The server URL becomes user-configurable in Phase 1.
        let container = AppContainer(
            tokenStore: KeychainTokenStore(),
            baseUrl: "http://localhost:8080",
            dispatchers: DefaultDispatcherProvider.shared
        )
        self.container = container
        self.stateHolder = container.browseStateHolder
    }

    /// SKIE bridges the Kotlin `StateFlow<String>` to a Swift `AsyncSequence`, so it can be consumed
    /// directly with `for await`.
    @MainActor
    func observeState() async {
        for await message in stateHolder.state {
            self.message = message
        }
    }

    deinit {
        container.close()
    }
}
