package com.sonicstarsolutions.rustyfiles.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sonicstarsolutions.rustyfiles.app.ui.theme.DialogShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FieldShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.PillShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.SheetTopShape
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

// ── Dialogs ──────────────────────────────────────────────────────────────────────────────

@Composable
internal fun FoundryDialogScaffold(
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FoundryTheme.colors
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (dismissible) onDismissRequest() },
                )
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 372.dp)
                    .fillMaxWidth()
                    .clip(DialogShape)
                    .background(colors.surface, DialogShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun DialogActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = FoundryTheme.colors.accent,
    enabled: Boolean = true,
) {
    val colors = FoundryTheme.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(PillShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = FoundryTheme.type.button.copy(
                color = if (enabled) color else color.copy(alpha = 0.40f),
            ),
            maxLines = 1,
        )
    }
}

@Composable
fun FoundryConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    dismissLabel: String = "Cancel",
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryDialogScaffold(onDismissRequest = onDismiss) {
        Column(modifier = modifier) {
            Text(
                text = title,
                style = type.sheetTitle.copy(color = colors.ink),
                modifier = Modifier.padding(end = 6.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = type.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = colors.inkSecondary),
                modifier = Modifier.padding(end = 6.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogActionButton(
                    label = dismissLabel,
                    onClick = onDismiss,
                    color = colors.inkSecondary,
                )
                DialogActionButton(
                    label = confirmLabel,
                    onClick = onConfirm,
                    color = if (danger) colors.danger else colors.accent,
                )
            }
        }
    }
}

/** Cannot be dismissed: every way out is an explicit choice about the file. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoundryNameConflictDialog(
    filename: String,
    folder: String,
    othersWaiting: Int,
    onReplace: (applyToAll: Boolean) -> Unit,
    onKeepBoth: (applyToAll: Boolean) -> Unit,
    onSkip: (applyToAll: Boolean) -> Unit,
    message: String? = null,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var applyToAll by rememberSaveable { mutableStateOf(false) }
    val all = applyToAll && othersWaiting > 0
    FoundryDialogScaffold(onDismissRequest = {}, dismissible = false) {
        Text(text = "Name already taken", style = type.sheetTitle.copy(color = colors.ink))
        Spacer(Modifier.height(8.dp))
        Text(
            text = message ?: "\"$filename\" is already in $folder or waiting to upload there.",
            style = type.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = colors.inkSecondary),
        )
        if (othersWaiting > 0) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = applyToAll, role = Role.Checkbox) { applyToAll = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = applyToAll,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.accent,
                        uncheckedColor = colors.inkSecondary,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Apply to all ${othersWaiting + 1} conflicts",
                    style = type.body.copy(fontSize = 14.sp, color = colors.ink),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            DialogActionButton(label = "Skip", onClick = { onSkip(all) }, color = colors.inkSecondary)
            DialogActionButton(label = "Keep both", onClick = { onKeepBoth(all) })
            DialogActionButton(label = "Replace", onClick = { onReplace(all) })
        }
    }
}

@Composable
fun FoundryFormDialog(
    title: String,
    description: String,
    initialValue: String,
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    validate: (String) -> String? = { null },
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    val trimmed = value.trim()
    val validationError = validate(trimmed)
    val hasError = validationError != null && value.isNotEmpty()
    val canConfirm = trimmed.isNotEmpty() && validationError == null
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 372.dp)
                    .fillMaxWidth()
                    .clip(DialogShape)
                    .background(colors.surface, DialogShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(start = 22.dp, end = 16.dp, top = 22.dp, bottom = 12.dp),
            ) {
                Text(
                    text = title,
                    style = type.sheetTitle.copy(color = colors.ink),
                    modifier = Modifier.padding(end = 6.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = description,
                    style = type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.inkSecondary),
                    modifier = Modifier.padding(end = 6.dp),
                )
                Spacer(Modifier.height(16.dp))
                FoundryTextField(
                    value = value,
                    onValueChange = { value = it },
                    placeholder = placeholder,
                    isError = hasError,
                    height = 48.dp,
                    radius = 10.dp,
                    contentDescription = placeholder,
                    textStyle = type.body.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = colors.ink,
                    ),
                    imeAction = ImeAction.Done,
                    onImeAction = { if (canConfirm) onConfirm(trimmed) },
                    basicTextFieldModifier = Modifier.focusRequester(focusRequester),
                    modifier = Modifier.padding(end = 6.dp),
                )
                if (hasError && validationError != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(start = 3.dp, end = 6.dp)
                            .semantics { liveRegion = LiveRegionMode.Assertive },
                    ) {
                        Icon(
                            imageVector = FoundryIcons.Error,
                            contentDescription = "Error",
                            tint = colors.danger,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = validationError,
                            style = type.body.copy(fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.danger),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DialogActionButton(
                        label = "Cancel",
                        onClick = onDismiss,
                        color = colors.inkSecondary,
                    )
                    DialogActionButton(
                        label = confirmLabel,
                        onClick = { if (canConfirm) onConfirm(trimmed) },
                        color = colors.accent,
                        enabled = canConfirm,
                        modifier = Modifier.semantics {
                            stateDescription = if (canConfirm) "" else "Disabled"
                        },
                    )
                }
            }
        }
    }
}

/** What did not work, item by item. */
@Composable
fun FoundryReportDialog(title: String, body: String, onDismiss: () -> Unit) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryDialogScaffold(onDismissRequest = onDismiss) {
        Text(text = title, style = type.sheetTitle.copy(color = colors.ink))
        Spacer(Modifier.height(8.dp))
        Text(text = body, style = type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.inkSecondary))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            DialogActionButton(label = "Close", onClick = onDismiss)
        }
    }
}

