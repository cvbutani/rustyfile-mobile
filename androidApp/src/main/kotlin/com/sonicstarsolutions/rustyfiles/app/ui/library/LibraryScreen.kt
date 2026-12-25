package com.sonicstarsolutions.rustyfiles.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.bulk.TrashActionState
import com.sonicstarsolutions.rustyfiles.app.bulk.TrashController
import com.sonicstarsolutions.rustyfiles.app.bulk.count
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBulkConflictDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryReportDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButtonStyle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTabs
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTextField
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerGroupHeader
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerRow
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.SkeletonLedger
import com.sonicstarsolutions.rustyfiles.app.ui.components.StatsStrip
import com.sonicstarsolutions.rustyfiles.app.ui.components.baseName
import com.sonicstarsolutions.rustyfiles.app.ui.theme.formatBytes
import com.sonicstarsolutions.rustyfiles.app.ui.components.formatRelativeDay
import com.sonicstarsolutions.rustyfiles.app.ui.components.formatUnix
import com.sonicstarsolutions.rustyfiles.app.ui.components.parentPath
import com.sonicstarsolutions.rustyfiles.app.ui.components.tileKindForName
import com.sonicstarsolutions.rustyfiles.app.ui.share.LinksTab
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryUiState
import com.sonicstarsolutions.rustyfiles.shared.domain.ActivityWording
import com.sonicstarsolutions.rustyfiles.shared.presentation.activity.ActivityUiState
import com.sonicstarsolutions.rustyfiles.shared.presentation.share.ShareUiState

/** A request from another screen (Files action sheet) to open Library → Versions for a path. */
data class VersionsRequest(val path: String, val nonce: Int)

private val LIBRARY_TABS = listOf("Favourites", "Recent", "Trash", "Versions", "Activity", "Links")

private const val VERSIONS_TAB = 3
private const val ACTIVITY_TAB = 4
private const val LINKS_TAB = 5

private fun looksLikeFolder(name: String): Boolean = !name.contains('.')

private fun displayPath(path: String): String =
    if (path.startsWith("/")) path else "/$path"

