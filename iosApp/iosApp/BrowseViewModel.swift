import BackgroundTasks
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

/// SwiftUI state for the text editor screen.
struct EditorScreenState: Identifiable {
    let id: String
    let path: String
    var content: String
    var loading: Bool
    var saving: Bool
    var error: String?

    init(
        path: String,
        content: String = "",
        loading: Bool = true,
        saving: Bool = false,
        error: String? = nil
    ) {
        self.id = path
        self.path = path
        self.content = content
        self.loading = loading
        self.saving = saving
        self.error = error
    }
}

/// SwiftUI state for the image preview screen.
struct ImagePreviewScreenState: Identifiable {
    let id: String
    let path: String
    var data: Data?
    var loading: Bool
    var error: String?

    init(
        path: String,
        data: Data? = nil,
        loading: Bool = true,
        error: String? = nil
    ) {
        self.id = path
        self.path = path
        self.data = data
        self.loading = loading
        self.error = error
    }
}

private extension KotlinByteArray {
    /// Copies the Kotlin `ByteArray` into a Swift `Data` value for `UIImage` decoding.
    func toData() -> Data {
        let count = Int(size)
        var data = Data()
        data.reserveCapacity(count)
        for index in 0..<count {
            data.append(UInt8(bitPattern: get(index: Int32(index))))
        }
        return data
    }
}

/// Schedules the periodic background delta sync with BGTaskScheduler.
/// Registration must happen before the app finishes launching, hence the
/// call from `AppViewModel.init`.
final class SyncScheduler {
    static let shared = SyncScheduler()
    private static let taskIdentifier = "app.rustyfile.refresh"

    private var container: AppContainer?

    private init() {}

    func register(container: AppContainer) {
        self.container = container
        BGTaskScheduler.shared.register(forTaskWithIdentifier: Self.taskIdentifier, using: nil) { task in
            self.handle(task: task)
        }
    }

    /// Requests the next refresh; iOS decides when it actually runs.
    func schedule() {
        let request = BGAppRefreshTaskRequest(identifier: Self.taskIdentifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            // Simulator or missing background mode: foreground sync still works.
        }
    }

    private func handle(task: BGTask) {
        schedule()
        guard let container else {
            task.setTaskCompleted(success: false)
            return
        }
        let work = Task {
            _ = try? await container.syncEngine.sync()
            task.setTaskCompleted(success: !Task.isCancelled)
        }
        task.expirationHandler = {
            work.cancel()
        }
    }
}

@MainActor
final class AppViewModel: ObservableObject {
    private let container: AppContainer
    private let loginStateHolder: LoginStateHolder

    @Published private(set) var session: Session?
    @Published private(set) var loginState: LoginUiState
    @Published private(set) var browseState: BrowseUiState
    @Published var editor: EditorScreenState?
    @Published var imagePreview: ImagePreviewScreenState?
    @Published private(set) var notice: String?

    init() {
        // The iOS simulator reaches a server on the Mac through localhost.
        let container = AppContainer(
            tokenStore: KeychainTokenStore(),
            settingsStore: UserDefaultsSettingsStore(),
            databaseDriverFactory: IosDatabaseDriverFactory(),
            defaultServerUrl: "http://localhost:8080",
            dispatchers: DefaultDispatcherProvider.shared
        )
        self.container = container
        self.loginStateHolder = container.loginStateHolder
        self.loginState = container.loginStateHolder.state.value
        self.browseState = container.browseStateHolder.state.value

        SyncScheduler.shared.register(container: container)
        SyncScheduler.shared.schedule()
    }

    /// Restores the persisted session and starts observing shared state.
    func start() async {
        try? await container.authRepository.restore()
        await observeSession()
    }

    private func observeSession() async {
        var wasConnected = self.session != nil
        for await session in container.authRepository.session {
            self.session = session
            if session != nil {
                // The shared browse holder refreshes on creation, which happens before login.
                // Refresh again when a session becomes available so login/restore lands on a listing.
                if !wasConnected {
                    refresh()
                }
                wasConnected = true
            } else {
                wasConnected = false
                editor = nil
                imagePreview = nil
            }
        }
    }

    func observeLoginState() async {
        for await state in loginStateHolder.state {
            self.loginState = state
        }
    }

    func observeBrowseState() async {
        for await state in container.browseStateHolder.state {
            self.browseState = state
        }
    }

    // MARK: - Shared browse intents

    func open(path: String) {
        container.browseStateHolder.open(path: path)
    }

    func up() {
        container.browseStateHolder.up()
    }

    func refresh() {
        container.browseStateHolder.refresh()
    }

    func loadMore() {
        container.browseStateHolder.loadMore()
    }

    func onSearchQueryChange(_ query: String) {
        container.browseStateHolder.onSearchQueryChange(query: query)
    }

    func clearSearch() {
        container.browseStateHolder.clearSearch()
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
        editor = nil
        imagePreview = nil
        notice = nil
        container.browseStateHolder.clearSearch()
        let repository = container.authRepository
        Task { try? await repository.clear() }
    }

    // MARK: - Entry taps and viewers

    func onEntryTap(_ entry: FileEntryDto) {
        handleTap(path: entry.path, isDir: entry.isDir, mimeType: entry.mimeType)
    }

    func onSearchHitTap(_ hit: SearchHitDto) {
        handleTap(path: hit.path, isDir: hit.isDir, mimeType: hit.mimeType)
    }