/** Keep both or leave the rest alone: for several names taken at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoundryBulkConflictDialog(
    body: String,
    onReplace: (() -> Unit)?,
    onKeepBoth: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryDialogScaffold(onDismissRequest = {}, dismissible = false) {
        Text(text = "Name already taken", style = type.sheetTitle.copy(color = colors.ink))
        Spacer(Modifier.height(8.dp))
        Text(text = body, style = type.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = colors.inkSecondary))
        Spacer(Modifier.height(14.dp))
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            DialogActionButton(label = "Skip", onClick = onSkip, color = colors.inkSecondary)
            DialogActionButton(label = "Keep both", onClick = onKeepBoth)
            if (onReplace != null) DialogActionButton(label = "Replace", onClick = onReplace)
        }
    }
}

/** Replacing destroys the target, so it is offered only when both are files, and says so. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoundryMoveConflictDialog(
    destination: String,
    canReplace: Boolean,
    onReplace: () -> Unit,
    onKeepBoth: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryDialogScaffold(onDismissRequest = onCancel) {
        Text(text = "Name already taken", style = type.sheetTitle.copy(color = colors.ink))
        Spacer(Modifier.height(8.dp))
        Text(
            text = "$destination already exists." + if (canReplace) {
                " Replacing destroys that file permanently. It does not go to Trash and no version is kept."
            } else {
                ""
            },
            style = type.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = colors.inkSecondary),
        )
        Spacer(Modifier.height(14.dp))
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            DialogActionButton(label = "Cancel", onClick = onCancel, color = colors.inkSecondary)
            if (canReplace) {
                DialogActionButton(label = "Replace permanently", onClick = onReplace, color = colors.danger)
            }
            DialogActionButton(label = "Keep both", onClick = onKeepBoth)
        }
    }
}

// ── Bottom sheet / side panel ────────────────────────────────────────────────────────────

@Composable
private fun SheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(top = 10.dp, bottom = 8.dp)
            .width(36.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(FoundryTheme.colors.ruleStrong),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoundryBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FoundryTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier,
        shape = SheetTopShape,
        containerColor = colors.surface,
        contentColor = colors.ink,
        scrimColor = colors.scrim,
        dragHandle = { SheetDragHandle() },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 10.dp),
            content = content,
        )
    }
}

data class ActionSheetAction(
    val label: String,
    val icon: ImageVector,
    val sublabel: String? = null,
    val primary: Boolean = false,
    val destructive: Boolean = false,
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun ActionSheetRows(
    actions: List<ActionSheetAction>,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(modifier.fillMaxWidth()) {
        actions.forEach { action ->
            if (action.dividerBefore) {
                Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    HorizontalDivider(color = colors.rule, thickness = 1.dp)
                }
            }
            val labelColor = when {
                action.destructive -> colors.danger
                action.primary -> colors.accent
                else -> colors.ink
            }
            val plateBg = when {
                action.destructive -> colors.danger.copy(alpha = if (colors.isDark) 0.14f else 0.09f)
                action.primary -> colors.accentTint
                else -> colors.surfaceRaised
            }
            val iconTint = when {
                action.destructive -> colors.danger
                action.primary -> colors.accent
                else -> colors.inkSecondary
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClick = action.onClick)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(plateBg, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = action.label,
                        style = (if (action.primary) type.sheetActionPrimary else type.sheetAction).copy(color = labelColor),
                    )
                    if (action.sublabel != null) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = action.sublabel,
                            style = type.sheetSublabel.copy(color = colors.inkSecondary),
                        )
                    }
                }
                if (action.primary) {
                    Icon(
                        imageVector = FoundryIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionSheetHeader(
    entry: FileEntryDto,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeTile(kind = tileKindFor(entry), size = 42.dp, iconSize = 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.name,
                        style = type.itemName.copy(color = colors.ink),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isFavourite) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = FoundryIcons.StarFill,
                            contentDescription = "Favourite",
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = "/${entry.path.trimStart('/')}",
                    style = type.monoMeta.copy(color = colors.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = entryMeta(entry),
                    style = type.monoSmall.copy(color = colors.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
    }
}

@Composable
fun FoundryActionSheet(
    entry: FileEntryDto,
    isFavourite: Boolean,
    actions: List<ActionSheetAction>,
    isTablet: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = FoundryTheme.colors
    // Wrap callbacks so the sheet closes before the action runs.
    val wrapped = actions.map { action ->
        action.copy(onClick = {
            onDismiss()
            action.onClick()
        })
    }
    if (!isTablet) {
        FoundryBottomSheet(onDismissRequest = onDismiss) {
            ActionSheetHeader(entry = entry, isFavourite = isFavourite)
            Spacer(Modifier.height(6.dp))
            ActionSheetRows(actions = wrapped)
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(392.dp)
                        .heightIn(max = 720.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.surface, RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 10.dp),
                ) {
                    Spacer(Modifier.height(6.dp))
                    ActionSheetHeader(entry = entry, isFavourite = isFavourite)
                    Spacer(Modifier.height(6.dp))
                    ActionSheetRows(actions = wrapped)
                }
            }
        }
    }
}

// ── Help sheet (Connect token help) ──────────────────────────────────────────────────────

@Composable
fun FoundryHelpSheet(onDismiss: () -> Unit) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val steps = listOf(
        "Open the RustyDrive web UI" to "Sign in to the same server address you entered here.",
        "Go to Settings → API Tokens" to "Create a new token and copy the value that starts with rf_.",
        "Paste it here and connect" to "The app checks the token once, then stores it securely on this device.",
        "Allow local network access if asked" to "Android 17+ asks for Nearby devices access to reach a server on Wi-Fi or Ethernet. VPN connections do not need it.",
    )
    FoundryBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = "Create an API token",
                style = type.sheetTitle.copy(color = colors.ink),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Tokens are created on the server. They are revoked if the password or two-factor settings change.",
                style = type.body.copy(color = colors.inkSecondary),
            )
            Spacer(Modifier.height(18.dp))
            steps.forEachIndexed { index, (title, body) ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(colors.accentTint, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = type.monoMeta.copy(color = colors.accent, fontWeight = FontWeight.Medium),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.ink),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = body,
                            style = type.body.copy(fontSize = 13.5.sp, lineHeight = 19.sp, color = colors.inkSecondary),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            FoundryButton(
                text = "Got it",
                onClick = onDismiss,
                fillWidth = true,
                height = 52.dp,
            )
        }
    }
}

// ── Underlined Foundry tabs ──────────────────────────────────────────────────────────────

@Composable
fun FoundryTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(modifier.fillMaxWidth()) {
        // Equal widths truncate the labels past this many, so those scroll instead.
        val scrolls = tabs.size > 5
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
            verticalAlignment = Alignment.Bottom,
        ) {
            tabs.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Column(
                    modifier = Modifier
                        .then(if (scrolls) Modifier.width(88.dp) else Modifier.weight(1f))
                        .height(48.dp)
                        .clickable(role = Role.Tab, onClick = { onSelect(index) })
                        .semantics { stateDescription = if (selected) "Selected" else "Not selected" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = type.body.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 14.5.sp,
                                color = if (selected) colors.accent else colors.inkSecondary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                            .background(if (selected) colors.accent else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
    }
}
