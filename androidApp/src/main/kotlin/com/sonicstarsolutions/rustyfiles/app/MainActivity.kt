package com.sonicstarsolutions.rustyfiles.app

import android.Manifest
import android.app.Activity
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkManager
import com.sonicstarsolutions.rustyfiles.app.ui.browse.BrowseRoute
import com.sonicstarsolutions.rustyfiles.app.ui.browse.BrowseViewModel
import com.sonicstarsolutions.rustyfiles.app.ui.browse.SharedPreferencesBrowsePreferences
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBottomBar
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryNavigationRail
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundrySnackbarHost
import com.sonicstarsolutions.rustyfiles.app.ui.components.RootTab
import com.sonicstarsolutions.rustyfiles.app.ui.components.serverHost
import com.sonicstarsolutions.rustyfiles.app.ui.library.LibraryRoute
import com.sonicstarsolutions.rustyfiles.app.ui.library.LibraryViewModel
import com.sonicstarsolutions.rustyfiles.app.ui.share.ShareDialog
import com.sonicstarsolutions.rustyfiles.app.ui.library.VersionsRequest
import com.sonicstarsolutions.rustyfiles.app.ui.login.LoginRoute
import com.sonicstarsolutions.rustyfiles.app.ui.login.LoginViewModel
import com.sonicstarsolutions.rustyfiles.app.ui.settings.SettingsRoute
import com.sonicstarsolutions.rustyfiles.app.ui.settings.SettingsViewModel
import com.sonicstarsolutions.rustyfiles.app.ui.splash.FoundrySplashScreen
import com.sonicstarsolutions.rustyfiles.app.ui.splash.SPLASH_FADE_MILLIS
import com.sonicstarsolutions.rustyfiles.app.ui.splash.SPLASH_HOLD_MILLIS
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.RustyFileTheme
import com.sonicstarsolutions.rustyfiles.app.ui.transfers.TransfersRoute
import com.sonicstarsolutions.rustyfiles.app.ui.transfers.TransfersViewModel
import com.sonicstarsolutions.rustyfiles.app.upload.UploadConflictPrompt
import com.sonicstarsolutions.rustyfiles.app.upload.UploadIntake
import com.sonicstarsolutions.rustyfiles.app.util.openFileExternally
import com.sonicstarsolutions.rustyfiles.app.work.SyncWorker
import com.sonicstarsolutions.rustyfiles.app.work.UploadWorker
import java.io.File
import com.sonicstarsolutions.rustyfiles.shared.AppContainer
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.settings.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        val app = application as RustyFileApplication
        splashScreen.setKeepOnScreenCondition { !app.startupComplete.value }
        enableEdgeToEdge()

        val container = app.container
        val downloadDir = ((getExternalFilesDir(null) ?: filesDir).absolutePath) + "/downloads"

        setContent {
            val themeMode by container.themeSettings.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            RustyFileTheme(darkTheme = darkTheme) {
                val reducedMotion = FoundryTheme.reducedMotion
                val coldStart = remember { savedInstanceState == null }
                var splashVisible by remember { mutableStateOf(coldStart) }
                val splashAlpha = remember { Animatable(1f) }
                val activityContext = LocalContext.current
                var pendingConnectAfterLocalNetworkPermission by remember { mutableStateOf(false) }
                var localNetworkPermissionRequested by remember { mutableStateOf(false) }
                val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    val shouldConnect = pendingConnectAfterLocalNetworkPermission
                    pendingConnectAfterLocalNetworkPermission = false
                    if (shouldConnect) {
                        // Try the connection even when denied: VPN routes do not need this
                        // permission, while LAN connections will surface the network error.
                        container.loginStateHolder.connect()
                    }
                    if (granted && container.authRepository.session.value != null) {
                        // A restored session may have raced its first refresh against the prompt.
                        container.browseStateHolder.refresh()
                        container.libraryStateHolder.refresh()
                        SyncWorker.syncNow(this@MainActivity)
                    }
                }
                LaunchedEffect(Unit) {
                    if (!coldStart) {
                        splashVisible = false
                        return@LaunchedEffect
                    }
                    val startedAt = SystemClock.uptimeMillis()
                    // Startup restore only reads local storage; the timeout is a safety net.
                    withTimeoutOrNull(2500L) {
                        app.startupComplete.first { it }
                    }
                    val elapsed = SystemClock.uptimeMillis() - startedAt
                    if (elapsed < SPLASH_HOLD_MILLIS) {
                        delay(SPLASH_HOLD_MILLIS - elapsed)
                    }
                    val fadeMillis = if (reducedMotion) 0 else SPLASH_FADE_MILLIS
                    if (fadeMillis > 0) {
                        splashAlpha.animateTo(0f, tween(durationMillis = fadeMillis))
                    } else {
                        splashAlpha.snapTo(0f)
                    }
                    splashVisible = false
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(Modifier.fillMaxSize()) {
                    val session by container.authRepository.session.collectAsStateWithLifecycle()
                    val snackbarHostState = remember { SnackbarHostState() }
                    var wasSignedOut by remember { mutableStateOf(session == null) }
                    var detailOpen by remember { mutableStateOf(false) }
                    var darkMediaOpen by remember { mutableStateOf(false) }
                    val view = LocalView.current

                    // The image/media viewers and the rust splash are dark grounds, so their system bars
                    // need light icons. Read the state during composition so the effect re-runs on changes.
                    val lightSystemBars = !darkTheme && !darkMediaOpen && !splashVisible
                    SideEffect {
                        val window = view.context.findActivity()?.window ?: return@SideEffect
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = lightSystemBars
                        controller.isAppearanceLightNavigationBars = lightSystemBars
                    }

                    LaunchedEffect(session) {
                        val current = session
                        if (current != null) {
                            if (needsLocalNetworkPermission(activityContext) &&
                                !localNetworkPermissionRequested
                            ) {
                                // Existing/restored sessions on Android 17+ need this for LAN hosts.
                                localNetworkPermissionRequested = true
                                localNetworkPermissionLauncher.launch(
                                    Manifest.permission.ACCESS_LOCAL_NETWORK,
                                )
                            }
                            app.refreshAccount()
                            SyncWorker.schedule(this@MainActivity)
                            SyncWorker.syncNow(this@MainActivity)
                            if (container.uploadManager.uploads.value.any {
                                    it.state == UploadState.QUEUED ||
                                        it.state == UploadState.UPLOADING ||
                                        it.state == UploadState.PAUSED
                                }
                            ) {
                                // Resume uploads left QUEUED after a revoked token was replaced.
                                UploadWorker.enqueue(this@MainActivity)
                            }
                            if (wasSignedOut) {
                                wasSignedOut = false
                                snackbarHostState.showSnackbar("Connected to ${serverHost(current.serverUrl)}")
                            }
                        } else {
                            wasSignedOut = true
                            detailOpen = false
                            darkMediaOpen = false
                        }
                    }

                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val isCompact = maxWidth < 600.dp
                        val isTablet = !isCompact

                        Box(Modifier.fillMaxSize()) {
                            if (session == null) {
                                LoginRoute(
                                    viewModel = viewModel(
                                        factory = LoginViewModel.factory(container.loginStateHolder),
                                    ),
                                    isTablet = isTablet,
                                    modifier = Modifier.fillMaxSize(),
                                    onConnect = {
                                        if (needsLocalNetworkPermission(activityContext)) {
                                            pendingConnectAfterLocalNetworkPermission = true
                                            localNetworkPermissionRequested = true
                                            localNetworkPermissionLauncher.launch(
                                                Manifest.permission.ACCESS_LOCAL_NETWORK,
                                            )
                                        } else {
                                            container.loginStateHolder.connect()
                                        }
                                    },
                                )
                            } else {
                                SignedInRoot(
                                    container = container,
                                    uploadIntake = app.uploadIntake,
                                    downloadDir = downloadDir,
                                    isCompact = isCompact,
                                    isTablet = isTablet,
                                    snackbarHostState = snackbarHostState,
                                    themeMode = themeMode,
                                    onThemeModeChange = { mode ->
                                        container.themeSettings.setThemeMode(mode)
                                    },
                                    onDetailVisibilityChanged = { open, darkMedia ->
                                        detailOpen = open
                                        darkMediaOpen = darkMedia
                                    },
                                    onDisconnect = {
                                        container.loginStateHolder.reset()
                                        SyncWorker.cancel(activityContext)
                                        WorkManager.getInstance(activityContext).cancelAllWork()
                                        app.disconnectAndWipe()
                                    },
                                )
                            }
                        }

                        FoundrySnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = if (session != null && isCompact && !detailOpen) 76.dp else 16.dp,
                                ),
                        )
                    }

                    if (splashVisible) {
                        FoundrySplashScreen(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = splashAlpha.value }
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent().changes.forEach { it.consume() }
                                        }
                                    }
                                },
                        )
                    }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Android 17 (API 37)+ blocks LAN sockets for apps targeting 37+ until the
 * runtime ACCESS_LOCAL_NETWORK permission is granted. VPN routes are exempt,
 * so callers should still allow the connection attempt if the user denies it.
 */
