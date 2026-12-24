import AVFoundation
import BackgroundTasks
import Combine
import Foundation
import Security
import Shared
import SwiftUI

/// Keychain-backed `TokenStore`. The token never leaves the device and survives restarts.
/// Implemented in Swift because the Keychain API is far safer to express here than through
/// Kotlin/Native cinterop.
final class KeychainTokenStore: TokenStore {
    private let service = "com.sonicstarsolutions.rustyfiles.app.token"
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

/// Top-level destinations in the tab bar / iPad sidebar.
enum AppTab: Hashable {
    case files
    case library
    case transfers
}

/// Sections of the Library screen.
enum LibrarySection: Int, Hashable, CaseIterable {
    case favourites
    case recent
    case trash
    case versions
}

/// SwiftUI state for the text editor screen.
struct EditorScreenState: Identifiable {
    let id: String
    let path: String
    var content: String
    /// Last content confirmed by the server; `content != savedContent` means unsaved edits.
    var savedContent: String
    var etag: String?
    var loading: Bool
    var saving: Bool
    /// Set when a save fails with HTTP 412 (the file changed elsewhere).
    var conflict: Bool
    /// True once the file has been read successfully; Save stays disabled until then.
    var loaded: Bool
    var error: String?

    init(
        path: String,
        content: String = "",
        savedContent: String? = nil,
        etag: String? = nil,
        loading: Bool = true,
        saving: Bool = false,
        conflict: Bool = false,
        loaded: Bool = false,
        error: String? = nil
    ) {
        self.id = path
        self.path = path
        self.content = content
        self.savedContent = savedContent ?? content
        self.etag = etag
        self.loading = loading
        self.saving = saving
        self.conflict = conflict
        self.loaded = loaded
        self.error = error
    }

    /// Unsaved edits exist.
    var isDirty: Bool {
        loaded && content != savedContent
    }

    /// Save is allowed only when loaded, dirty, idle and not in conflict.
    var canSave: Bool {
        loaded && isDirty && !saving && !conflict
    }

    var filename: String {
        foundryBasename(path)
    }
}

/// SwiftUI state for the image preview screen.
struct ImagePreviewScreenState: Identifiable {
    let id: String
    let path: String
    var data: Data?
    var loading: Bool
    var error: String?
    var sizeBytes: Int64?
    var mimeType: String?
    var modified: String?

    init(
        path: String,
        data: Data? = nil,
        loading: Bool = true,
        error: String? = nil,
        sizeBytes: Int64? = nil,
        mimeType: String? = nil,
        modified: String? = nil
    ) {
        self.id = path
        self.path = path
        self.data = data
        self.loading = loading
        self.error = error
        self.sizeBytes = sizeBytes
        self.mimeType = mimeType
        self.modified = modified
    }

    var filename: String {
        foundryBasename(path)
    }
}

/// SwiftUI state for the audio/video player screen.
struct MediaScreenState: Identifiable {
    let id: String
    let path: String
    let isVideo: Bool
    var url: String?
    var loading: Bool
    var error: String?
    /// Position to resume from after a signed-URL refresh or retry.
    var resumePosition: Double
    /// Last play/pause intent, preserved across a signed-URL refresh.
    var autoPlay: Bool

    init(
        path: String,
        isVideo: Bool,
        url: String? = nil,
        loading: Bool = true,
        error: String? = nil,
        resumePosition: Double = 0,
        autoPlay: Bool = true
    ) {
        self.id = path
        self.path = path
        self.isVideo = isVideo
        self.url = url
        self.loading = loading
        self.error = error
        self.resumePosition = resumePosition
        self.autoPlay = autoPlay
    }

    var filename: String {
        foundryBasename(path)
    }
}

/// What a browse name prompt (new folder / rename) will do when confirmed.
enum BrowseNamePromptKind {
    case newFolder
    case rename(path: String)
}

/// SwiftUI state for the shared name prompt used by "New folder" and "Rename".
struct BrowseNamePrompt: Identifiable {
    let id = UUID()
    let kind: BrowseNamePromptKind
    let title: String
    let fieldLabel: String
    let confirmTitle: String
}

/// SwiftUI state for the delete confirmation alert.
struct BrowseDeletePrompt: Identifiable {
    let id = UUID()
    let path: String
}

/// Confirmation before handing a downloaded file to another app.
struct ExternalOpenPrompt: Identifiable {
    let id = UUID()
    let path: String
    let name: String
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
    private static let taskIdentifier = "com.sonicstarsolutions.rustyfiles.app.refresh"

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

    /// Drops the pending refresh request on explicit disconnect; `schedule()` is called
    /// again when a session is established so reconnecting resumes background sync.
    func cancel() {
        BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: Self.taskIdentifier)
    }

    private func handle(task: BGTask) {
        schedule()
        guard let container else {
            task.setTaskCompleted(success: false)
            return
        }
        let work = Task {
            // A cold background launch has not run AppViewModel.start(), so restore the
            // persisted session first; otherwise sync reports "Not connected".
            try? await container.authRepository.restore()
            _ = try? await container.syncEngine.sync()
            task.setTaskCompleted(success: !Task.isCancelled)
        }
        task.expirationHandler = {
            work.cancel()
        }
    }
}

/// Runs pending uploads from a `BGProcessingTask` (`com.sonicstarsolutions.rustyfiles.app.upload`).
///
/// Background continuation here is best-effort: iOS grants a limited execution
/// window, and the task drains whatever is queued via `UploadManager.processQueue()`.
/// True background `URLSession` chunk streaming (so chunks keep flowing while the
/// app is suspended) is a follow-up. TUS resume makes interrupted uploads safe:
/// every chunk advances the persisted server offset, and the next run re-queries
/// `HEAD` before continuing from that offset.
final class UploadScheduler {
    static let shared = UploadScheduler()
    private static let taskIdentifier = "com.sonicstarsolutions.rustyfiles.app.upload"

    private var container: AppContainer?

    private init() {}

    func register(container: AppContainer) {
        self.container = container
        BGTaskScheduler.shared.register(forTaskWithIdentifier: Self.taskIdentifier, using: nil) { task in
            self.handle(task: task)
        }
    }

    /// Requests a processing window; iOS decides when it actually runs.
    func schedule(after delay: TimeInterval = 1) {
        let request = BGProcessingTaskRequest(identifier: Self.taskIdentifier)
        request.requiresNetworkConnectivity = true
        request.requiresExternalPower = false
        request.earliestBeginDate = Date(timeIntervalSinceNow: delay)
        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            // Simulator or missing background mode: foreground processing still works.
        }
    }

    private func handle(task: BGTask) {
        guard let container else {
            task.setTaskCompleted(success: false)
            return
        }
        let work = Task {
            // A cold background launch may not have run AppViewModel.start() yet, so restore
            // the persisted session/token before asking the upload manager to drain the queue.
            try? await container.authRepository.restore()
            let result = try? await container.uploadManager.processQueue()
            if let result,
               let failure = result as? AppResultFailure,
               let http = failure.error as? AppErrorHttp,
               http.status == 429 {
                // Rate limited: stay QUEUED and retry after a cooldown instead of spinning.
                self.schedule(after: 60)
            }
            task.setTaskCompleted(success: !Task.isCancelled)
        }
        task.expirationHandler = {
            work.cancel()
        }
    }
}

