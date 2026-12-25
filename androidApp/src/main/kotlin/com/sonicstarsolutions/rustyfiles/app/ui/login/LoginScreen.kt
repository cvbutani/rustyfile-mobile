package com.sonicstarsolutions.rustyfiles.app.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmblem
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryHelpSheet
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTextField
import com.sonicstarsolutions.rustyfiles.app.ui.components.SectionLabel
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.RustyFileTheme
import com.sonicstarsolutions.rustyfiles.shared.presentation.login.LoginUiState

private const val SERVER_REPO_URL = "https://github.com/cvbutani/RustyDrive"

@Composable
fun LoginRoute(
    viewModel: LoginViewModel,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    onConnect: () -> Unit = { viewModel.connect() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LoginScreen(
        state = state,
        onServerUrlChange = viewModel::onServerUrlChange,
        onTokenChange = viewModel::onTokenChange,
        onConnect = onConnect,
        modifier = modifier,
        isTablet = isTablet,
    )
    if (state.confirmInsecure) {
        FoundryConfirmDialog(
            title = "Connect without encryption?",
            body = "This address does not use HTTPS. Others on the network could read your API token and files.",
            confirmLabel = "Connect anyway",
            onConfirm = viewModel::confirmInsecureConnect,
            onDismiss = viewModel::cancelInsecureConnect,
            danger = true,
        )
    }
}

@Composable
fun LoginScreen(
    state: LoginUiState,
    onServerUrlChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var showToken by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    val tokenFocus = remember { FocusRequester() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground)
            .imePadding(),
    ) {
        val screenWidth = maxWidth
        val wide = isTablet || screenWidth >= 600.dp
        if (wide) {
            val horizontal = if (screenWidth >= 900.dp) 56.dp else 32.dp
            val formWidth = if (screenWidth >= 900.dp) 440.dp else (screenWidth * 0.46f).coerceIn(280.dp, 440.dp)
            val titleCompact = screenWidth < 760.dp
            val titleGap = if (screenWidth >= 900.dp) 72.dp else 36.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1180.dp)
                        .padding(horizontal = horizontal, vertical = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 28.dp),
                    ) {
                        BrandRow()
                        Spacer(Modifier.height(titleGap))
                        ConnectTitle(compact = titleCompact)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Point RustyDrive at the server you run. Your token is checked once, then stored on this device.",
                            style = type.lead.copy(color = colors.inkSecondary),
                            modifier = Modifier.widthIn(max = 330.dp),
                        )
                        ServerRepoLink()
                    }
                    Column(
                        modifier = Modifier
                            .width(formWidth)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surface, RoundedCornerShape(20.dp))
                            .border(1.dp, colors.rule, RoundedCornerShape(20.dp))
                            .padding(22.dp),
                    ) {
                        ConnectForm(
                            state = state,
                            showToken = showToken,
                            onToggleShowToken = { showToken = !showToken },
                            onServerUrlChange = onServerUrlChange,
                            onTokenChange = onTokenChange,
                            onConnect = onConnect,
                            onOpenHelp = { showHelp = true },
                            tokenFocus = tokenFocus,
                        )
                        Spacer(Modifier.height(16.dp))
                        androidx.compose.material3.HorizontalDivider(color = colors.rule, thickness = 1.dp)
                        Spacer(Modifier.height(14.dp))
                        SecurityNote()
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                BrandRow()
                Spacer(Modifier.height(28.dp))
                ConnectTitle(compact = false)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Point RustyDrive at the server you run. Your token is checked once, then stored on this device.",
                    style = type.lead.copy(color = colors.inkSecondary),
                    modifier = Modifier.widthIn(max = 330.dp),
                )
                ServerRepoLink()
                Spacer(Modifier.height(16.dp))
                ConnectForm(
                    state = state,
                    showToken = showToken,
                    onToggleShowToken = { showToken = !showToken },
                    onServerUrlChange = onServerUrlChange,
                    onTokenChange = onTokenChange,
                    onConnect = onConnect,
                    onOpenHelp = { showHelp = true },
                    tokenFocus = tokenFocus,
                )
                Spacer(Modifier.height(20.dp))
                SecurityNote()
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showHelp) {
        FoundryHelpSheet(onDismiss = { showHelp = false })
    }
}

@Composable
private fun BrandRow() {
    val colors = FoundryTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        FoundryEmblem(size = 46.dp)
        Spacer(Modifier.width(11.dp))
        Text(
            text = "RUSTYDRIVE",
            style = FoundryTheme.type.wordmark.copy(color = colors.ink),
        )
    }
}

@Composable
private fun ConnectTitle(compact: Boolean) {
    val colors = FoundryTheme.colors
    val base = FoundryTheme.type.connectTitle
    Text(
        text = "Connect\nyour\nserver",
        style = base.copy(
            color = colors.ink,
            fontSize = if (compact) 44.sp else base.fontSize,
            lineHeight = if (compact) 42.sp else base.lineHeight,
        ),
    )
}

