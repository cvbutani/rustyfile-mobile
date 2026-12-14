import Foundation
import Security
import Shared

/// Keychain-backed `TokenStore`. The token never leaves the device and survives restarts.
/// Implemented in Swift because the Keychain API is far safer to express here than through
/// Kotlin/Native cinterop.
final class KeychainTokenStore: TokenStore {
    private let service = "app.rustyfile.token"
    private let account = "api-token"

    private var baseQuery: [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
    }

    func read() -> String? {
        var query = baseQuery
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne

        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        guard status == errSecSuccess, let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func save(token: String) {
        let data = Data(token.utf8)
        let attributes: [String: Any] = [kSecValueData as String: data]

        let updateStatus = SecItemUpdate(baseQuery as CFDictionary, attributes as CFDictionary)
        guard updateStatus == errSecItemNotFound else { return }

        var query = baseQuery
        query[kSecValueData as String] = data
        query[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(query as CFDictionary, nil)
    }

    func clear() {
        SecItemDelete(baseQuery as CFDictionary)
    }
}

/// Owns the shared `AppContainer` and bridges its `StateFlow`s to SwiftUI.
/// SKIE turns Kotlin `StateFlow` into an `AsyncSequence`, consumed with `for await`.
@MainActor
final class AppViewModel: ObservableObject {
    private let container: AppContainer
    private let loginStateHolder: LoginStateHolder

    @Published private(set) var session: Session?
    @Published private(set) var loginState: LoginUiState
    @Published private(set) var browseMessage: String = ""

    init() {
        // The iOS simulator reaches a server on the Mac through localhost.
        let container = AppContainer(
            tokenStore: KeychainTokenStore(),
            settingsStore: UserDefaultsSettingsStore(),
            defaultServerUrl: "http://localhost:8080",
            dispatchers: DefaultDispatcherProvider.shared
        )
        self.container = container
        self.loginStateHolder = container.loginStateHolder
        self.loginState = container.loginStateHolder.state.value
    }

    /// Restores the persisted session and starts observing shared state.
    func start() async {
        await container.authRepository.restore()
        await observeSession()
    }

    private func observeSession() async {
        for await session in container.authRepository.session {
            self.session = session
        }
    }

    func observeLoginState() async {
        for await state in loginStateHolder.state {
            self.loginState = state
        }
    }

    func observeBrowseState() async {
        for await message in container.browseStateHolder.state {
            self.browseMessage = message
        }
    }

    func onServerUrlChange(_ value: String) {
        loginStateHolder.onServerUrlChange(value: value)
    }

    func onTokenChange(_ value: String) {
        loginStateHolder.onTokenChange(value: value)
    }

    func connect() {
        loginStateHolder.connect()
    }

    func disconnect() {
        let repository = container.authRepository
        Task { try? await repository.clear() }
    }

    deinit {
        container.close()
    }
}