/// A destructive/confirming action presented from the Library screen.
enum LibraryPromptAction {
    case restoreTrashRenamed(trashId: Int64)
    case purgeTrash(trashId: Int64, name: String)
    case restoreVersion(versionId: Int64, version: Int64)
}

/// Identifiable wrapper for SwiftUI's `alert(item:)`.
struct LibraryPrompt: Identifiable {
    let id = UUID()
    let title: String
    let message: String
    let confirmTitle: String
    let confirmIsDestructive: Bool
    let action: LibraryPromptAction
}

/// A private per-upload sandbox directory. Each picked file is copied into its own
/// uniquely named folder so the original filename is preserved: `UploadManager.enqueue`
/// derives the server-side filename from the last path component of `localPath`.
private func uploadSandboxDirectory() throws -> URL {
    let fileManager = FileManager.default
    let support = try fileManager.url(
        for: .applicationSupportDirectory,
        in: .userDomainMask,
        appropriateFor: nil,
        create: true
    )
    let uploads = support.appendingPathComponent("Uploads", isDirectory: true)
    try fileManager.createDirectory(at: uploads, withIntermediateDirectories: true)
    return uploads
}

@MainActor
final class AppViewModel: ObservableObject {
    private let container: AppContainer
    private let loginStateHolder: LoginStateHolder

    /// Tracks an in-flight trash restore so a failed (conflicting) restore can offer
    /// the shared state holder's rename fallback.
    private struct PendingTrashRestore {
        let id: Int64
        let originalPath: String
        var baselineError: String?
        var prompted: Bool
    }

    private var pendingTrashRestore: PendingTrashRestore?

    /// Library item waiting for its parent listing to load before it is opened.
    private var pendingLibraryOpen: String?

    @Published private(set) var session: Session?
    /// True after the persisted session has been restored and observed for the first time.
    @Published private(set) var startupReady = false
    private var didFinishStartup = false
    @Published private(set) var loginState: LoginUiState
    @Published private(set) var browseState: BrowseUiState
    @Published private(set) var libraryState: LibraryUiState
    @Published private(set) var uploads: [UploadTask] = []
    @Published private(set) var downloads: [DownloadTask] = []
    @Published var editor: EditorScreenState?
    @Published var imagePreview: ImagePreviewScreenState?
    @Published var mediaPlayer: MediaScreenState?
    @Published private(set) var activePlayer: AVPlayer?
    @Published private(set) var notice: String?

    // Appearance and Settings state
    /// Selected appearance override, mirrored from `ThemeSettings`; device-local and kept
    /// across disconnect.
    @Published private(set) var themeMode: ThemeMode
    /// Removable cache usage shared via `CacheMaintenance`; nil while measuring.
    @Published private(set) var cacheUsage: CacheUsage?
    @Published private(set) var clearingCache = false

    // UI-only navigation state
    @Published var selectedTab: AppTab = .files
    @Published var librarySection: LibrarySection = .favourites
    /// Text currently in the Library → Versions lookup field.
    @Published var versionsLookupPath: String = ""

    @Published var showingUploadImporter = false
    @Published var libraryPrompt: LibraryPrompt?
    @Published var namePrompt: BrowseNamePrompt?
    @Published var namePromptText = ""
    @Published var deletePrompt: BrowseDeletePrompt?
    @Published var externalOpenPrompt: ExternalOpenPrompt?

    private var playerItemObservation: NSKeyValueObservation?
    private var playerStatusObservation: NSKeyValueObservation?
    private var playbackNotificationObservers: [NSObjectProtocol] = []
    private var playbackRetryTask: Task<Void, Never>?
    /// Automatic re-sign attempts since playback last started playing.
    private var authReauthAttempts = 0
    /// Automatic rate-limit retries since playback last started playing.
    private var rateLimitPlaybackAttempts = 0
    private static let maxAutomaticMediaReauth = 2
    private static let maxAutomaticRateLimitRetries = 2
    private static let rateLimitPlaybackRetryDelayNs: UInt64 = 2_000_000_000

    init() {
        // The iOS simulator reaches a server on the Mac through localhost.
        let temp = FileManager.default.temporaryDirectory
        let container = AppContainer(
            tokenStore: KeychainTokenStore(),
            settingsStore: UserDefaultsSettingsStore(defaults: UserDefaults.standard),
            databaseDriverFactory: IosDatabaseDriverFactory(),
            defaultServerUrl: "http://localhost:8080",
            dispatchers: DefaultDispatcherProvider.shared,
            cachePaths: CachePaths(
                tempRoots: [
                    temp.appendingPathComponent("preview", isDirectory: true).path,
                    temp.appendingPathComponent("external", isDirectory: true).path,
                ],
                uploadStagingRoot: (try? uploadSandboxDirectory())?.path
            )
        )
        self.container = container
        self.loginStateHolder = container.loginStateHolder
        self.loginState = container.loginStateHolder.state.value
        self.browseState = container.browseStateHolder.state.value
        self.libraryState = container.libraryStateHolder.state.value
        self.themeMode = container.settingsStore.themeMode

        SyncScheduler.shared.register(container: container)
        SyncScheduler.shared.schedule()
        UploadScheduler.shared.register(container: container)
    }

    /// Restores the persisted session and starts observing shared state.
    func start() async {
        try? await container.authRepository.restore()
        // Keep transfer observation alive for the app's lifetime, not just while the signed-in
        // shell is on screen: failed uploads/downloads and ephemeral hand-offs must surface.
        Task { await self.observeThemeMode() }
        Task { await self.observeUploads() }
        Task { await self.observeDownloads() }
        await observeSession()
    }

    private func observeThemeMode() async {
        for await mode in container.themeSettings.themeMode {
            self.themeMode = mode
        }
    }

    private func observeSession() async {
        var wasConnected = self.session != nil
        for await session in container.authRepository.session {
            self.session = session
            if let session {
                // The shared browse holder refreshes on creation, which happens before login.
                // Refresh again when a session becomes available so login/restore lands on a listing.
                if !wasConnected {
                    notice = "Connected to \(displayHost(session.serverUrl))"
                    selectedTab = .files
                    refresh()
                    // Resume uploads/downloads left QUEUED after a revoked token was replaced.
                    container.uploadManager.start()
                    container.downloadManager.start()
                    UploadScheduler.shared.schedule()
                    // Re-arms the refresh task after an explicit disconnect cancelled it.
                    SyncScheduler.shared.schedule()
                }
                wasConnected = true
            } else {
                wasConnected = false
                editor = nil
                imagePreview = nil
                closeMediaPlayer()
                selectedTab = .files
                librarySection = .favourites
                versionsLookupPath = ""
                libraryPrompt = nil
                pendingTrashRestore = nil
                pendingLibraryOpen = nil
                namePrompt = nil
                namePromptText = ""
                deletePrompt = nil
            }
            if !didFinishStartup {
                didFinishStartup = true
                startupReady = true
            }
        }
    }

