package com.sonicstarsolutions.rustyfiles.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmblem
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.SectionLabel
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.formatBytes
import com.sonicstarsolutions.rustyfiles.shared.domain.ServerHealthWording
import com.sonicstarsolutions.rustyfiles.shared.settings.CacheUsage
import com.sonicstarsolutions.rustyfiles.shared.settings.ThemeMode

private const val SERVER_REPO_URL = "https://github.com/cvbutani/RustyDrive"
private const val ISSUES_URL = "https://github.com/cvbutani/rustyfile-mobile/issues"
private const val ISSUES_LABEL = "github.com/cvbutani/rustyfile-mobile/issues"

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    isTablet: Boolean,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onDisconnect: () -> Unit,
    onShowMessage: (String) -> Unit,
    onCacheCleared: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val versionLabel = remember(context) {
        @Suppress("DEPRECATION")
        val info = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val name = info?.versionName.orEmpty().ifBlank { "unknown" }
        val code = info?.let { PackageInfoCompat.getLongVersionCode(it) }
        if (code != null) "Version $name ($code)" else "Version $name"
    }

    LaunchedEffect(viewModel) {
        viewModel.refreshStats()
        viewModel.refreshAccount()
        viewModel.refreshServerHealth()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            onShowMessage(event.text)
            if (event.cacheCleared) onCacheCleared()
        }
    }

    SettingsScreen(
        state = state,
        versionLabel = versionLabel,
        isTablet = isTablet,
        themeMode = themeMode,
        onThemeModeChange = onThemeModeChange,
        onBack = onBack,
        onDisconnect = onDisconnect,
        onClearCache = viewModel::clearCache,
        onShowMessage = onShowMessage,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    versionLabel: String,
    isTablet: Boolean,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onDisconnect: () -> Unit,
    onClearCache: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val horizontal = if (isTablet) 28.dp else 16.dp
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    val usage = state.cacheUsage
    val cacheEmpty = usage != null && usage.isEmpty
    val canClearCache = !state.clearingCache && usage != null && !cacheEmpty

    BackHandler { onBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = (if (isTablet) Modifier.widthIn(max = 840.dp) else Modifier).fillMaxSize(),
        ) {
            // Matches FilesTopBar's 48dp leading slot/back button so back looks the same app-wide.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(
                        start = if (isTablet) 28.dp else 16.dp,
                        end = 4.dp,
                        top = if (isTablet) 10.dp else 6.dp,
                        bottom = 2.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    FoundryIconButton(
                        icon = FoundryIcons.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        tint = colors.accent,
                        size = 48.dp,
                        iconSize = 23.dp,
                        background = colors.accentTint,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Settings",
                    style = (if (isTablet) type.screenTitle else type.topBarTitle).copy(color = colors.ink),
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = colors.rule, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            ) {
                SettingsSectionLabel("SERVER", horizontal)
                SettingsInfoRow(
                    title = "Server URL",
                    horizontal = horizontal,
                    leadingIcon = FoundryIcons.Dns,
                    value = state.serverUrl.ifBlank { "Not connected" },
                    valueSelectable = state.serverUrl.isNotBlank(),
                    trailing = if (state.serverUrl.isNotBlank()) {
                        {
                            FoundryIconButton(
                                icon = FoundryIcons.Copy,
                                contentDescription = "Copy server URL",
                                onClick = {
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("Server URL", state.serverUrl),
                                    )
                                    onShowMessage("Server URL copied")
                                },
                                tint = colors.inkSecondary,
                                iconSize = 19.dp,
                            )
                        }
                    } else {
                        null
                    },
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
                SettingsInfoRow(
                    title = "Server health",
                    horizontal = horizontal,
                    leadingIcon = serverHealthIcon(state),
                    value = serverHealthText(state),
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
                SettingsInfoRow(
                    title = "Server version",
                    horizontal = horizontal,
                    leadingIcon = FoundryIcons.Info,
                    value = serverVersionText(state),
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
                state.serverUpdate?.takeIf { it.isAvailable }?.let { update ->
                    SettingsActionRow(
                        title = "Server update available",
                        subtitle = "${update.label} · View release",
                        leadingIcon = FoundryIcons.Download,
                        leadingTint = colors.accent,
                        leadingBackground = colors.accentTint,
                        titleColor = colors.accent,
                        horizontal = horizontal,
                        trailing = {
                            Icon(
                                imageVector = FoundryIcons.ChevronRight,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = { runCatching { uriHandler.openUri(update.releaseUrl) } },
                    )
                    HorizontalDivider(color = colors.rule, thickness = 1.dp)
                }
                state.account?.let { account ->
                    SettingsInfoRow(
                        title = "Signed in as",
                        horizontal = horizontal,
                        leadingIcon = FoundryIcons.Lock,
                        value = "${account.username} · ${account.role}",
                    )
                    HorizontalDivider(color = colors.rule, thickness = 1.dp)
                }
                SettingsActionRow(
                    title = "Server repository",
                    subtitle = "github.com/cvbutani/RustyDrive",
                    leadingIcon = FoundryIcons.Description,
                    horizontal = horizontal,
                    trailing = {
                        Icon(
                            imageVector = FoundryIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { runCatching { uriHandler.openUri(SERVER_REPO_URL) } },
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
                SettingsActionRow(
                    title = "Disconnect server",
                    subtitle = "Remove the stored token and clear offline data",
                    leadingIcon = FoundryIcons.LinkOff,
                    leadingTint = colors.danger,
                    leadingBackground = colors.danger.copy(alpha = 0.12f),
                    titleColor = colors.danger,
                    horizontal = horizontal,
                    onClick = { showDisconnectConfirm = true },
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)

                SettingsSectionLabel("APPEARANCE", horizontal)
                Column(Modifier.selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = mode == themeMode
                        val label: String
                        val subtitle: String
                        val icon: ImageVector
                        when (mode) {
                            ThemeMode.SYSTEM -> {
                                label = "System"
                                subtitle = "Follow the device setting"
                                icon = FoundryIcons.Contrast
                            }
                            ThemeMode.LIGHT -> {
                                label = "Light"
                                subtitle = "Always use the light palette"
                                icon = FoundryIcons.LightMode
                            }
                            ThemeMode.DARK -> {
                                label = "Dark"
                                subtitle = "Always use the dark palette"
                                icon = FoundryIcons.DarkMode
                            }
                        }
                        SettingsActionRow(
                            title = label,
                            subtitle = subtitle,
                            leadingIcon = icon,
                            leadingTint = if (selected) colors.accent else colors.inkSecondary,
                            leadingBackground = if (selected) colors.accentTint else colors.surfaceRaised,
                            horizontal = horizontal,
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onThemeModeChange(mode) },
                            trailing = if (selected) {
                                {
                                    Icon(
                                        imageVector = FoundryIcons.Check,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                        HorizontalDivider(color = colors.rule, thickness = 1.dp)
                    }
                }

                SettingsSectionLabel("STORAGE", horizontal)
                SettingsInfoRow(
                    title = "Cache size",
                    horizontal = horizontal,
                    leadingIcon = FoundryIcons.Inventory2,
                    value = cacheValueText(usage),
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
                SettingsActionRow(
                    title = "Clear cache",
                    subtitle = "Cached items, temporary files and finished transfers",
                    leadingIcon = FoundryIcons.Delete,
                    titleColor = colors.accent,
                    horizontal = horizontal,
                    enabled = canClearCache,
                    onClick = { showClearCacheConfirm = true },
                    trailing = if (state.clearingCache) {
                        { PourSpinner(size = 16.dp) }
                    } else {
                        null
                    },
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)

                SettingsSectionLabel("ABOUT", horizontal)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontal, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FoundryEmblem(size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "RustyDrive",
                            style = type.rowName.copy(color = colors.ink),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = versionLabel,
                            style = type.monoMeta.copy(color = colors.inkSecondary),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "A native client for your self-hosted RustyDrive server.",
                            style = type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.inkSecondary),
                        )
                    }
                }
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
                SettingsActionRow(
                    title = "Report an issue",
                    subtitle = ISSUES_LABEL,
                    leadingIcon = FoundryIcons.BugReport,
                    horizontal = horizontal,
                    trailing = {
                        Icon(
                            imageVector = FoundryIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { runCatching { uriHandler.openUri(ISSUES_URL) } },
                )
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
            }
        }
    }

    if (showDisconnectConfirm) {
        FoundryConfirmDialog(
            title = "Disconnect server?",
            body = "The stored token will be removed from this device. Cached listings, temporary files, transfer history and pending transfers will be cleared. Downloaded files stay on this device, and files on the server are not changed.",
            confirmLabel = "Disconnect",
            danger = true,
            onConfirm = {
                showDisconnectConfirm = false
                onDisconnect()
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }

    if (showClearCacheConfirm) {
        FoundryConfirmDialog(
            title = "Clear cache?",
            body = clearCacheMessage(usage),
            confirmLabel = "Clear cache",
            onConfirm = {
                showClearCacheConfirm = false
                onClearCache()
            },
            onDismiss = { showClearCacheConfirm = false },
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String, horizontal: Dp) {
    SectionLabel(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontal, end = horizontal, top = 22.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun SettingsIconPlate(
    icon: ImageVector,
    tint: Color = FoundryTheme.colors.inkSecondary,
    background: Color = FoundryTheme.colors.surfaceRaised,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsInfoRow(
    title: String,
    horizontal: Dp,
    leadingIcon: ImageVector,
    value: String,
    valueSelectable: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = horizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconPlate(leadingIcon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.rowName.copy(color = colors.ink),
            )
            Spacer(Modifier.height(4.dp))
            val valueStyle = type.monoMeta.copy(color = colors.inkSecondary)
            if (valueSelectable) {
                SelectionContainer {
                    Text(
                        text = value,
                        style = valueStyle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = value,
                    style = valueStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    horizontal: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = FoundryTheme.colors.inkSecondary,
    leadingBackground: Color = FoundryTheme.colors.surfaceRaised,
    titleColor: Color = FoundryTheme.colors.ink,
    enabled: Boolean = true,
    selected: Boolean? = null,
    role: Role = Role.Button,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val interactionModifier = if (selected != null) {
        Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(interactionModifier)
            .padding(horizontal = horizontal, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            SettingsIconPlate(
                icon = leadingIcon,
                tint = if (enabled) leadingTint else leadingTint.copy(alpha = 0.40f),
                background = if (enabled) leadingBackground else leadingBackground.copy(alpha = 0.55f),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.rowName.copy(
                    color = if (enabled) titleColor else titleColor.copy(alpha = 0.40f),
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = type.rowMeta.copy(
                        color = if (enabled) colors.inkSecondary else colors.inkSecondary.copy(alpha = 0.55f),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

private fun serverHealthIcon(state: SettingsUiState): ImageVector = when {
    state.serverHealthLoading -> FoundryIcons.Refresh
    state.serverHealthError != null -> FoundryIcons.Error
    state.serverHealth?.status == "ok" -> FoundryIcons.CheckCircle
    state.serverHealth != null -> FoundryIcons.Error
    else -> FoundryIcons.Info
}

private fun serverHealthText(state: SettingsUiState): String {
    val error = state.serverHealthError
    val health = state.serverHealth
    return when {
        state.serverHealthLoading -> "Checking…"
        !error.isNullOrBlank() -> "Unavailable · $error"
        error != null -> "Unavailable"
        health != null -> ServerHealthWording.summary(health.status, health.db)
        else -> "Checking…"
    }
}

private fun serverVersionText(state: SettingsUiState): String {
    val health = state.serverHealth
    return when {
        state.serverHealthLoading -> "Checking…"
        state.serverHealthError != null -> "Unavailable"
        health != null -> ServerHealthWording.version(health.version)
        else -> "Checking…"
    }
}

private fun cacheValueText(usage: CacheUsage?): String {
    if (usage == null) return "Measuring…"
    val items = usage.cachedItems
    val itemText = "$items cached ${if (items == 1L) "item" else "items"}"
    return "${formatBytes(usage.bytes)} · $itemText"
}

private fun clearCacheMessage(usage: CacheUsage?): String {
    if (usage == null) {
        return "Cached items, temporary files and finished transfer history will be removed. Pending transfers are kept. Offline browsing will rebuild on the next sync."
    }
    val items = usage.cachedItems
    val itemText = "$items cached ${if (items == 1L) "item" else "items"}"
    val finished = if (usage.finishedTransfers > 0) {
        " and ${usage.finishedTransfers} finished transfer${if (usage.finishedTransfers == 1) "" else "s"}"
    } else {
        ""
    }
    return "This will remove ${formatBytes(usage.bytes)} of temporary files, $itemText$finished. " +
        "Pending transfers are kept. Offline browsing will rebuild on the next sync."
}