@Composable
fun LibraryRoute(
    viewModel: LibraryViewModel,
    isTablet: Boolean,
    onOpenPath: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialVersionsPath: String? = null,
    versionsRequest: VersionsRequest? = null,
    onVersionsRequestConsumed: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val shares by viewModel.shares.collectAsStateWithLifecycle()
    var selectedTab by remember {
        mutableIntStateOf(if (initialVersionsPath != null || versionsRequest != null) 3 else 0)
    }
    var versionsPath by remember {
        mutableStateOf(initialVersionsPath ?: versionsRequest?.path ?: state.versionsPath.orEmpty())
    }
    var versionsReset by remember { mutableStateOf(false) }

    val trashState by viewModel.trash.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refresh() }

    LaunchedEffect(notice) {
        val message = notice ?: return@LaunchedEffect
        viewModel.clearNotice()
        onShowMessage(message)
    }

    LaunchedEffect(initialVersionsPath) {
        if (!initialVersionsPath.isNullOrBlank()) {
            versionsPath = initialVersionsPath
            versionsReset = false
            selectedTab = 3
            viewModel.loadVersions(initialVersionsPath)
        }
    }

    LaunchedEffect(versionsRequest?.nonce) {
        val request = versionsRequest ?: return@LaunchedEffect
        versionsPath = request.path
        versionsReset = false
        selectedTab = 3
        viewModel.loadVersions(request.path)
        onVersionsRequestConsumed()
    }

    LibraryScreen(
        state = state,
        storage = storage,
        selectedTab = selectedTab,
        onSelectTab = {
            selectedTab = it
            // Versions loads by path; a refresh there would only flash its spinner.
            if (it != VERSIONS_TAB) viewModel.refresh()
            if (it == ACTIVITY_TAB) viewModel.refreshActivity()
            if (it == LINKS_TAB) viewModel.refreshShares()
        },
        shares = shares,
        onRefreshShares = viewModel::refreshShares,
        onRevokeShare = viewModel::revokeShare,
        activity = activity,
        onRefreshActivity = viewModel::refreshActivity,
        onLoadOlderActivity = viewModel::loadOlderActivity,
        versionsPath = versionsPath,
        onVersionsPathChange = { versionsPath = it },
        versionsReset = versionsReset,
        onLoadVersions = {
            val trimmed = versionsPath.trim()
            if (trimmed.isNotEmpty()) {
                versionsReset = false
                viewModel.loadVersions(trimmed)
            }
        },
        onResetVersions = {
            versionsReset = true
            versionsPath = ""
        },
        onRefresh = viewModel::refresh,
        onOpenPath = onOpenPath,
        onBrowseFiles = onBrowseFiles,
        onToggleFavorite = viewModel::toggleFavorite,
        trashState = trashState,
        trash = viewModel.trash,
        onPurgeTrash = viewModel::purgeTrash,
        onRestoreVersion = viewModel::restoreVersion,
        onShowMessage = onShowMessage,
        isTablet = isTablet,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    storage: StorageUsage?,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    versionsPath: String,
    onVersionsPathChange: (String) -> Unit,
    versionsReset: Boolean,
    onLoadVersions: () -> Unit,
    onResetVersions: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPath: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    trashState: TrashActionState,
    trash: TrashController,
    onPurgeTrash: (Long) -> Unit,
    onRestoreVersion: (Long) -> Unit,
    onShowMessage: (String) -> Unit,
    isTablet: Boolean,
    modifier: Modifier = Modifier,
    activity: ActivityUiState = ActivityUiState(),
    onRefreshActivity: () -> Unit = {},
    onLoadOlderActivity: () -> Unit = {},
    shares: ShareUiState = ShareUiState(),
    onRefreshShares: () -> Unit = {},
    onRevokeShare: (Long) -> Unit = {},
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var purgeTarget by remember { mutableStateOf<TrashEntryDto?>(null) }
    var restoreTarget by remember { mutableStateOf<VersionDto?>(null) }
    var askEmpty by remember { mutableStateOf(false) }
    val favouriteSet = remember(state.favorites) { state.favorites.toSet() }

    val showsActivity = selectedTab == ACTIVITY_TAB
    val showsLinks = selectedTab == LINKS_TAB
    val initialLoading = !showsActivity && !showsLinks &&
        state.loading &&
        state.stats == null &&
        state.favorites.isEmpty() &&
        state.recent.isEmpty() &&
        state.trash.isEmpty() &&
        state.versionsPath == null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = (if (isTablet) Modifier.widthIn(max = 840.dp) else Modifier).fillMaxSize(),
        ) {
            Text(
                text = "Library",
                style = type.screenTitle.copy(color = colors.ink),
                modifier = Modifier.padding(
                    start = if (isTablet) 4.dp else 16.dp,
                    end = 16.dp,
                    top = if (isTablet) 14.dp else 8.dp,
                    bottom = 8.dp,
                ),
            )

            FoundryTabs(
                tabs = LIBRARY_TABS,
                selectedIndex = selectedTab,
                onSelect = onSelectTab,
            )

            state.stats?.let { stats ->
                val trashCount = state.trash.size
                StatsStrip(
                    cells = listOf(
                        "Files" to "${stats.files} · ${formatBytes(stats.totalBytes)}",
                        "Trash" to "$trashCount ${if (trashCount == 1) "item" else "items"} · ${formatBytes(if (trashCount == 0) 0L else stats.trashBytes)}",
                        "Versions" to "${stats.versionEntries} · ${formatBytes(stats.versionsBytes)}",
                    ),
                )
            }

            storage?.let { StorageMeter(it) }

            state.error?.takeUnless { showsActivity || showsLinks }?.let { error ->
                Banner(
                    kind = BannerKind.Error,
                    title = "Couldn't refresh Library",
                    body = error,
                    actionLabel = "Retry",
                    onAction = onRefresh,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }

            if (initialLoading) {
                SkeletonLedger(rows = 5, modifier = Modifier.padding(top = 8.dp))
                return@Column
            }

            val tabContent: @Composable () -> Unit = {
                when (selectedTab) {
                    0 -> FavouritesTab(
                        favorites = state.favorites,
                        onOpenPath = onOpenPath,
                        onToggleFavorite = onToggleFavorite,
                        onBrowseFiles = onBrowseFiles,
                        onShowMessage = onShowMessage,
                    )
                    1 -> RecentTab(
                        state = state,
                        favouriteSet = favouriteSet,
                        onOpenPath = onOpenPath,
                        onToggleFavorite = onToggleFavorite,
                        onBrowseFiles = onBrowseFiles,
                    )
                    2 -> TrashTab(
                        state = state,
                        actions = trashState,
                        controller = trash,
                        onAskEmpty = { askEmpty = true },
                        onAskPurge = { entry -> purgeTarget = entry },
                        onBrowseFiles = onBrowseFiles,
                    )
                    ACTIVITY_TAB -> ActivityTab(
                        state = activity,
                        onRetry = onRefreshActivity,
                        onLoadOlder = onLoadOlderActivity,
                    )
                    LINKS_TAB -> LinksTab(
                        state = shares,
                        onRetry = onRefreshShares,
                        onRevoke = onRevokeShare,
                    )
                    else -> VersionsTab(
                        state = state,
                        path = versionsPath,
                        onPathChange = onVersionsPathChange,
                        versionsReset = versionsReset,
                        onLoad = onLoadVersions,
                        onReset = onResetVersions,
                        onRestore = { version -> restoreTarget = version },
                        onBrowseFiles = onBrowseFiles,
                    )
                }
            }
            if (selectedTab == VERSIONS_TAB) {
                Box(Modifier.fillMaxWidth().weight(1f)) { tabContent() }
            } else {
                PullToRefreshBox(
                    isRefreshing = when {
                        showsActivity -> activity.loading
                        showsLinks -> shares.loading
                        else -> state.loading
                    },
                    onRefresh = when {
                        showsActivity -> onRefreshActivity
                        showsLinks -> onRefreshShares
                        else -> onRefresh
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) { tabContent() }
            }
        }
    }

    purgeTarget?.let { entry ->
        val name = baseName(entry.originalPath)
        FoundryConfirmDialog(
            title = "Delete forever?",
            body = "\"$name\" will be removed permanently. You cannot undo this.",
            confirmLabel = "Delete forever",
            danger = true,
            onConfirm = {
                purgeTarget = null
                onPurgeTrash(entry.id)
                onShowMessage("Deleted $name forever")
            },
            onDismiss = { purgeTarget = null },
        )
    }

    if (askEmpty) {
        FoundryConfirmDialog(
            title = "Empty trash?",
            body = "Everything in the trash (${count(state.trash.size)} listed) will be permanently deleted " +
                "from the server. This cannot be undone, and nothing can be restored afterwards.",
            confirmLabel = "Delete all forever",
            danger = true,
            onConfirm = {
                askEmpty = false
                trash.emptyTrash()
            },
            onDismiss = { askEmpty = false },
        )
    }

    if (trashState.conflict.isNotEmpty()) {
        FoundryBulkConflictDialog(
            body = "${count(trashState.conflict.size)} can't be restored because the original name is taken " +
                "(for example ${baseName(trashState.conflict.first().originalPath)}). " +
                "Keep both restores under a new name; Skip leaves them in the trash.",
            onReplace = null,
            onKeepBoth = trash::keepBoth,
            onSkip = trash::skip,
        )
    } else {
        trashState.report?.let {
            FoundryReportDialog(title = it.title, body = it.body, onDismiss = trash::dismissReport)
        }
    }

    restoreTarget?.let { version ->
        FoundryConfirmDialog(
            title = "Restore this version?",
            body = "The file will be replaced by v${version.version}. The current copy stays in history.",
            confirmLabel = "Restore",
            danger = false,
            onConfirm = {
                restoreTarget = null
                onRestoreVersion(version.id)
                onShowMessage("Restored version v${version.version}")
            },
            onDismiss = { restoreTarget = null },
        )
    }
}