    private func displayHost(_ urlString: String) -> String {
        if let host = URL(string: urlString)?.host, !host.isEmpty {
            return host
        }
        return urlString
    }

    // MARK: - Upload grouping (UI-only helpers)

    /// Uploads currently uploading or queued (shown in the Uploading section and ticker).
    var uploadingUploads: [UploadTask] {
        uploads.filter { foundryUploadPhase($0.state) == .uploading }
    }

    /// Failed uploads (Needs attention).
    var failedUploads: [UploadTask] {
        uploads.filter { foundryUploadPhase($0.state) == .failed }
    }

    /// Completed uploads (Finished).
    var completedUploads: [UploadTask] {
        uploads.filter { foundryUploadPhase($0.state) == .completed }
    }

    /// Any task in a state the current UploadManager does not normally produce (e.g. PAUSED/CANCELED).
    var otherUploads: [UploadTask] {
        uploads.filter { task in
            switch foundryUploadPhase(task.state) {
            case .uploading, .failed, .completed: return false
            case .other: return true
            }
        }
    }

    /// Downloads currently queued or running.
    var activeDownloads: [DownloadTask] {
        downloads.filter { foundryDownloadPhase($0.state) == .active }
    }

    var failedDownloads: [DownloadTask] {
        downloads.filter { foundryDownloadPhase($0.state) == .failed }
    }

    var completedDownloads: [DownloadTask] {
        downloads.filter { foundryDownloadPhase($0.state) == .completed }
    }

    /// Tab bar / sidebar badge: active or failed uploads and downloads, hidden when zero.
    var transferBadgeCount: Int {
        let uploadCount = uploads.reduce(0) { partial, task in
            switch foundryUploadPhase(task.state) {
            case .uploading, .failed: return partial + 1
            case .completed, .other: return partial
            }
        }
        return uploadCount + activeDownloads.count + failedDownloads.count
    }

    func observeLoginState() async {
        for await state in loginStateHolder.state {
            self.loginState = state
        }
    }

    func observeBrowseState() async {
        for await state in container.browseStateHolder.state {
            self.browseState = state
            handlePendingLibraryOpen(state)
        }
    }

    func observeDownloads() async {
        // Seed from the first persisted snapshot so restored finished rows stay history and do
        // not re-trigger previews/share sheets/notices on launch.
        var isFirstSnapshot = true
        var announcedCompleted = Set<String>()
        for await tasks in container.downloadManager.downloads {
            self.downloads = tasks
            if isFirstSnapshot {
                announcedCompleted = Set(tasks
                    .filter { foundryDownloadPhase($0.state) == .completed }
                    .map { $0.id })
                isFirstSnapshot = false
                continue
            }
            let newlyCompleted = tasks.filter {
                foundryDownloadPhase($0.state) == .completed && !announcedCompleted.contains($0.id)
            }
            for task in newlyCompleted {
                announcedCompleted.insert(task.id)
                handleDownloadCompleted(task)
            }
        }
    }

    private func handleDownloadCompleted(_ task: DownloadTask) {
        if task.ephemeral {
            let url = URL(fileURLWithPath: task.targetPath)
            if task.preview {
                foundryPresentDocumentPreview(url: url, title: task.filename)
            } else {
                foundryPresentShareSheet(url: url)
            }
            // Keep the completed row in Transfers under Finished (Previewed / Opened).
            notice = nil
        } else {
            notice = "Downloaded \(task.filename) to \(task.destinationLabel)"
        }
    }

    func retryDownload(id: String) {
        Task { @MainActor in
            _ = try? await container.downloadManager.retry(id: id)
            container.downloadManager.start()
        }
    }

    func removeDownload(id: String) {
        Task { @MainActor in
            _ = try? await container.downloadManager.remove(id: id)
        }
    }

    func observeUploads() async {
        // Seed from the first persisted snapshot so restored finished uploads do not replay
        // completion notices/refreshes on launch.
        var isFirstSnapshot = true
        var announcedCompleted = Set<String>()
        for await tasks in container.uploadManager.uploads {
            self.uploads = tasks
            if isFirstSnapshot {
                announcedCompleted = Set(tasks
                    .filter { foundryUploadPhase($0.state) == .completed }
                    .map { $0.id })
                isFirstSnapshot = false
                continue
            }
            let newlyCompleted = tasks.filter {
                foundryUploadPhase($0.state) == .completed && !announcedCompleted.contains($0.id)
            }
            if !newlyCompleted.isEmpty {
                for task in newlyCompleted {
                    announcedCompleted.insert(task.id)
                }
                if let last = newlyCompleted.last {
                    notice = "Uploaded \(last.filename)"
                }
                refresh()
                refreshLibrary()
            }
        }
    }

    /// Re-reads the persisted transfer queues and reconciles interrupted work.
    func refreshUploads() {
        Task { @MainActor in
            _ = try? await container.uploadManager.reload()
            _ = try? await container.downloadManager.reload()
        }
        container.uploadManager.start()
        container.downloadManager.start()
    }

    /// Called when the app returns to the foreground or Transfers appears: finishes reconciling
    /// any upload whose server-side bytes landed while the app was suspended.
    func resumeUploads() {
        refreshUploads()
        UploadScheduler.shared.schedule()
    }