    private func handleTap(path: String, isDir: Bool, mimeType: String?) {
        if isDir {
            open(path: path)
        } else if isText(mimeType: mimeType) {
            openEditor(path: path)
        } else if isImage(mimeType: mimeType) {
            openImage(path: path)
        } else {
            download(path: path)
        }
    }

    /// Mirrors the shared `FileKinds` heuristic without needing to construct a `FileEntryDto`
    /// from a search hit (whose Kotlin `extension` property is awkward in Swift).
    private func isImage(mimeType: String?) -> Bool {
        return mimeType?.hasPrefix("image/") == true
    }

    private func isText(mimeType: String?) -> Bool {
        guard let mime = mimeType else { return false }
        if mime.hasPrefix("text/") { return true }
        let textMimeParts = ["json", "xml", "javascript", "yaml", "toml"]
        return textMimeParts.contains { mime.contains($0) }
    }

    func closeEditor() {
        editor = nil
    }

    func updateEditorContent(_ content: String) {
        guard var current = editor else { return }
        current.content = content
        editor = current
    }

    func saveEditor() {
        guard var current = editor, !current.loading, !current.saving else { return }
        let path = current.path
        let content = current.content
        current.saving = true
        current.error = nil
        editor = current

        Task { @MainActor in
            do {
                let result = try await container.fileRepository.saveText(path: path, content: content)
                guard var latest = editor, latest.path == path else { return }
                if isSuccess(result) {
                    latest.saving = false
                    latest.error = nil
                    editor = latest
                    notice = "Saved \(path)"
                    refresh()
                } else {
                    latest.saving = false
                    latest.error = failureMessage(result) ?? "Failed to save file"
                    editor = latest
                }
            } catch {
                guard var latest = editor, latest.path == path else { return }
                latest.saving = false
                latest.error = error.localizedDescription
                editor = latest
            }
        }
    }

    func closeImagePreview() {
        imagePreview = nil
    }

    func clearNotice() {
        notice = nil
    }

    private func openEditor(path: String) {
        editor = EditorScreenState(path: path)
        Task { @MainActor in
            do {
                let result = try await container.fileRepository.readText(path: path)
                guard editor?.path == path else { return }
                if let content = stringValue(result) {
                    editor = EditorScreenState(
                        path: path,
                        content: content,
                        loading: false,
                        saving: false,
                        error: nil
                    )
                } else {
                    editor = EditorScreenState(
                        path: path,
                        content: "",
                        loading: false,
                        saving: false,
                        error: failureMessage(result) ?? "Failed to read file"
                    )
                }
            } catch {
                guard editor?.path == path else { return }
                editor = EditorScreenState(
                    path: path,
                    content: "",
                    loading: false,
                    saving: false,
                    error: error.localizedDescription
                )
            }
        }
    }

    private func openImage(path: String) {
        imagePreview = ImagePreviewScreenState(path: path)
        Task { @MainActor in
            do {
                let result = try await container.fileRepository.readBytes(path: path)
                guard imagePreview?.path == path else { return }
                if let bytes = byteArrayValue(result) {
                    imagePreview = ImagePreviewScreenState(
                        path: path,
                        data: bytes.toData(),
                        loading: false,
                        error: nil
                    )
                } else {
                    imagePreview = ImagePreviewScreenState(
                        path: path,
                        data: nil,
                        loading: false,
                        error: failureMessage(result) ?? "Failed to load image"
                    )
                }
            } catch {
                guard imagePreview?.path == path else { return }
                imagePreview = ImagePreviewScreenState(
                    path: path,
                    data: nil,
                    loading: false,
                    error: error.localizedDescription
                )
            }
        }
    }

    private func download(path: String) {
        let name = path.split(separator: "/").last.map(String.init) ?? "download"
        guard let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else {
            notice = "Download failed: Documents directory is unavailable"
            return
        }
        let target = documents.appendingPathComponent(name).path
        notice = "Downloading \(name)…"

        Task { @MainActor in
            do {
                let result = try await container.fileRepository.download(path: path, targetPath: target)
                if isSuccess(result) {
                    notice = "Downloaded \(name) to Documents"
                } else {
                    notice = "Download failed: \(failureMessage(result) ?? "Unknown error")"
                }
            } catch {
                notice = "Download failed: \(error.localizedDescription)"
            }
        }
    }

    // MARK: - AppResult bridging

    private func isSuccess(_ result: AppResult) -> Bool {
        return (result as? AppResultSuccess<AnyObject>) != nil
    }

    private func stringValue(_ result: AppResult) -> String? {
        guard let success = result as? AppResultSuccess<AnyObject> else { return nil }
        return success.value as? String
    }

    private func byteArrayValue(_ result: AppResult) -> KotlinByteArray? {
        guard let success = result as? AppResultSuccess<AnyObject> else { return nil }
        return success.value as? KotlinByteArray
    }

    private func failureMessage(_ result: AppResult) -> String? {
        guard let failure = result as? AppResultFailure else { return nil }
        return message(for: failure.error)
    }

    private func message(for error: AppError) -> String {
        if let network = error as? AppErrorNetwork { return network.message }
        if let http = error as? AppErrorHttp { return http.message }
        if let unexpected = error as? AppErrorUnexpected { return unexpected.message }
        if let validation = error as? AppErrorValidation { return validation.message }
        return "\(error)"
    }

    deinit {
        container.close()
    }
}