@Composable
private fun ActivityTab(
    state: ActivityUiState,
    onRetry: () -> Unit,
    onLoadOlder: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    if (state.entries.isEmpty()) {
        // Scrollable, so pull to refresh works on these too.
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.loading -> Box(Modifier.padding(top = 48.dp)) { PourSpinner(size = 22.dp) }
                state.unsupported -> FoundryEmptyState(
                    icon = FoundryIcons.History,
                    title = "Activity unavailable",
                    body = ActivityWording.unsupportedMessage,
                    compact = true,
                    modifier = Modifier.padding(top = 16.dp),
                )
                state.error != null -> FoundryEmptyState(
                    icon = FoundryIcons.Error,
                    title = "Couldn't load activity",
                    body = state.error.orEmpty(),
                    actionLabel = "Retry",
                    onAction = onRetry,
                    compact = true,
                    modifier = Modifier.padding(top = 16.dp),
                )
                else -> FoundryEmptyState(
                    icon = FoundryIcons.History,
                    title = "No activity yet",
                    body = "Sign-ins and file changes appear here.",
                    compact = true,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            LedgerGroupHeader(label = "ACTIVITY", trailing = "NEWEST FIRST")
        }
        items(state.entries, key = { it.id }) { entry ->
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(
                        text = "${entry.username} ${ActivityWording.describe(entry)}",
                        style = type.body.copy(color = colors.ink),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${formatUnix(entry.ts)} · ${ActivityWording.clientLabel(entry.client)}",
                        style = type.monoSmall.copy(color = colors.inkSecondary),
                    )
                }
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                state.error?.let {
                    Text(it, style = type.body.copy(color = colors.danger))
                    Spacer(Modifier.height(8.dp))
                }
                when {
                    state.loadingOlder -> PourSpinner(size = 22.dp)
                    state.nextBefore != null -> FoundryButton(
                        text = "Show older",
                        onClick = onLoadOlder,
                        style = FoundryButtonStyle.Tonal,
                    )
                }
            }
        }
    }
}