    func observeLibraryState() async {
        for await state in container.libraryStateHolder.state {
            self.libraryState = state
            handlePendingTrashRestore(state)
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

    /// Empty-state "Browse files": jump to the Files tab at the root with any search cleared
    /// so the user always lands on a usable listing rather than a stale search or folder.
    func browseFilesFromEmptyState() {
        container.browseStateHolder.clearSearch()
        selectedTab = .files
        container.browseStateHolder.open(path: "")
    }

    // MARK: - File actions

    func requestNewFolder() {
        namePromptText = ""
        namePrompt = BrowseNamePrompt(
            kind: .newFolder,
            title: "New folder",
            fieldLabel: "Folder name",
            confirmTitle: "Create folder"
        )
    }

    func requestRename(path: String, name: String) {
        namePromptText = name
        namePrompt = BrowseNamePrompt(
            kind: .rename(path: path),
            title: "Rename",
            fieldLabel: "New name",
            confirmTitle: "Rename"
        )
    }

    func cancelNamePrompt() {
        namePrompt = nil
        namePromptText = ""
    }

    /// Inline validation for the New folder / Rename alert (blank, `/`, duplicates, unchanged).
    /// `nil` means the value can be confirmed.
    var namePromptValidationError: String? {
        guard let prompt = namePrompt else { return nil }
        let trimmed = namePromptText.trimmingCharacters(in: .whitespacesAndNewlines)
        switch prompt.kind {
        case .newFolder:
            if trimmed.isEmpty { return "Enter a folder name." }
            if trimmed.contains("/") { return "Folder names cannot contain /." }
            if browseState.items.contains(where: { $0.name.lowercased() == trimmed.lowercased() }) {
                return "A file or folder with that name already exists here."
            }
            return nil
        case .rename(let path):
            if trimmed.isEmpty { return "Enter a new name." }
            if trimmed.contains("/") { return "Names cannot contain /." }
            let clash = browseState.items.first(where: { $0.name.lowercased() == trimmed.lowercased() })
            if let clash, clash.path != path {
                return "A file or folder with that name already exists here."
            }
            let currentName = path.split(separator: "/").last.map(String.init) ?? path
            if trimmed == currentName { return "Enter a different name." }
            return nil
        }
    }

    var isNamePromptValid: Bool {
        namePrompt != nil && namePromptValidationError == nil
    }

    /// Alert message: the inline validation error when present, otherwise context copy.
    var namePromptMessage: String {
        guard let prompt = namePrompt else { return "" }
        if let error = namePromptValidationError {
            return error
        }
        switch prompt.kind {
        case .newFolder:
            let location = browseState.path.isEmpty ? "Root" : "/\(browseState.path)"
            return "Creates a folder inside \(location)."
        case .rename(let path):
            return "Currently at \(path)."
        }
    }

    func confirmNamePrompt() {
        guard isNamePromptValid, let prompt = namePrompt else { return }
        let trimmed = namePromptText.trimmingCharacters(in: .whitespacesAndNewlines)
        namePrompt = nil
        namePromptText = ""
        switch prompt.kind {
        case .newFolder:
            container.browseStateHolder.createDirectory(name: trimmed)
        case .rename(let path):
            let parent: String
            if let slash = path.lastIndex(of: "/") {
                parent = String(path[..<slash])
            } else {
                parent = ""
            }
            let destination = parent.isEmpty ? trimmed : "\(parent)/\(trimmed)"
            if destination != path {
                container.browseStateHolder.rename(path: path, destination: destination)
            }
        }
    }

    func requestDelete(path: String) {
        deletePrompt = BrowseDeletePrompt(path: path)
    }

    func confirmDeletePrompt(_ prompt: BrowseDeletePrompt) {
        deletePrompt = nil
        container.browseStateHolder.delete(path: prompt.path)
    }

    func cancelDeletePrompt() {
        deletePrompt = nil
    }

    func extractArchive(path: String) {
        container.browseStateHolder.extractArchive(path: path)
    }

    func downloadArchive(path: String, name: String) {
        guard let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else {
            notice = "Archive download failed: Documents directory is unavailable"
            return
        }
        let fallback = path.split(separator: "/").last.map(String.init) ?? "archive"
        let baseName = safeFileName(name: name.isEmpty ? fallback : name, fallback: "archive")
        let archiveName = baseName.lowercased().hasSuffix(".zip") ? baseName : "\(baseName).zip"
        let target = documents.appendingPathComponent(archiveName).path
        notice = "Downloading \(archiveName)…"

        Task { @MainActor in
            _ = try? await container.downloadManager.enqueue(
                serverPath: path,
                targetPath: target,
                filename: archiveName,
                destinationLabel: "Documents",
                totalBytes: Int64(0),
                archive: true,
                ephemeral: false,
                preview: false
            )
            container.downloadManager.start()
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

    func confirmInsecureConnect() {
        loginStateHolder.confirmInsecureConnect()
    }

    func cancelInsecureConnect() {
        loginStateHolder.cancelInsecureConnect()
    }

    func disconnect() {
        editor = nil
        imagePreview = nil
        closeMediaPlayer()
        notice = nil
        showingUploadImporter = false
        libraryPrompt = nil
        pendingTrashRestore = nil
        namePrompt = nil
        namePromptText = ""
        deletePrompt = nil
        externalOpenPrompt = nil
        selectedTab = .files
        librarySection = .favourites
        versionsLookupPath = ""
        pendingLibraryOpen = nil
        container.browseStateHolder.clearSearch()
        // Clears credentials/error state left in the Connect form, including the raw token.
        loginStateHolder.reset()
        SyncScheduler.shared.cancel()
        Task { @MainActor in
            try? await container.disconnectAndWipe()
            cacheUsage = nil
        }
    }

    func postNotice(_ message: String) {
        notice = message
    }

    // MARK: - Settings (theme, cache, server info)

    /// Current server address for Settings; `session` is authoritative while signed in.
    var serverURL: String {
        if let url = session?.serverUrl, !url.isEmpty { return url }
        return container.settingsStore.serverUrl ?? ""
    }

    /// Root SwiftUI color scheme override: `nil` follows the device.
    var preferredColorScheme: ColorScheme? {
        if themeMode == .light { return .light }
        if themeMode == .dark { return .dark }
        return nil
    }

    func setThemeMode(_ mode: ThemeMode) {
        themeMode = mode
        container.themeSettings.setThemeMode(mode: mode)
    }

    /// Measures removable temporary/staging files and cached index rows off the main thread.
    func refreshCacheUsage() async {
        if let usage = try? await container.cacheUsage() {
            cacheUsage = usage
        }
    }

    /// Clears shared cached listings/queues and temporary files, then reports the outcome.
    /// Pending uploads/downloads are protected; Documents downloads are untouched.
    func clearCache() async {
        guard !clearingCache else { return }
        clearingCache = true
        defer { clearingCache = false }

        guard let result = try? await container.clearCache() else {
            notice = "Couldn't clear cache"
            return
        }
        cacheUsage = result.usage
        if result.success {
            notice = "Cache cleared"
            rebuildCacheAfterClear()
        } else {
            notice = result.errorMessage ?? "Couldn't clear cache"
        }
    }

    /// Rebuilds offline browsing from the server after the cache/cursor was reset.
    private func rebuildCacheAfterClear() {
        Task { @MainActor in
            _ = try? await container.syncEngine.sync()
            refresh()
            refreshLibrary()
        }
    }

    // MARK: - Uploads

    func presentUploadImporter() {
        showingUploadImporter = true
    }

    /// Copies picked documents into the app sandbox, queues them for the current
    /// browse directory, starts processing, and submits the background continuation task.
    func enqueueUploads(_ urls: [URL]) {
        guard !urls.isEmpty else { return }
        // Capture the current browse directory once for the whole batch.
        let targetDirectory = container.browseStateHolder.state.value.path

        Task { @MainActor in
            var queued = 0
            var lastFailure: String?
            for url in urls {
                do {
                    let localURL = try await copyToUploadSandbox(url)
                    let result = try await container.uploadManager.enqueue(
                        localPath: localURL.path,
                        destination: targetDirectory
                    )
                    if uploadTaskValue(result) != nil {
                        queued += 1
                    } else {
                        lastFailure = failureMessage(result) ?? "Unknown error"
                        try? FileManager.default.removeItem(at: localURL.deletingLastPathComponent())
                    }
                } catch {
                    lastFailure = error.localizedDescription
                }
            }

            if queued > 0 {
                if let lastFailure {
                    notice = "Queued \(queued) file(s); last error: \(lastFailure)"
                } else {
                    notice = queued == 1 ? "Queued 1 file" : "Queued \(queued) files"
                }
                container.uploadManager.start()
                UploadScheduler.shared.schedule()
            } else if let lastFailure {
                notice = "Upload failed: \(lastFailure)"
            }
        }
    }

    /// Copies a security-scoped picker URL into Application Support and returns the
    /// sandboxed file URL. The copy runs off the main actor so large files do not jank UI.
    private func copyToUploadSandbox(_ source: URL) async throws -> URL {
        try await Task.detached(priority: .userInitiated) {
            let fileManager = FileManager.default
            let base = try uploadSandboxDirectory()
            let scoped = source.startAccessingSecurityScopedResource()
            defer {
                if scoped { source.stopAccessingSecurityScopedResource() }
            }

            let name = source.lastPathComponent.isEmpty ? "upload.bin" : source.lastPathComponent
            let folder = base.appendingPathComponent(UUID().uuidString, isDirectory: true)
            try fileManager.createDirectory(at: folder, withIntermediateDirectories: true)
            let target = folder.appendingPathComponent(name)
            do {
                try fileManager.copyItem(at: source, to: target)
                return target
            } catch {
                try? fileManager.removeItem(at: folder)
                throw error
            }
        }.value
    }

    func retryUpload(id: String) {
        Task { @MainActor in
            try? await container.uploadManager.retry(id: id)
            container.uploadManager.start()
            UploadScheduler.shared.schedule()
        }
    }

    func removeUpload(id: String) {
        Task { @MainActor in
            try? await container.uploadManager.remove(id: id)
        }
    }

    // MARK: - Library

    func refreshLibrary() {
        container.libraryStateHolder.refresh()
    }

    func toggleFavorite(path: String, announce: Bool = false) {
        let wasFavourite = libraryState.favorites.contains(path)
        container.libraryStateHolder.toggleFavorite(path: path)
        FoundryHaptics.light()
        if announce {
            let name = foundryBasename(path)
            notice = wasFavourite ? "Removed \(name) from favourites" : "Added \(name) to favourites"
        }
    }

    func loadVersions(path: String) {
        container.libraryStateHolder.loadVersions(path: path)
    }

    /// "Version history" from the file actions sheet: switches to Library → Versions
    /// with the path filled in and loaded.
    func openVersionHistory(path: String) {
        pendingTrashRestore = nil
        libraryPrompt = nil
        versionsLookupPath = path
        librarySection = .versions
        selectedTab = .library
        container.libraryStateHolder.loadVersions(path: path)
    }

    /// Loads versions for the path currently typed in the Versions lookup field.
    func loadVersionsFromLookup() {
        let trimmed = versionsLookupPath.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        container.libraryStateHolder.loadVersions(path: trimmed)
    }

    /// Opens a favourite/recent path from Library: the current listing is checked first, then
    /// the parent directory is loaded and the item is opened using its real type
    /// (folder navigates in; text/image/video/audio open their viewer; other files download).
    func openFromLibrary(path: String) {
        container.browseStateHolder.clearSearch()
        let normalizedTarget = foundryNormalizedPath(path)
        if let entry = browseState.items.first(where: { foundryNormalizedPath($0.path) == normalizedTarget }) {
            pendingLibraryOpen = nil
            performPrimaryAction(on: FileActionTarget(entry: entry))
            selectedTab = .files
            return
        }
        pendingLibraryOpen = path
        selectedTab = .files
        container.browseStateHolder.open(path: foundryNormalizedPath(foundryParentPath(path)))
    }

    private func handlePendingLibraryOpen(_ state: BrowseUiState) {
        guard let target = pendingLibraryOpen, !state.loading else { return }
        let parent = foundryNormalizedPath(foundryParentPath(target))
        guard foundryNormalizedPath(state.path) == parent else { return }
        pendingLibraryOpen = nil
        if state.error != nil { return }
        let normalizedTarget = foundryNormalizedPath(target)
        if let entry = state.items.first(where: { foundryNormalizedPath($0.path) == normalizedTarget }) {
            performPrimaryAction(on: FileActionTarget(entry: entry))
        } else {
            notice = "Couldn't find \(target)"
        }
    }

    /// Starts a trash restore without renaming. If the shared state holder publishes a
    /// failure, `observeLibraryState` offers the rename fallback.
    func restoreTrash(id: Int64, originalPath: String) {
        libraryPrompt = nil
        pendingTrashRestore = PendingTrashRestore(
            id: id,
            originalPath: originalPath,
            baselineError: libraryState.error,
            prompted: false
        )
        container.libraryStateHolder.restoreTrash(id: id, rename: false)
    }

    func requestPurgeTrash(id: Int64, originalPath: String) {
        libraryPrompt = LibraryPrompt(
            title: "Delete forever?",
            message: "“\(originalPath)” will be permanently deleted. This cannot be undone.",
            confirmTitle: "Delete forever",
            confirmIsDestructive: true,
            action: .purgeTrash(trashId: id, name: foundryBasename(originalPath))
        )
    }

    func requestRestoreVersion(id: Int64, version: Int64, path: String) {
        libraryPrompt = LibraryPrompt(
            title: "Restore this version?",
            message: "“\(path)” will be replaced by version v\(version). The current copy stays in history.",
            confirmTitle: "Restore",
            confirmIsDestructive: false,
            action: .restoreVersion(versionId: id, version: version)
        )
    }

    func confirmLibraryPrompt(_ prompt: LibraryPrompt) {
        libraryPrompt = nil
        switch prompt.action {
        case .restoreTrashRenamed(let trashId):
            if var pending = pendingTrashRestore, pending.id == trashId {
                pending.prompted = true
                pending.baselineError = libraryState.error
                pendingTrashRestore = pending
            }
            container.libraryStateHolder.restoreTrash(id: trashId, rename: true)
        case .purgeTrash(let trashId, let name):
            container.libraryStateHolder.purgeTrash(id: trashId)
            notice = "Deleted \(name) forever"
        case .restoreVersion(let versionId, let version):
            container.libraryStateHolder.restoreVersion(id: versionId)
            notice = "Restored version v\(version)"
        }
    }

    func cancelLibraryPrompt() {
        libraryPrompt = nil
        pendingTrashRestore = nil
        if libraryState.error != nil {
            // LibraryStateHolder does not have a clearError intent; refresh resets `error`
            // so the next failed restore publishes a fresh state update.
            container.libraryStateHolder.refresh()
        }
    }

    /// LibraryUiState carries only a human-readable error string (no error code), so
    /// any failed restore is treated as a possible path conflict and offers a rename.
    private func handlePendingTrashRestore(_ state: LibraryUiState) {
        guard var pending = pendingTrashRestore else { return }
        let stillInTrash = state.trash.contains { entry in entry.id == pending.id }
        if !stillInTrash {
            // Restored successfully (the trash list refreshed without this entry).
            pendingTrashRestore = nil
            notice = "Restored \(foundryBasename(pending.originalPath))"
            if state.error != nil {
                // Clear the stale error left by the earlier conflict response.
                container.libraryStateHolder.refresh()
            }
            return
        }
        guard !pending.prompted, !state.loading, let error = state.error, error != pending.baselineError else {
            return
        }
        pending.prompted = true
        pendingTrashRestore = pending
        libraryPrompt = LibraryPrompt(
            title: "Restore conflict",
            message: "Restoring “\(pending.originalPath)” failed: \(error)\n\nRestore it with a new name instead?",
            confirmTitle: "Restore with new name",
            confirmIsDestructive: false,
            action: .restoreTrashRenamed(trashId: pending.id)
        )
    }

    // MARK: - Entry taps and viewers

    func onEntryTap(_ entry: FileEntryDto) {
        performPrimaryAction(on: FileActionTarget(entry: entry))
    }

    func onSearchHitTap(_ hit: SearchHitDto) {
        performPrimaryAction(on: FileActionTarget(hit: hit))
    }

    /// The capability-driven primary action, shared by row taps and the first row of the
    /// file actions sheet: folders open, text edits, images preview, video/audio play and
    /// everything else (binaries, archives) downloads.
    func performPrimaryAction(on target: FileActionTarget) {
        if target.isDir {
            open(path: target.path)
            return
        }
        if target.isDocument {
            previewDocument(path: target.path, name: target.name)
            return
        }
        switch target.kind {
        case .text:
            openEditor(path: target.path)
        case .image:
            openImage(path: target.path)
        case .video:
            openMedia(path: target.path, isVideo: true)
        case .audio:
            openMedia(path: target.path, isVideo: false)
        case .folder, .archive, .file:
            download(path: target.path)
        }
    }

    // MARK: - Editor

    func closeEditor() {
        editor = nil
    }

    func updateEditorContent(_ content: String) {
        guard var current = editor else { return }
        current.content = content
        editor = current
    }

    /// Reloads the file from the server (used by the 412 conflict banner's Reload action).
    func reloadEditor() {
        guard let path = editor?.path else { return }
        openEditor(path: path, reloading: true)
    }

    func dismissEditorError() {
        guard var current = editor else { return }
        current.error = nil
        editor = current
    }

    func saveEditor() {
        guard var current = editor, current.canSave else { return }
        let path = current.path
        let content = current.content
        current.saving = true
        current.error = nil
        editor = current

        Task { @MainActor in
            do {
                let result = try await container.fileRepository.saveText(
                    path: path,
                    content: content,
                    etag: current.etag
                )
                guard var latest = editor, latest.path == path else { return }
                if isSuccess(result) {
                    latest.saving = false
                    latest.error = nil
                    latest.conflict = false
                    latest.savedContent = content
                    editor = latest
                    notice = "Saved \(foundryBasename(path))"
                    refresh()

                    // Refresh the validator so the next save is conflict-checked
                    // against the version we just wrote.
                    if let refreshed = try? await container.fileRepository.readText(path: path),
                       let file = textFileValue(refreshed),
                       var currentEditor = editor,
                       currentEditor.path == path {
                        currentEditor.etag = file.etag
                        editor = currentEditor
                    }
                } else {
                    let conflict = isConflict(result)
                    latest.saving = false
                    latest.conflict = conflict
                    latest.error = failureMessage(result) ?? "Failed to save file"
                    editor = latest
                    if conflict { FoundryHaptics.warning() }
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

    private func openEditor(path: String, reloading: Bool = false) {
        editor = EditorScreenState(path: path)
        Task { @MainActor in
            do {
                let result = try await container.fileRepository.readText(path: path)
                guard editor?.path == path else { return }
                if let file = textFileValue(result) {
                    editor = EditorScreenState(
                        path: path,
                        content: file.content,
                        savedContent: file.content,
                        etag: file.etag,
                        loading: false,
                        saving: false,
                        conflict: false,
                        loaded: true,
                        error: nil
                    )
                    if reloading {
                        notice = "Reloaded \(foundryBasename(path))"
                    }
                } else {
                    editor = EditorScreenState(
                        path: path,
                        content: "",
                        savedContent: "",
                        etag: nil,
                        loading: false,
                        saving: false,
                        conflict: false,
                        loaded: false,
                        error: failureMessage(result) ?? "Failed to read file"
                    )
                }
            } catch {
                guard editor?.path == path else { return }
                editor = EditorScreenState(
                    path: path,
                    content: "",
                    savedContent: "",
                    etag: nil,
                    loading: false,
                    saving: false,
                    conflict: false,
                    loaded: false,
                    error: error.localizedDescription
                )
            }
        }
    }

    // MARK: - Image preview

    private func openImage(path: String) {
        let entry = browseState.items.first(where: { $0.path == path })
        openImage(
            path: path,
            sizeBytes: entry?.size,
            mimeType: entry?.mimeType,
            modified: entry?.modified
        )
    }

    private func openImage(path: String, sizeBytes: Int64?, mimeType: String?, modified: String?) {
        imagePreview = ImagePreviewScreenState(
            path: path,
            data: nil,
            loading: true,
            error: nil,
            sizeBytes: sizeBytes,
            mimeType: mimeType,
            modified: modified
        )
        Task { @MainActor in
            do {
                let result = try await container.fileRepository.readBytes(path: path)
                guard let current = imagePreview, current.path == path else { return }
                if let bytes = byteArrayValue(result) {
                    imagePreview = ImagePreviewScreenState(
                        path: path,
                        data: bytes.toData(),
                        loading: false,
                        error: nil,
                        sizeBytes: current.sizeBytes,
                        mimeType: current.mimeType,
                        modified: current.modified
                    )
                } else {
                    imagePreview = ImagePreviewScreenState(
                        path: path,
                        data: nil,
                        loading: false,
                        error: failureMessage(result) ?? "Failed to load image",
                        sizeBytes: current.sizeBytes,
                        mimeType: current.mimeType,
                        modified: current.modified
                    )
                }
            } catch {
                guard let current = imagePreview, current.path == path else { return }
                imagePreview = ImagePreviewScreenState(
                    path: path,
                    data: nil,
                    loading: false,
                    error: error.localizedDescription,
                    sizeBytes: current.sizeBytes,
                    mimeType: current.mimeType,
                    modified: current.modified
                )
            }
        }
    }

    func retryImagePreview() {
        guard let current = imagePreview else { return }
        openImage(
            path: current.path,
            sizeBytes: current.sizeBytes,
            mimeType: current.mimeType,
            modified: current.modified
        )
    }

    // MARK: - Documents (Quick Look preview / external open)

    /// Downloads a supported document to a temporary file and opens it in Quick Look.
    func previewDocument(path: String, name: String) {
        enqueueTemporaryDownload(path: path, name: name, preview: true)
    }

    /// Asks for confirmation before downloading and handing a file to another app.
    func requestExternalOpen(path: String, name: String) {
        externalOpenPrompt = ExternalOpenPrompt(path: path, name: name)
    }

    func confirmExternalOpen(_ prompt: ExternalOpenPrompt) {
        externalOpenPrompt = nil
        openExternally(path: prompt.path, name: prompt.name)
    }

    func cancelExternalOpen() {
        externalOpenPrompt = nil
    }

    /// Downloads a file and presents the system share sheet so another app can open it.
    func openExternally(path: String, name: String) {
        enqueueTemporaryDownload(path: path, name: name, preview: false)
    }

    private func enqueueTemporaryDownload(path: String, name: String, preview: Bool) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedName = safeFileName(name: trimmed, fallback: "file")
        let folder = preview ? "preview" : "external"
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(folder, isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let target = directory.appendingPathComponent(resolvedName)
        notice = "Preparing \(resolvedName)…"

        Task { @MainActor in
            _ = try? await container.downloadManager.enqueue(
                serverPath: path,
                targetPath: target.path,
                filename: resolvedName,
                destinationLabel: preview ? "Quick Look" : "External app",
                totalBytes: Int64(0),
                archive: false,
                ephemeral: true,
                preview: preview
            )
            container.downloadManager.start()
        }
    }

    func download(path: String) {
        let name = safeFileName(name: path, fallback: "download")
        guard let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else {
            notice = "Download failed: Documents directory is unavailable"
            return
        }
        let target = documents.appendingPathComponent(name).path
        let entry = browseState.items.first(where: { $0.path == path })
        notice = "Downloading \(name)…"

        Task { @MainActor in
            _ = try? await container.downloadManager.enqueue(
                serverPath: path,
                targetPath: target,
                filename: name,
                destinationLabel: "Documents",
                totalBytes: entry?.size ?? Int64(0),
                archive: false,
                ephemeral: false,
                preview: false
            )
            container.downloadManager.start()
        }
    }

    // MARK: - Media playback

    private func openMedia(path: String, isVideo: Bool) {
        stopActivePlayer()
        deactivateAudioSession()
        authReauthAttempts = 0
        rateLimitPlaybackAttempts = 0
        mediaPlayer = MediaScreenState(path: path, isVideo: isVideo, loading: true)
        loadMediaAndStart(path: path, isVideo: isVideo, resumeAt: 0, autoPlay: true)
    }

    private func loadMediaAndStart(
        path: String,
        isVideo: Bool,
        resumeAt: Double,
        autoPlay: Bool
    ) {
        Task { @MainActor in
            let result: AppResult
            do {
                result = try await loadMediaURL(path: path, isVideo: isVideo)
            } catch {
                guard mediaPlayer?.path == path else { return }
                mediaPlayer = MediaScreenState(
                    path: path,
                    isVideo: isVideo,
                    url: nil,
                    loading: false,
                    error: error.localizedDescription,
                    resumePosition: resumeAt,
                    autoPlay: autoPlay
                )
                return
            }

            guard mediaPlayer?.path == path else { return }
            if let urlString = stringValue(result), let url = URL(string: urlString) {
                stopActivePlayer()
                let item = AVPlayerItem(url: url)
                let player = AVPlayer(playerItem: item)
                player.automaticallyWaitsToMinimizeStalling = true
                activePlayer = player
                observePlaybackFailure(item: item, player: player, path: path)
                mediaPlayer = MediaScreenState(
                    path: path,
                    isVideo: isVideo,
                    url: urlString,
                    loading: false,
                    error: nil,
                    resumePosition: resumeAt,
                    autoPlay: autoPlay
                )
                configureAudioSession()
                if resumeAt > 0 {
                    let target = CMTime(seconds: resumeAt, preferredTimescale: 600)
                    player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero) { [weak self, weak player] _ in
                        Task { @MainActor [weak self, weak player] in
                            guard let self, let player, self.activePlayer === player else { return }
                            if autoPlay { player.play() }
                        }
                    }
                } else if autoPlay {
                    player.play()
                }
            } else {
                mediaPlayer = MediaScreenState(
                    path: path,
                    isVideo: isVideo,
                    url: nil,
                    loading: false,
                    error: failureMessage(result) ?? "Failed to load media",
                    resumePosition: resumeAt,
                    autoPlay: autoPlay
                )
            }
        }
    }

    private func loadMediaURL(path: String, isVideo: Bool) async throws -> AppResult {
        if isVideo {
            return try await container.fileRepository.hlsUrl(path: path)
        }
        return try await container.fileRepository.mediaUrl(path: path)
    }

    func retryMediaPlayer() {
        guard let media = mediaPlayer else { return }
        authReauthAttempts = 0
        rateLimitPlaybackAttempts = 0
        stopActivePlayer()
        deactivateAudioSession()
        mediaPlayer = MediaScreenState(
            path: media.path,
            isVideo: media.isVideo,
            loading: true,
            resumePosition: media.resumePosition,
            autoPlay: media.autoPlay
        )
        loadMediaAndStart(
            path: media.path,
            isVideo: media.isVideo,
            resumeAt: media.resumePosition,
            autoPlay: media.autoPlay
        )
    }

    func closeMediaPlayer() {
        stopActivePlayer()
        deactivateAudioSession()
        authReauthAttempts = 0
        rateLimitPlaybackAttempts = 0
        mediaPlayer = nil
    }

    /// Called from `MediaPlayerView.onDisappear` so the player is always torn down
    /// even if the cover is dismissed without going through the Back button.
    func cleanupMediaPlayerOnDismiss() {
        stopActivePlayer()
        deactivateAudioSession()
    }

    private func observePlaybackFailure(
        item: AVPlayerItem,
        player: AVPlayer,
        path: String
    ) {
        playerItemObservation = item.observe(\.status, options: [.new]) { [weak self, weak player] observedItem, _ in
            Task { @MainActor [weak self, weak player] in
                guard let self, let player, self.activePlayer === player,
                      self.mediaPlayer?.path == path else { return }
                if observedItem.status == .readyToPlay {
                    // Stream became ready; playback success resets the budgets below.
                } else if observedItem.status == .failed {
                    let statusCode = Self.mediaHttpFailureCode(
                        item: observedItem,
                        error: observedItem.error
                    )
                    self.handlePlaybackFailure(
                        item: observedItem,
                        player: player,
                        path: path,
                        statusCode: statusCode
                    )
                }
            }
        }

        playerStatusObservation = player.observe(\.timeControlStatus, options: [.new]) { [weak self, weak player] observedPlayer, _ in
            Task { @MainActor [weak self, weak player] in
                guard let self, let player, self.activePlayer === player,
                      let current = self.mediaPlayer, current.path == path else { return }
                if observedPlayer.timeControlStatus == .playing {
                    // Only reset the retry budgets once media is actually playing; HLS can
                    // become ready before a segment request is rejected.
                    self.authReauthAttempts = 0
                    self.rateLimitPlaybackAttempts = 0
                    self.updateMediaAutoPlay(path: path, value: true)
                } else if observedPlayer.timeControlStatus == .paused,
                          observedPlayer.currentItem?.status == .readyToPlay {
                    self.updateMediaAutoPlay(path: path, value: false)
                }
            }
        }

        // HLS failures often surface as an error-log entry (with the HTTP status) or
        // FailedToPlayToEndTime instead of changing item.status.
        let logObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemNewErrorLogEntry,
            object: item,
            queue: .main
        ) { [weak self, weak player] note in
            let observedItem = note.object as? AVPlayerItem
            guard let code = Self.mediaHttpFailureCode(item: observedItem, error: nil),
                  code == 401 || code == 403 || code == 429 else { return }
            Task { @MainActor [weak self, weak player] in
                guard let self, let player, self.activePlayer === player else { return }
                self.handlePlaybackFailure(
                    item: observedItem,
                    player: player,
                    path: path,
                    statusCode: code
                )
            }
        }
        let failedObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemFailedToPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self, weak player] note in
            let observedItem = note.object as? AVPlayerItem
            let error = note.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? Error
            let code = Self.mediaHttpFailureCode(item: observedItem, error: error)
            Task { @MainActor [weak self, weak player] in
                guard let self, let player, self.activePlayer === player else { return }
                self.handlePlaybackFailure(
                    item: observedItem,
                    player: player,
                    path: path,
                    statusCode: code
                )
            }
        }
        playbackNotificationObservers = [logObserver, failedObserver]
    }

    private func handlePlaybackFailure(
        item: AVPlayerItem?,
        player: AVPlayer,
        path: String,
        statusCode: Int?
    ) {
        guard activePlayer === player,
              let current = mediaPlayer,
              current.path == path,
              !current.loading else { return }

        let resumeAt = playbackPosition(of: player)
        let shouldPlay = current.autoPlay
        stopActivePlayer()
        deactivateAudioSession()

        let isAuth = statusCode == 401 || statusCode == 403
        let isRateLimited = statusCode == 429

        if isAuth, authReauthAttempts < Self.maxAutomaticMediaReauth {
            authReauthAttempts += 1
            mediaPlayer = MediaScreenState(
                path: path,
                isVideo: current.isVideo,
                url: nil,
                loading: true,
                error: nil,
                resumePosition: resumeAt,
                autoPlay: shouldPlay
            )
            loadMediaAndStart(
                path: path,
                isVideo: current.isVideo,
                resumeAt: resumeAt,
                autoPlay: shouldPlay
            )
        } else if isRateLimited, rateLimitPlaybackAttempts < Self.maxAutomaticRateLimitRetries {
            // HLS playlist/segment routes share the server's API rate limiter; back off
            // briefly and request a fresh signed URL instead of hammering.
            rateLimitPlaybackAttempts += 1
            mediaPlayer = MediaScreenState(
                path: path,
                isVideo: current.isVideo,
                url: nil,
                loading: true,
                error: nil,
                resumePosition: resumeAt,
                autoPlay: shouldPlay
            )
            playbackRetryTask = Task { @MainActor [weak self] in
                try? await Task.sleep(nanoseconds: Self.rateLimitPlaybackRetryDelayNs)
                guard let self, !Task.isCancelled,
                      let pending = self.mediaPlayer,
                      pending.path == path, pending.loading else { return }
                self.loadMediaAndStart(
                    path: path,
                    isVideo: current.isVideo,
                    resumeAt: resumeAt,
                    autoPlay: shouldPlay
                )
            }
        } else {
            let failureMessage: String
            if isAuth {
                failureMessage = "Signed media link was rejected (HTTP 401/403)."
            } else if isRateLimited {
                failureMessage = "The server is rate limiting requests. Try again in a moment."
            } else {
                failureMessage = item?.error?.localizedDescription ?? "Unable to play this media"
            }
            mediaPlayer = MediaScreenState(
                path: path,
                isVideo: current.isVideo,
                url: current.url,
                loading: false,
                error: failureMessage,
                resumePosition: resumeAt,
                autoPlay: shouldPlay
            )
        }
    }

    private func updateMediaAutoPlay(path: String, value: Bool) {
        guard let current = mediaPlayer, current.path == path, current.autoPlay != value else { return }
        var updated = current
        updated.autoPlay = value
        mediaPlayer = updated
    }

    private func playbackPosition(of player: AVPlayer?) -> Double {
        guard let player else { return 0 }
        let seconds = CMTimeGetSeconds(player.currentTime())
        return seconds.isFinite && seconds > 0 ? seconds : 0
    }

    private static func mediaHttpFailureCode(item: AVPlayerItem?, error: Error?) -> Int? {
        if let events = item?.errorLog()?.events {
            for event in events.reversed() {
                if event.errorStatusCode == 401 || event.errorStatusCode == 403 || event.errorStatusCode == 429 {
                    return Int(event.errorStatusCode)
                }
            }
        }
        if let nsError = error as NSError? {
            var current: NSError? = nsError
            var depth = 0
            while let err = current, depth < 8 {
                if err.domain == NSURLErrorDomain && (err.code == 401 || err.code == 403 || err.code == 429) {
                    return err.code
                }
                current = err.userInfo[NSUnderlyingErrorKey] as? NSError
                depth += 1
            }
        }
        return nil
    }

    private func stopActivePlayer() {
        playbackRetryTask?.cancel()
        playbackRetryTask = nil
        playerItemObservation?.invalidate()
        playerItemObservation = nil
        playerStatusObservation?.invalidate()
        playerStatusObservation = nil
        for observer in playbackNotificationObservers {
            NotificationCenter.default.removeObserver(observer)
        }
        playbackNotificationObservers = []
        activePlayer?.pause()
        activePlayer?.replaceCurrentItem(with: nil)
        activePlayer = nil
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            // Non-fatal: playback still uses the default session where possible.
        }
    }

    private func deactivateAudioSession() {
        try? AVAudioSession.sharedInstance().setActive(false, options: [.notifyOthersOnDeactivation])
    }

    // MARK: - AppResult bridging

    private func isSuccess(_ result: AppResult) -> Bool {
        return (result as? AppResultSuccess<AnyObject>) != nil
    }

    private func stringValue(_ result: AppResult) -> String? {
        guard let success = result as? AppResultSuccess<AnyObject> else { return nil }
        return success.value as? String
    }

    private func textFileValue(_ result: AppResult) -> TextFile? {
        guard let success = result as? AppResultSuccess<AnyObject> else { return nil }
        return success.value as? TextFile
    }

    private func byteArrayValue(_ result: AppResult) -> KotlinByteArray? {
        guard let success = result as? AppResultSuccess<AnyObject> else { return nil }
        return success.value as? KotlinByteArray
    }

    private func uploadTaskValue(_ result: AppResult) -> UploadTask? {
        guard let success = result as? AppResultSuccess<AnyObject> else { return nil }
        return success.value as? UploadTask
    }

    private func failureMessage(_ result: AppResult) -> String? {
        guard let failure = result as? AppResultFailure else { return nil }
        return message(for: failure.error)
    }

    /// HTTP 412 means the text file changed on the server since it was opened.
    private func isConflict(_ result: AppResult) -> Bool {
        guard let failure = result as? AppResultFailure,
              let http = failure.error as? AppErrorHttp else { return false }
        return http.status == 412
    }

    private func message(for error: AppError) -> String {
        if let network = error as? AppErrorNetwork { return network.message }
        if let http = error as? AppErrorHttp {
            if http.status == 412 {
                return "File changed on the server. Reopen it to load the latest version."
            }
            if http.status == 429 {
                if http.message.localizedCaseInsensitiveContains("try again") {
                    return http.message
                }
                return "\(http.message) Try again in a moment."
            }
            return http.message
        }
        if let unexpected = error as? AppErrorUnexpected { return unexpected.message }
        if let validation = error as? AppErrorValidation { return validation.message }
        return "\(error)"
    }

    deinit {
        playerItemObservation?.invalidate()
        // `stopActivePlayer()` runs on dismiss; releasing the player in deinit
        // tears down playback without touching main-actor state here.
        container.close()
    }
}
