package com.sonicstarsolutions.rustyfiles.app.ui.share

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButtonStyle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryDialogScaffold
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTextField
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerGroupHeader
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.formatUnix
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.domain.ShareWording
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.share.ShareUiState

private val EXPIRY_CHOICES = listOf("Never" to 0, "1 day" to 24, "7 days" to 168, "30 days" to 720)

/** A link opens files to whoever holds it, so keyboards must not show it in previews. */
private fun copyLink(context: Context, link: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("RustyFiles share link", link)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}

@Composable
fun ShareDialog(
    name: String,
    state: ShareUiState,
    onCreate: (password: String, expiresInHours: Int, downloadLimit: String) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("") }
    var expiry by remember { mutableIntStateOf(0) }

    FoundryDialogScaffold(onDismissRequest = onDismiss, dismissible = !state.creating) {
        Text("Share $name", style = type.sheetTitle.copy(color = colors.ink))
        Spacer(Modifier.height(10.dp))
        val link = state.createdLink
        if (link != null) {
            Text(
                "Anyone with this link can view and download. Copy it now: it cannot be shown again.",
                style = type.body.copy(color = colors.inkSecondary),
            )
            Spacer(Modifier.height(10.dp))
            Text(link, style = type.monoSmall.copy(color = colors.ink))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FoundryButton("Done", onDismiss, style = FoundryButtonStyle.Text)
                FoundryButton(
                    text = "Copy link",
                    onClick = {
                        copyLink(context, link)
                        onShowMessage("Link copied")
                        onDismiss()
                    },
                )
            }
            return@FoundryDialogScaffold
        }
        FoundryTextField(
            value = password,
            onValueChange = { password = it },
            placeholder = "Password (optional)",
            keyboardType = KeyboardType.Password,
            visualTransformation = PasswordVisualTransformation(),
            contentDescription = "Password",
        )
        Spacer(Modifier.height(10.dp))
        Text("Expires after", style = type.monoSmall.copy(color = colors.inkSecondary))
        Row(Modifier.fillMaxWidth()) {
            EXPIRY_CHOICES.forEachIndexed { index, (label, _) ->
                FoundryButton(
                    text = label,
                    onClick = { expiry = index },
                    style = if (index == expiry) FoundryButtonStyle.Tonal else FoundryButtonStyle.Text,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        FoundryTextField(
            value = limit,
            onValueChange = { limit = it },
            placeholder = "Download limit (optional)",
            keyboardType = KeyboardType.Number,
            contentDescription = "Download limit",
        )
        state.createError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = type.body.copy(color = colors.danger))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            FoundryButton("Cancel", onDismiss, style = FoundryButtonStyle.Text, enabled = !state.creating)
            FoundryButton(
                text = if (state.creating) "Creating…" else "Create link",
                onClick = { onCreate(password, EXPIRY_CHOICES[expiry].second, limit) },
                enabled = !state.creating,
            )
        }
    }
}

/** Library → Links: the links the signed-in user manages. */
@Composable
internal fun LinksTab(
    state: ShareUiState,
    onRetry: () -> Unit,
    onRevoke: (Long) -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var revoking by remember { mutableStateOf<ShareDto?>(null) }

    if (state.shares.isEmpty()) {
        // Scrollable, so pull to refresh works on these too.
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            val error = state.error
            when {
                state.loading -> Box(Modifier.padding(top = 48.dp)) { PourSpinner(size = 22.dp) }
                state.unsupported -> FoundryEmptyState(
                    icon = FoundryIcons.LinkOff,
                    title = "Links unavailable",
                    body = ShareWording.unsupportedMessage,
                    compact = true,
                    modifier = Modifier.padding(top = 16.dp),
                )
                error != null -> FoundryEmptyState(
                    icon = FoundryIcons.Error,
                    title = "Couldn't load links",
                    body = error,
                    actionLabel = "Retry",
                    onAction = onRetry,
                    compact = true,
                    modifier = Modifier.padding(top = 16.dp),
                )
                else -> FoundryEmptyState(
                    icon = FoundryIcons.LinkOff,
                    title = "No links yet",
                    body = "Create one from a file or folder's actions.",
                    compact = true,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
    } else {
        val now = remember(state.shares) { System.currentTimeMillis() / 1000 }
        LazyColumn(Modifier.fillMaxSize()) {
            item { LedgerGroupHeader(label = "LINKS · ${state.shares.size}", trailing = "NEWEST FIRST") }
            state.error?.let { error ->
                item {
                    Text(error, style = type.body.copy(color = colors.danger), modifier = Modifier.padding(16.dp))
                }
            }
            items(state.shares, key = { it.id }) { share ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ShareWording.title(share), style = type.body.copy(color = colors.ink))
                        Spacer(Modifier.height(3.dp))
                        val expires = share.expiresAt?.let { " · Expires ${formatUnix(it)}" }.orEmpty()
                        Text(
                            ShareWording.summary(share, now) + expires,
                            style = type.monoSmall.copy(color = colors.inkSecondary),
                        )
                    }
                    FoundryIconButton(
                        icon = FoundryIcons.Delete,
                        contentDescription = "Revoke the link to ${ShareWording.title(share)}",
                        onClick = { revoking = share },
                        tint = colors.danger,
                        iconSize = 21.dp,
                    )
                }
                HorizontalDivider(color = colors.rule, thickness = 1.dp)
            }
        }
    }

    revoking?.let { share ->
        FoundryConfirmDialog(
            title = "Revoke link?",
            body = "Anyone who has the link to ${ShareWording.title(share)} loses access.",
            confirmLabel = "Revoke",
            danger = true,
            onConfirm = {
                revoking = null
                onRevoke(share.id)
            },
            onDismiss = { revoking = null },
        )
    }
}