@Composable
private fun ServerRepoLink() {
    val uriHandler = LocalUriHandler.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            // openUri throws when no browser is installed.
            .clickable(role = Role.Button) { runCatching { uriHandler.openUri(SERVER_REPO_URL) } }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = "No server yet? Get RustyDrive on GitHub",
            style = FoundryTheme.type.body.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = FoundryTheme.colors.accent,
                textDecoration = TextDecoration.Underline,
            ),
        )
    }
}

@Composable
private fun SecurityNote() {
    val colors = FoundryTheme.colors
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = FoundryIcons.Lock,
            contentDescription = null,
            tint = colors.inkSecondary,
            modifier = Modifier.padding(top = 2.dp).size(13.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = "Token encrypted with Android Keystore once verified. Nothing is saved while the check fails.",
            style = FoundryTheme.type.monoSmall.copy(color = colors.inkSecondary, lineHeight = 17.sp),
        )
    }
}

@Composable
private fun ConnectForm(
    state: LoginUiState,
    showToken: Boolean,
    onToggleShowToken: () -> Unit,
    onServerUrlChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onConnect: () -> Unit,
    onOpenHelp: () -> Unit,
    tokenFocus: FocusRequester,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val fieldText = type.body.copy(fontSize = 15.sp, color = colors.ink)
    val hasInputs = state.serverUrl.isNotBlank() && state.token.isNotBlank()

    state.error?.let { error ->
        Banner(
            kind = BannerKind.Error,
            title = "Couldn't reach that server.",
            body = "Check the address and that RustyDrive is running, then try again.",
            detail = error,
            modifier = Modifier.padding(bottom = 14.dp),
        )
    }

    state.notice?.let { notice ->
        Banner(
            kind = BannerKind.Warning,
            title = "Session ended.",
            body = notice,
            modifier = Modifier.padding(bottom = 14.dp),
        )
    }

    SectionLabel("Server URL")
    Spacer(Modifier.height(4.dp))
    FoundryTextField(
        value = state.serverUrl,
        onValueChange = onServerUrlChange,
        placeholder = "http://192.168.1.50:8080",
        leadingIcon = FoundryIcons.Dns,
        enabled = !state.connecting,
        height = 54.dp,
        radius = 10.dp,
        textStyle = fieldText,
        placeholderStyle = fieldText.copy(color = colors.inkTertiary),
        contentDescription = "Server URL",
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Next,
        onImeAction = { runCatching { tokenFocus.requestFocus() } },
    )
    Spacer(Modifier.height(10.dp))
    SectionLabel("API token")
    Spacer(Modifier.height(4.dp))
    FoundryTextField(
        value = state.token,
        onValueChange = onTokenChange,
        placeholder = "rf_...",
        leadingIcon = FoundryIcons.Lock,
        enabled = !state.connecting,
        height = 54.dp,
        radius = 10.dp,
        textStyle = fieldText,
        placeholderStyle = fieldText.copy(color = colors.inkTertiary),
        contentDescription = "API token",
        keyboardType = KeyboardType.Password,
        imeAction = ImeAction.Done,
        onImeAction = { if (hasInputs && !state.connecting) onConnect() },
        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
        basicTextFieldModifier = Modifier.focusRequester(tokenFocus),
        trailing = {
            FoundryIconButton(
                icon = if (showToken) FoundryIcons.VisibilityOff else FoundryIcons.Visibility,
                contentDescription = if (showToken) "Hide token" else "Show token",
                onClick = onToggleShowToken,
                tint = colors.inkSecondary,
                size = 48.dp,
                iconSize = 19.dp,
                enabled = !state.connecting,
            )
        },
    )
    Spacer(Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = FoundryIcons.Info,
            contentDescription = null,
            tint = colors.inkSecondary,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "Create a token in the RustyDrive web UI:",
            style = type.body.copy(fontSize = 12.5.sp, color = colors.inkSecondary),
        )
    }
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onOpenHelp)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = "Settings → API Tokens",
            style = type.body.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accent,
                textDecoration = TextDecoration.Underline,
            ),
        )
    }
    Spacer(Modifier.height(4.dp))
    FoundryButton(
        text = if (state.connecting) "Checking server…" else "Connect",
        onClick = onConnect,
        enabled = hasInputs,
        loading = state.connecting,
        trailingIcon = if (state.connecting) null else FoundryIcons.ArrowForward,
        fillWidth = true,
        height = 54.dp,
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun LoginScreenPreview() {
    RustyFileTheme {
        LoginScreen(
            state = LoginUiState(serverUrl = "http://10.0.2.2:8080"),
            onServerUrlChange = {},
            onTokenChange = {},
            onConnect = {},
        )
    }
}