@Composable
private fun FavouritesTab(
    favorites: List<String>,
    onOpenPath: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    if (favorites.isEmpty()) {
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            FoundryEmptyState(
                icon = FoundryIcons.Star,
                title = "Nothing pinned yet",
                body = "Star a file or folder from its actions sheet and it will wait here.",
                actionLabel = "Browse files",
                onAction = onBrowseFiles,
                tonalIcon = true,
                compact = true,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            LedgerGroupHeader(
                label = "PINNED · ${favorites.size}",
                trailing = "TAP TO OPEN",
            )
        }
        items(favorites, key = { it }) { path ->
            val name = baseName(path)
            LedgerRow(
                kind = tileKindForName(name, isDir = looksLikeFolder(name)),
                title = name,
                meta = parentPath(path),
                onClick = { onOpenPath(path) },
                trailing = {
                    FoundryIconButton(
                        icon = FoundryIcons.StarFill,
                        contentDescription = "Remove $name from favourites",
                        onClick = {
                            onToggleFavorite(path)
                            onShowMessage("Removed $name from favourites")
                        },
                        tint = FoundryTheme.colors.accent,
                        iconSize = 19.dp,
                    )
                },
            )
        }
    }
}

@Composable
private fun RecentTab(
    state: LibraryUiState,
    favouriteSet: Set<String>,
    onOpenPath: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onBrowseFiles: () -> Unit,
) {
    val colors = FoundryTheme.colors
    if (state.recent.isEmpty()) {
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            FoundryEmptyState(
                icon = FoundryIcons.History,
                title = "No recent activity",
                body = "Files you open or edit appear here so you can get back to them quickly.",
                actionLabel = "Browse files",
                onAction = onBrowseFiles,
                compact = true,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            LedgerGroupHeader(
                label = "RECENT · ${state.recent.size}",
                trailing = "NEWEST FIRST",
            )
        }
        items(state.recent, key = { it.path }) { entry ->
            val name = baseName(entry.path)
            val starred = entry.path in favouriteSet
            LedgerRow(
                kind = tileKindForName(name, isDir = looksLikeFolder(name)),
                title = name,
                meta = "${entry.kind} · ${formatUnix(entry.ts)}",
                isFavourite = starred,
                onClick = { onOpenPath(entry.path) },
                trailing = {
                    FoundryIconButton(
                        icon = if (starred) FoundryIcons.StarFill else FoundryIcons.Star,
                        contentDescription = if (starred) "Remove $name from favourites" else "Add $name to favourites",
                        onClick = { onToggleFavorite(entry.path) },
                        tint = if (starred) colors.accent else colors.inkTertiary,
                        iconSize = 19.dp,
                    )
                },
            )
        }
    }
}