private fun needsLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 37 &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) != PackageManager.PERMISSION_GRANTED

@Composable
private fun SignedInRoot(
    container: AppContainer,
    uploadIntake: UploadIntake,
    downloadDir: String,
    isCompact: Boolean,
    isTablet: Boolean,
    snackbarHostState: SnackbarHostState,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDetailVisibilityChanged: (Boolean, Boolean) -> Unit,
    onDisconnect: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = FoundryTheme.colors
    val context: Context = LocalContext.current
    val appContext = context.applicationContext
    val openCacheDir = remember(appContext) { File(appContext.cacheDir, "open").absolutePath }

    // Reconcile uploads and pending downloads interrupted while backgrounded or suspended.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        container.uploadManager.start()
        container.downloadManager.start()
    }

    val browseViewModel: BrowseViewModel = viewModel(
        factory = BrowseViewModel.factory(
            container.browseStateHolder,
            container.fileRepository,
            container.uploadManager,
            container.downloadManager,
            container.libraryStateHolder,
            container.authRepository,
            downloadDir,
            openCacheDir,
            launchExternalApp = { file, mime -> openFileExternally(appContext, file, mime) },
            uploadIntake = uploadIntake,
            preferences = SharedPreferencesBrowsePreferences(appContext),
            fileMover = container.fileMover,
            thumbnailLoader = container.thumbnailLoader,
            bulkOperations = container.bulkOperations,
            annotations = container.annotationsStateHolder,
        ),
    )
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.factory(
            container.libraryStateHolder,
            container.libraryRepository,
            container.authRepository,
            container.bulkOperations,
            container.activityStateHolder,
            container.shareStateHolder,
            onFilesChanged = container.browseStateHolder::onFilesChanged,
        ),
    )
    val transfersViewModel: TransfersViewModel = viewModel(
        factory = TransfersViewModel.factory(
            container.uploadManager,
            container.downloadManager,
            onUploadQueued = { UploadWorker.enqueue(context) },
        ),
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(container),
    )

    val viewer by browseViewModel.viewer.collectAsStateWithLifecycle()
    val uploads by browseViewModel.uploads.collectAsStateWithLifecycle()
    val downloads by browseViewModel.downloads.collectAsStateWithLifecycle()
    val notice by browseViewModel.notice.collectAsStateWithLifecycle()

    var topLevelName by rememberSaveable { mutableStateOf(RootTab.Files.name) }
    val topLevel = runCatching { RootTab.valueOf(topLevelName) }.getOrDefault(RootTab.Files)
    var versionsRequest by remember { mutableStateOf<VersionsRequest?>(null) }
    var versionsNonce by remember { mutableIntStateOf(0) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val badgeCount = uploads.count {
        it.state == UploadState.UPLOADING || it.state == UploadState.QUEUED || it.state == UploadState.FAILED
    } + downloads.count {
        it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED || it.state == DownloadState.FAILED
    }

    val darkMedia = viewer is com.sonicstarsolutions.rustyfiles.app.ui.browse.ViewerScreen.Image ||
        viewer is com.sonicstarsolutions.rustyfiles.app.ui.browse.ViewerScreen.Media
    LaunchedEffect(viewer != null, darkMedia, settingsOpen) {
        onDetailVisibilityChanged(viewer != null || settingsOpen, viewer != null && darkMedia)
    }

    // Above every route, so a conflict is asked about wherever the user is.
    UploadConflictPrompt(uploadIntake, uploads)

    // Files staged before the process died are still waiting to be queued.
    LaunchedEffect(uploadIntake) {
        launch { uploadIntake.notices.collect { snackbarHostState.showSnackbar(it) } }
        uploadIntake.resume()
    }

    // Transient confirmations (downloads, saves, uploads) surface as snackbars.
    LaunchedEffect(notice) {
        val message = notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        browseViewModel.clearNotice()
    }

    LaunchedEffect(container.uploadManager) {
        container.uploadManager.completed.collect { filename ->
            // Completion arrives from the foreground queue or the background worker; refresh the
            // current folder and library stats before surfacing the confirmation snackbar.
            container.browseStateHolder.refresh()
            container.libraryStateHolder.refresh()
            launch { snackbarHostState.showSnackbar("Upload complete · $filename") }
        }
    }

    LaunchedEffect(container.downloadManager) {
        container.downloadManager.completed.collect { task ->
            browseViewModel.onDownloadCompleted(task)
        }
    }

    val showMessage: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    var shareTarget by remember { mutableStateOf<FileEntryDto?>(null) }
    val openShare: (FileEntryDto) -> Unit = { entry ->
        libraryViewModel.dismissShare()
        shareTarget = entry
    }
    shareTarget?.let { entry ->
        val shares by libraryViewModel.shares.collectAsStateWithLifecycle()
        ShareDialog(
            name = entry.name,
            state = shares,
            onCreate = { password, hours, limit ->
                libraryViewModel.createShare(entry.path, password, hours, limit)
            },
            onDismiss = {
                shareTarget = null
                libraryViewModel.dismissShare()
            },
            onShowMessage = showMessage,
        )
    }

    // Detail routes (Settings / Editor / Image / Media) sit above the root shell.
    if (settingsOpen) {
        SettingsRoute(
            viewModel = settingsViewModel,
            isTablet = isTablet,
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            onBack = { settingsOpen = false },
            onDisconnect = {
                settingsOpen = false
                onDisconnect()
            },
            onShowMessage = showMessage,
            onCacheCleared = { SyncWorker.syncNow(appContext) },
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    if (viewer != null) {
        BrowseRoute(
            viewModel = browseViewModel,
            isTablet = isTablet,
            onOpenSettings = { settingsOpen = true },
            onOpenTransfers = { topLevelName = RootTab.Transfers.name },
            onOpenVersions = { path ->
                versionsNonce += 1
                versionsRequest = VersionsRequest(path, versionsNonce)
                topLevelName = RootTab.Library.name
            },
            onShare = openShare,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    BackHandler(enabled = topLevel != RootTab.Files) {
        topLevelName = RootTab.Files.name
    }

    val selectTab: (RootTab) -> Unit = { tab -> topLevelName = tab.name }
    val openVersions: (String) -> Unit = { path ->
        versionsNonce += 1
        versionsRequest = VersionsRequest(path, versionsNonce)
        topLevelName = RootTab.Library.name
    }

    val content: @Composable (Modifier) -> Unit = { modifier ->
        TopLevelContent(
            topLevel = topLevel,
            browseViewModel = browseViewModel,
            libraryViewModel = libraryViewModel,
            transfersViewModel = transfersViewModel,
            isTablet = isTablet,
            versionsRequest = versionsRequest,
            onVersionsRequestConsumed = { versionsRequest = null },
            onOpenSettings = { settingsOpen = true },
            onOpenTransfers = { selectTab(RootTab.Transfers) },
            onOpenVersions = openVersions,
            onShare = openShare,
            onOpenPath = { path ->
                browseViewModel.open(path)
                selectTab(RootTab.Files)
            },
            onBrowseFiles = { selectTab(RootTab.Files) },
            onShowMessage = showMessage,
            modifier = modifier,
        )
    }

    if (isCompact) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colors.ground,
            contentWindowInsets = WindowInsets.statusBars,
            bottomBar = {
                FoundryBottomBar(
                    selected = topLevel,
                    badgeCount = badgeCount,
                    onSelect = selectTab,
                )
            },
        ) { padding ->
            content(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.ground)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            FoundryNavigationRail(
                selected = topLevel,
                badgeCount = badgeCount,
                onSelect = selectTab,
            )
            content(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun TopLevelContent(
    topLevel: RootTab,
    browseViewModel: BrowseViewModel,
    libraryViewModel: LibraryViewModel,
    transfersViewModel: TransfersViewModel,
    isTablet: Boolean,
    versionsRequest: VersionsRequest?,
    onVersionsRequestConsumed: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenVersions: (String) -> Unit,
    onShare: (FileEntryDto) -> Unit,
    onOpenPath: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (topLevel) {
        RootTab.Files -> BrowseRoute(
            viewModel = browseViewModel,
            isTablet = isTablet,
            onOpenSettings = onOpenSettings,
            onOpenTransfers = onOpenTransfers,
            onOpenVersions = onOpenVersions,
            onShare = onShare,
            modifier = modifier,
        )
        RootTab.Library -> LibraryRoute(
            viewModel = libraryViewModel,
            isTablet = isTablet,
            versionsRequest = versionsRequest,
            onVersionsRequestConsumed = onVersionsRequestConsumed,
            onOpenPath = onOpenPath,
            onBrowseFiles = onBrowseFiles,
            onShowMessage = onShowMessage,
            modifier = modifier,
        )
        RootTab.Transfers -> TransfersRoute(
            viewModel = transfersViewModel,
            isTablet = isTablet,
            onBrowseFiles = onBrowseFiles,
            modifier = modifier,
        )
    }
}