@Composable
private fun TrashTab(
    state: LibraryUiState,
    actions: TrashActionState,
    controller: TrashController,
    onAskEmpty: () -> Unit,
    onAskPurge: (TrashEntryDto) -> Unit,
    onBrowseFiles: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val selection = actions.selection
    val idle = actions.running == null
    BackHandler(enabled = selection != null) { controller.stopSelecting() }
    if (state.trash.isEmpty()) {
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            FoundryEmptyState(
                icon = FoundryIcons.Delete,
                title = "Trash is empty",
                body = "Files deleted from the web UI wait here until you restore them or remove them for good.",
                actionLabel = "Browse files",
                onAction = onBrowseFiles,
                compact = true,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        return
    }
    val selected = state.trash.filter { selection?.contains(it.id) == true }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            if (selection == null) {
                FoundryButton("Select", controller::startSelecting, style = FoundryButtonStyle.Text, enabled = idle)
                FoundryButton("Empty trash", onAskEmpty, style = FoundryButtonStyle.DangerText, enabled = idle)
            } else {
                FoundryButton("Cancel", controller::stopSelecting, style = FoundryButtonStyle.Text)
                FoundryButton(
                    text = "Select all",
                    onClick = { controller.selectAll(state.trash) },
                    style = FoundryButtonStyle.Text,
                )
                FoundryButton(
                    text = "Restore (${selected.size})",
                    onClick = { controller.restore(selected) },
                    style = FoundryButtonStyle.Tonal,
                    enabled = idle && selected.isNotEmpty(),
                )
            }
        }
        actions.running?.let {
            Banner(
                kind = BannerKind.Info,
                title = it,
                body = "Keep the app open until this finishes.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                LedgerGroupHeader(
                    label = "IN TRASH · ${state.trash.size}",
                    trailing = if (selection == null) "RESTORE OR DELETE" else "TAP TO SELECT",
                )
            }
            items(state.trash, key = { it.id }) { entry ->
                val name = baseName(entry.originalPath)
                val checked = selection?.contains(entry.id)
                LedgerRow(
                    selected = checked,
                    onClick = if (selection == null) null else ({ controller.toggle(entry.id) }),
                    kind = tileKindForName(name, isDir = entry.isDir),
                    title = name,
                    meta = displayPath(entry.originalPath),
                    secondMeta = "${if (entry.isDir) "Folder" else formatBytes(entry.sizeBytes ?: 0)} · Deleted ${formatRelativeDay(entry.trashedAt)}",
                    minHeight = 76.dp,
                    trailing = if (selection != null) null else ({
                        FoundryIconButton(
                            icon = FoundryIcons.Restore,
                            contentDescription = "Restore $name",
                            enabled = idle,
                            onClick = { controller.restore(listOf(entry)) },
                            tint = colors.ink,
                            iconSize = 21.dp,
                        )
                        FoundryIconButton(
                            icon = FoundryIcons.Delete,
                            contentDescription = "Delete $name forever",
                            onClick = { onAskPurge(entry) },
                            tint = colors.danger,
                            iconSize = 21.dp,
                        )
                    }),
                )
            }
        }
    }
}

@Composable
private fun VersionsTab(
    state: LibraryUiState,
    path: String,
    onPathChange: (String) -> Unit,
    versionsReset: Boolean,
    onLoad: () -> Unit,
    onReset: () -> Unit,
    onRestore: (VersionDto) -> Unit,
    onBrowseFiles: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val loadedPath = if (versionsReset) null else state.versionsPath
    val canLoad = path.isNotBlank() && !state.loading

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoundryTextField(
                value = path,
                onValueChange = onPathChange,
                placeholder = "/README.md",
                leadingIcon = FoundryIcons.Description,
                height = 44.dp,
                radius = 10.dp,
                enabled = !state.loading,
                textStyle = type.monoMeta.copy(fontSize = 13.sp, color = colors.ink),
                contentDescription = "File path",
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
                onImeAction = { if (path.isNotBlank() && !state.loading) onLoad() },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            FoundryButton(
                text = "Load",
                onClick = onLoad,
                enabled = canLoad,
                height = 48.dp,
            )
        }

        when {
            state.loading -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PourSpinner(size = 22.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("Loading history…", style = type.monoMeta.copy(color = colors.inkSecondary))
                }
            }
            loadedPath == null -> {
                FoundryEmptyState(
                    icon = FoundryIcons.History,
                    title = "See what changed",
                    body = "Pick a file from Files or enter its path above to load earlier versions. The current file is never replaced without a restore step.",
                    actionLabel = "Pick from Files",
                    onAction = onBrowseFiles,
                    tonalIcon = true,
                    compact = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            state.versions.isEmpty() -> {
                FoundryEmptyState(
                    icon = FoundryIcons.History,
                    title = "No earlier versions",
                    body = "Only the current copy of ${displayPath(loadedPath)} is on record. Restore points appear here after edits from any device.",
                    actionLabel = "Choose another file",
                    onAction = onReset,
                    compact = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            else -> {
                // The server lists prior copies only, so none of these is the current file.
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        LedgerGroupHeader(
                            label = "HISTORY · ${state.versions.size}",
                            trailing = displayPath(loadedPath),
                        )
                    }
                    items(state.versions, key = { it.id }) { version ->
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "v${version.version}",
                                    style = type.versionNumber.copy(color = colors.ink),
                                    maxLines = 1,
                                    modifier = Modifier.widthIn(min = 52.dp).padding(end = 12.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = formatBytes(version.sizeBytes),
                                        style = type.rowName.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.5.sp,
                                            color = colors.ink,
                                        ),
                                        maxLines = 1,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = formatUnix(version.createdAt),
                                        style = type.monoSmall.copy(color = colors.inkSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                FoundryButton(
                                    text = "Restore",
                                    onClick = { onRestore(version) },
                                    style = FoundryButtonStyle.Tonal,
                                    height = 48.dp,
                                )
                            }
                            HorizontalDivider(color = colors.rule, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }
}
