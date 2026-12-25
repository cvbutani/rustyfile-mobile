package com.sonicstarsolutions.rustyfiles.app.ui.components

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicstarsolutions.rustyfiles.app.ui.theme.DMMonoFamily
import com.sonicstarsolutions.rustyfiles.app.ui.theme.EmblemShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FieldShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryColors
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.LocalReducedMotion
import com.sonicstarsolutions.rustyfiles.app.ui.theme.PillShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.TileShape
import com.sonicstarsolutions.rustyfiles.app.ui.theme.formatBytes
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ── Brand emblem ─────────────────────────────────────────────────────────────────────────

@Composable
fun FoundryEmblem(size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val colors = FoundryTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(EmblemShape)
            .background(colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "R",
            style = TextStyle(
                fontFamily = com.sonicstarsolutions.rustyfiles.app.ui.theme.BarlowCondensedFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.72f).sp,
                lineHeight = (size.value * 0.72f).sp,
                color = colors.onAccent,
            ),
            modifier = Modifier.padding(bottom = size * 0.04f),
        )
    }
}

// ── Type tiles ───────────────────────────────────────────────────────────────────────────

enum class FileTileKind { Folder, Text, Image, Video, Audio, Archive, File }

fun tileKindFor(entry: FileEntryDto): FileTileKind = when {
    entry.isDir -> FileTileKind.Folder
    FileKinds.isImage(entry) -> FileTileKind.Image
    FileKinds.isVideo(entry) -> FileTileKind.Video
    FileKinds.isAudio(entry) -> FileTileKind.Audio
    FileKinds.isText(entry) -> FileTileKind.Text
    isArchiveName(entry.name) -> FileTileKind.Archive
    else -> FileTileKind.File
}

fun isArchiveName(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".zip") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz") ||
        lower.endsWith(".gz") || lower.endsWith(".tar") || lower.endsWith(".rar") ||
        lower.endsWith(".7z")
}

fun tileKindForName(name: String, isDir: Boolean = false): FileTileKind {
    if (isDir) return FileTileKind.Folder
    val lower = name.lowercase(Locale.ROOT)
    val ext = lower.substringAfterLast('.', "")
    return when {
        isArchiveName(lower) -> FileTileKind.Archive
        ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "svg") -> FileTileKind.Image
        ext in setOf("mp4", "mov", "mkv", "webm", "avi", "m4v", "m3u8") -> FileTileKind.Video
        ext in setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus") -> FileTileKind.Audio
        ext in setOf(
            "md", "markdown", "txt", "json", "xml", "yaml", "yml", "toml", "ini", "conf",
            "kt", "kts", "swift", "rs", "py", "js", "ts", "jsx", "tsx", "html", "css", "sh",
            "csv", "log", "sql",
        ) -> FileTileKind.Text
        else -> FileTileKind.File
    }
}

private fun tileIcon(kind: FileTileKind): ImageVector = when (kind) {
    FileTileKind.Folder -> FoundryIcons.Folder
    FileTileKind.Text -> FoundryIcons.Description
    FileTileKind.Image -> FoundryIcons.Image
    FileTileKind.Video -> FoundryIcons.Movie
    FileTileKind.Audio -> FoundryIcons.MusicNote
    FileTileKind.Archive -> FoundryIcons.Inventory2
    FileTileKind.File -> FoundryIcons.Description
}

@Composable
fun TypeTile(
    kind: FileTileKind,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = if (size >= 40.dp) 22.dp else 20.dp,
) {
    val colors = FoundryTheme.colors
    val (bg, border, tint) = when (kind) {
        FileTileKind.Folder -> Triple(colors.accentTint, colors.accent.copy(alpha = 0.22f), colors.accent)
        FileTileKind.Image -> Triple(
            colors.ok.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
            colors.ok.copy(alpha = 0.30f),
            colors.ok,
        )
        FileTileKind.Text, FileTileKind.Video, FileTileKind.Audio,
        FileTileKind.Archive, FileTileKind.File,
        -> Triple(colors.surface, colors.rule, colors.inkSecondary)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(TileShape)
            .background(bg, TileShape)
            .border(1.dp, border, TileShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = tileIcon(kind),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

// ── Icon button ──────────────────────────────────────────────────────────────────────────

@Composable
fun FoundryIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = FoundryTheme.colors.ink,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    background: Color? = null,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val bg = when {
        background != null -> if (pressed) background.copy(alpha = 0.82f) else background
        pressed -> FoundryTheme.colors.surfaceRaised.copy(alpha = 0.7f)
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bg, shape)
            .then(
                if (focused) Modifier.border(1.5.dp, FoundryTheme.colors.accent, shape) else Modifier,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier.size(iconSize),
        )
    }
}

// ── Buttons ──────────────────────────────────────────────────────────────────────────────

enum class FoundryButtonStyle { Primary, Secondary, Tonal, Text, DangerText, Danger }

@Composable
fun FoundryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: FoundryButtonStyle = FoundryButtonStyle.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    height: Dp = 48.dp,
    fillWidth: Boolean = false,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val active = enabled && !loading

    val container = when (style) {
        FoundryButtonStyle.Primary -> if (pressed) colors.accentPressed else colors.accent
        FoundryButtonStyle.Secondary -> if (pressed) colors.surfaceRaised else colors.surface
        FoundryButtonStyle.Tonal -> if (pressed) colors.accentTint.copy(alpha = 0.22f) else colors.accentTint
        FoundryButtonStyle.Text, FoundryButtonStyle.DangerText -> Color.Transparent
        FoundryButtonStyle.Danger -> if (pressed) colors.danger.copy(alpha = 0.86f) else colors.danger
    }
    val content = when (style) {
        FoundryButtonStyle.Primary -> colors.onAccent
        FoundryButtonStyle.Secondary -> colors.ink
        FoundryButtonStyle.Tonal -> colors.accent
        FoundryButtonStyle.Text -> colors.inkSecondary
        FoundryButtonStyle.DangerText -> colors.danger
        FoundryButtonStyle.Danger -> colors.surface
    }
    val borderColor = when (style) {
        FoundryButtonStyle.Secondary -> colors.ruleStrong
        else -> null
    }
    val shape = PillShape
    val dim = if (active || loading) 1f else 0.40f

    Box(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(height)
            .alpha(dim)
            .clip(shape)
            .background(container, shape)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier,
            )
            .then(
                if (focused) {
                    Modifier.border(
                        2.dp,
                        if (style == FoundryButtonStyle.Primary) content else colors.accent,
                        shape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (style == FoundryButtonStyle.Text || style == FoundryButtonStyle.DangerText) 14.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) {
                PourSpinner(size = 16.dp, color = content)
            } else if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                style = type.button.copy(color = content),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null && !loading) {
                Icon(trailingIcon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun PourSpinner(size: Dp = 18.dp, color: Color = FoundryTheme.colors.accent, strokeWidth: Dp = 2.dp) {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "spinner-angle",
    )
    Canvas(modifier = Modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        drawArc(
            color = color.copy(alpha = 0.22f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke),
        )
        drawArc(
            color = color,
            startAngle = if (reduced) 0f else angle,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = stroke),
        )
    }
}

// ── Text field ───────────────────────────────────────────────────────────────────────────

@Composable
fun FoundryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    textStyle: TextStyle = FoundryTheme.type.body.copy(color = FoundryTheme.colors.ink),
    placeholderStyle: TextStyle = textStyle.copy(color = FoundryTheme.colors.inkTertiary),
    height: Dp = 48.dp,
    radius: Dp = 10.dp,
    contentDescription: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean = true,
    onFocused: ((Boolean) -> Unit)? = null,
    basicTextFieldModifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val shape = RoundedCornerShape(radius)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor = when {
        isError -> colors.danger
        focused -> colors.accent
        else -> colors.rule
    }
    val ringColor = when {
        isError -> colors.danger.copy(alpha = 0.10f)
        focused -> colors.accentTint
        else -> Color.Transparent
    }
    androidx.compose.runtime.LaunchedEffect(focused) { onFocused?.invoke(focused) }
    Box(
        modifier = modifier
            .background(ringColor, RoundedCornerShape(radius + 3.dp))
            .padding(3.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle,
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onDone = { onImeAction?.invoke() },
                onGo = { onImeAction?.invoke() },
                onSend = { onImeAction?.invoke() },
                onSearch = { onImeAction?.invoke() },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height)
                .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
                .then(basicTextFieldModifier),
            decorationBox = { inner ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                        .clip(shape)
                        .background(colors.surface, shape)
                        .border(1.dp, borderColor, shape)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = if (isError) colors.danger else colors.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                style = placeholderStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                    if (trailing != null) {
                        Spacer(Modifier.width(4.dp))
                        trailing()
                    }
                }
            },
        )
    }
}

// ── Small labels ─────────────────────────────────────────────────────────────────────────

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = FoundryTheme.colors.inkSecondary,
) {
    Text(
        text = text,
        style = FoundryTheme.type.monoLabel.copy(color = color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
fun LedgerGroupHeader(
    label: String,
    trailing: String,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(label, Modifier.weight(1f))
        SectionLabel(trailing, color = colors.inkTertiary)
    }
}

@Composable
fun Stamp(text: String, color: Color = FoundryTheme.colors.ok, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = FoundryTheme.type.stamp.copy(color = color),
        maxLines = 1,
        modifier = modifier
            .border(1.dp, color, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

// ── Ledger rows ──────────────────────────────────────────────────────────────────────────

@Composable
fun LedgerRow(
    kind: FileTileKind,
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    titleAnnotated: AnnotatedString? = null,
    metaAnnotated: AnnotatedString? = null,
    secondMeta: String? = null,
    isFavourite: Boolean = false,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    menuDescription: String? = null,
    tileSize: Dp = 36.dp,
    minHeight: Dp = 68.dp,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    secondMetaAnnotated: AnnotatedString? = null,
    onLongClick: (() -> Unit)? = null,
    /** Not null while selecting: a check mark replaces the tile. */
    selected: Boolean? = null,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .then(
                        when {
                            onClick == null -> Modifier
                            selected != null -> Modifier.toggleable(value = selected, role = Role.Checkbox) { onClick() }
                            else -> Modifier.combinedClickable(
                                role = Role.Button,
                                onLongClickLabel = if (onLongClick != null) "Select" else null,
                                onLongClick = onLongClick,
                                onClick = onClick,
                            )
                        },
                    )
                    .background(if (selected == true) colors.accentTint else Color.Transparent)
                    .padding(start = 16.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected != null) {
                    SelectionMark(selected, tileSize)
                } else if (leading != null) {
                    leading()
                } else {
                    TypeTile(kind = kind, size = tileSize)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = titleAnnotated ?: AnnotatedString(title),
                            style = type.rowName.copy(color = colors.ink),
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
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    if (meta.isNotEmpty() || metaAnnotated != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = metaAnnotated ?: AnnotatedString(meta),
                            style = type.rowMeta.copy(color = colors.inkSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (secondMetaAnnotated != null) {
                        Text(
                            text = secondMetaAnnotated,
                            style = type.rowMeta.copy(color = colors.inkSecondary),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (secondMeta != null) {
                        Text(
                            text = secondMeta,
                            style = type.rowMeta.copy(color = colors.inkSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (trailing != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        content = trailing,
                    )
                }
                if (showChevron) {
                    Icon(
                        imageVector = FoundryIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.inkTertiary,
                        modifier = Modifier
                            .padding(start = 2.dp, end = 2.dp)
                            .size(18.dp),
                    )
                }
                if (onMenuClick != null) {
                    FoundryIconButton(
                        icon = FoundryIcons.MoreVert,
                        contentDescription = menuDescription ?: "Actions for $title",
                        onClick = onMenuClick,
                        tint = colors.inkSecondary,
                        iconSize = 22.dp,
                    )
                }
            }
            HorizontalDivider(color = colors.rule, thickness = 1.dp)
        }
    }
    if (modifier != Modifier) {
        Box(modifier) { body() }
    } else {
        body()
    }
}

/** Check circle shown in selection mode. */
@Composable
fun SelectionMark(selected: Boolean, size: Dp = 36.dp) {
    val colors = FoundryTheme.colors
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) colors.accent else colors.surface)
                .border(1.5.dp, if (selected) colors.accent else colors.ruleStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(FoundryIcons.Check, null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
        }
    }
}

// ── Pour Line ────────────────────────────────────────────────────────────────────────────

enum class PourState { Uploading, Failed, Completed }

@Composable
fun PourLine(
    progress: Float,
    state: PourState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    contentDescription: String = "Upload progress",
) {
    val colors = FoundryTheme.colors
    val reduced = LocalReducedMotion.current
    val fraction by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (reduced) 0 else 450, easing = LinearEasing),
        label = "pour-fill",
    )
    val transition = rememberInfiniteTransition(label = "pour-heat")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pour-sweep",
    )
    val trackHeight = if (compact) 5.dp else 6.dp
    val pct = (fraction * 100f).toInt()
    val semanticsLabel = when (state) {
        PourState.Uploading -> "Uploading, $pct%"
        PourState.Failed -> "Upload failed, $pct%"
        PourState.Completed -> "Uploaded, 100%"
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight + 6.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                this.contentDescription = contentDescription
                stateDescription = semanticsLabel
            },
    ) {
        val padY = 3.dp.toPx()
        val trackH = size.height - padY * 2
        val trackTop = padY
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        val w = size.width

        // track
        drawRoundRect(
            color = colors.surfaceSunken,
            topLeft = Offset(0f, trackTop),
            size = Size(w, trackH),
            cornerRadius = radius,
        )

        // fill (inset 1dp top/bottom)
        val fillW = (w * fraction).coerceAtLeast(0f)
        if (fillW > 0f) {
            val fillColor = when (state) {
                PourState.Failed -> colors.danger
                PourState.Completed -> colors.ok
                PourState.Uploading -> colors.accent
            }
            val inset = 1.dp.toPx()
            clipRect(left = 0f, top = 0f, right = fillW, bottom = size.height) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, trackTop + inset),
                    size = Size(fillW, (trackH - inset * 2).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
                if (state == PourState.Uploading && !reduced && fillW > 2f) {
                    val band = w * 0.42f
                    val cx = -band + (w + band * 2f) * sweep
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                colors.pourHeat.copy(alpha = 0.82f),
                                Color.Transparent,
                            ),
                            startX = cx - band / 2f,
                            endX = cx + band / 2f,
                        ),
                        topLeft = Offset(0f, trackTop + inset),
                        size = Size(fillW, (trackH - inset * 2).coerceAtLeast(1f)),
                    )
                }
            }

            // leading meniscus only while uploading
            if (state == PourState.Uploading && fillW > 1f) {
                val mW = 2.dp.toPx()
                val mH = trackH + 6.dp.toPx()
                val mLeft = (fillW - mW / 2f).coerceIn(0f, w - mW)
                val mTop = trackTop + (trackH - mH) / 2f
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(mLeft, mTop),
                    size = Size(mW, mH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                )
                drawRoundRect(
                    color = colors.pourMeniscus,
                    topLeft = Offset(mLeft, mTop),
                    size = Size(mW, mH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // ticks above fill so they stay visible (25 / 50 / 75)
        val tickColor = colors.ruleStrong
        val tickOver = 2.dp.toPx()
        for (t in listOf(0.25f, 0.5f, 0.75f)) {
            val x = (w * t).coerceIn(0.5.dp.toPx(), w - 0.5.dp.toPx())
            drawLine(
                color = tickColor,
                start = Offset(x, trackTop - tickOver + 0.5f),
                end = Offset(x, trackTop + trackH + tickOver),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}

// ── Upload ticker ────────────────────────────────────────────────────────────────────────

@Composable
fun UploadTicker(
    filename: String,
    progress: Float,
    state: PourState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val pct = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
    val accentColor = when (state) {
        PourState.Failed -> colors.danger
        PourState.Completed -> colors.ok
        PourState.Uploading -> colors.accent
    }
    val statusText = when (state) {
        PourState.Failed -> "Upload failed, $pct%"
        PourState.Completed -> "Uploaded, 100%"
        PourState.Uploading -> "Uploading $filename, $pct%"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface, RoundedCornerShape(10.dp))
            .border(1.dp, colors.rule, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$statusText. Open transfers" }
            .padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(TileShape)
                .background(if (state == PourState.Failed) colors.danger.copy(alpha = 0.12f) else colors.accentTint, TileShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (state == PourState.Failed) FoundryIcons.Error else FoundryIcons.Upload,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = filename,
                    style = type.body.copy(fontWeight = FontWeight.Medium, fontSize = 14.5.sp, color = colors.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state == PourState.Failed) "Failed" else "$pct%",
                    style = type.monoPercent.copy(color = accentColor, fontSize = 11.5.sp),
                )
            }
            Spacer(Modifier.height(4.dp))
            PourLine(
                progress = progress,
                state = state,
                compact = true,
                contentDescription = "Upload progress for $filename",
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = type.monoSmall.copy(color = colors.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = FoundryIcons.ChevronRight,
            contentDescription = null,
            tint = colors.inkTertiary,
            modifier = Modifier.padding(start = 2.dp).size(18.dp),
        )
    }
}

// ── Stats strip ──────────────────────────────────────────────────────────────────────────

@Composable
fun StatsStrip(
    cells: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        ) {
            cells.forEachIndexed { index, (label, value) ->
                if (index > 0) {
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.rule),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = label.uppercase(Locale.ROOT),
                        style = type.monoLabel.copy(color = colors.inkSecondary, fontSize = 10.sp, letterSpacing = 0.7.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = value,
                        style = type.monoValue.copy(color = colors.ink, fontSize = 13.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
    }
}

// ── Load more footer ─────────────────────────────────────────────────────────────────────

@Composable
fun LoadMoreFooter(
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Load more",
) {
    val colors = FoundryTheme.colors
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (loading) {
                PourSpinner(size = 16.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = if (loading) "Loading more…" else label,
                style = FoundryTheme.type.monoMeta.copy(
                    color = if (loading) colors.inkSecondary else colors.accent,
                    fontWeight = FontWeight.Medium,
                ),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ── Banners ──────────────────────────────────────────────────────────────────────────────

enum class BannerKind { Warning, Error, Info }

@Composable
fun Banner(
    kind: BannerKind,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    detail: String? = null,
    icon: ImageVector? = null,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val bg = when (kind) {
        BannerKind.Warning -> colors.warning.copy(alpha = if (colors.isDark) 0.16f else 0.13f)
        BannerKind.Error -> colors.danger.copy(alpha = if (colors.isDark) 0.15f else 0.10f)
        BannerKind.Info -> colors.surfaceRaised
    }
    val tint = when (kind) {
        BannerKind.Warning -> colors.warning
        BannerKind.Error -> colors.danger
        BannerKind.Info -> colors.inkSecondary
    }
    val resolvedIcon = icon ?: when (kind) {
        BannerKind.Warning -> FoundryIcons.WifiOff
        BannerKind.Error -> FoundryIcons.Error
        BannerKind.Info -> FoundryIcons.Info
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg, RoundedCornerShape(10.dp))
            .padding(start = 13.dp, end = if (actionLabel != null) 4.dp else 13.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = resolvedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.padding(top = 1.dp).size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.body.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    color = colors.ink,
                ),
            )
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = body,
                    style = type.body.copy(fontSize = 13.sp, lineHeight = 18.sp, color = colors.inkSecondary),
                )
            }
            if (!detail.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = detail,
                    style = type.monoSmall.copy(color = colors.inkSecondary),
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    style = type.button.copy(fontSize = 13.5.sp, color = colors.accent),
                )
            }
        }
    }
}

// ── Empty / error states ─────────────────────────────────────────────────────────────────

@Composable
fun FoundryEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    tonalIcon: Boolean = false,
    iconTint: Color? = null,
    iconBackground: Color? = null,
    compact: Boolean = false,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val tint = iconTint ?: if (tonalIcon) colors.accent else colors.inkSecondary
    val plate = iconBackground ?: if (tonalIcon) colors.accentTint else colors.surfaceRaised
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 28.dp else 24.dp, vertical = if (compact) 28.dp else 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 54.dp else 64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(plate, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (compact) 26.dp else 30.dp),
            )
        }
        Spacer(Modifier.height(if (compact) 14.dp else 18.dp))
        Text(
            text = title,
            style = (if (compact) type.itemName else type.stateHeadline).copy(color = colors.ink),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = type.body.copy(
                fontSize = if (compact) 13.5.sp else 15.sp,
                lineHeight = if (compact) 19.sp else 22.sp,
                color = colors.inkSecondary,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(if (compact) 16.dp else 22.dp))
            if (compact || secondaryActionLabel != null) {
                FoundryButton(
                    text = actionLabel,
                    onClick = onAction,
                    style = FoundryButtonStyle.Secondary,
                    height = 48.dp,
                )
            } else {
                FoundryButton(text = actionLabel, onClick = onAction)
            }
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(Modifier.height(10.dp))
            FoundryButton(
                text = secondaryActionLabel,
                onClick = onSecondaryAction,
                style = FoundryButtonStyle.Secondary,
            )
        }
    }
}

// ── Loading skeletons ────────────────────────────────────────────────────────────────────

@Composable
fun SkeletonLedger(
    rows: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = FoundryTheme.colors
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-pulse",
    )
    val alpha = if (reduced) 0.75f else pulse
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Loading files" },
    ) {
        repeat(rows) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 64.dp else 68.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .alpha(alpha)
                        .background(colors.surfaceRaised, TileShape),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.46f else 0.34f)
                            .height(10.dp)
                            .alpha(alpha)
                            .background(colors.surfaceRaised, RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.28f else 0.40f)
                            .height(8.dp)
                            .alpha(alpha)
                            .background(colors.surfaceRaised, RoundedCornerShape(4.dp)),
                    )
                }
            }
            HorizontalDivider(color = colors.rule, thickness = 1.dp)
        }
    }
}

// ── Snackbar ─────────────────────────────────────────────────────────────────────────────

@Composable
fun FoundrySnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        val colors = FoundryTheme.colors
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.snackBg,
            contentColor = colors.snackText,
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(max = 440.dp),
        ) {
            Text(
                text = data.visuals.message,
                style = FoundryTheme.type.body.copy(
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = colors.snackText,
                ),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            )
        }
    }
}

// ── Navigation ───────────────────────────────────────────────────────────────────────────

enum class RootTab(val label: String) {
    Files("Files"),
    Library("Library"),
    Transfers("Transfers"),
}

private fun tabIcon(tab: RootTab): ImageVector = when (tab) {
    RootTab.Files -> FoundryIcons.Folder
    RootTab.Library -> FoundryIcons.Bookmark
    RootTab.Transfers -> FoundryIcons.SwapVert
}

@Composable
private fun TransferBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val colors = FoundryTheme.colors
    Box(
        modifier = modifier
            .heightIn(min = 17.dp)
            .clip(CircleShape)
            .background(colors.accent, CircleShape)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            style = TextStyle(
                fontFamily = DMMonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 9.5.sp,
                lineHeight = 13.sp,
                color = colors.onAccent,
            ),
            maxLines = 1,
        )
    }
}

@Composable
fun FoundryBottomBar(
    selected: RootTab,
    badgeCount: Int,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RootTab.entries.forEach { tab ->
                val active = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(role = Role.Tab, onClick = { onSelect(tab) })
                        .semantics { stateDescription = if (active) "Selected" else "Not selected" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(30.dp)
                            .clip(PillShape)
                            .background(if (active) colors.accentTint else Color.Transparent, PillShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = tabIcon(tab),
                            contentDescription = null,
                            tint = if (active) colors.accent else colors.inkSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        if (tab == RootTab.Transfers && badgeCount > 0) {
                            TransferBadge(
                                count = badgeCount,
                                modifier = Modifier.align(Alignment.TopEnd).offsetCompat(x = -4.dp, y = 0.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = type.body.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            color = if (active) colors.accent else colors.inkSecondary,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun Modifier.offsetCompat(x: Dp = 0.dp, y: Dp = 0.dp): Modifier =
    this.offset(x = x, y = y)

@Composable
fun FoundryNavigationRail(
    selected: RootTab,
    badgeCount: Int,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Row(modifier = modifier.fillMaxHeight().background(colors.ground)) {
        Column(
            modifier = Modifier
                .width(92.dp)
                .fillMaxHeight()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FoundryEmblem(size = 30.dp)
            Spacer(Modifier.height(22.dp))
            RootTab.entries.forEach { tab ->
                val active = tab == selected
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .clickable(role = Role.Tab, onClick = { onSelect(tab) })
                        .semantics { stateDescription = if (active) "Selected" else "Not selected" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(32.dp)
                            .clip(PillShape)
                            .background(if (active) colors.accentTint else Color.Transparent, PillShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = tabIcon(tab),
                            contentDescription = null,
                            tint = if (active) colors.accent else colors.inkSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        if (tab == RootTab.Transfers && badgeCount > 0) {
                            TransferBadge(
                                count = badgeCount,
                                modifier = Modifier.align(Alignment.TopEnd).offsetCompat(x = (-2).dp, y = 0.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        style = type.body.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            color = if (active) colors.accent else colors.inkSecondary,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.rule),
        )
    }
}

// ── Top bars ─────────────────────────────────────────────────────────────────────────────

@Composable
fun FilesTopBar(
    title: String,
    isTablet: Boolean,
    onNewFolder: () -> Unit,
    onSettings: () -> Unit,
    backVisible: Boolean = false,
    onBack: (() -> Unit)? = null,
    backContentDescription: String = "Go up one folder",
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = if (isTablet) 28.dp else 16.dp, end = 4.dp, top = if (isTablet) 10.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = backVisible && onBack != null,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.72f, animationSpec = tween(200))) togetherWith
                        (fadeOut(tween(130)) + scaleOut(targetScale = 0.72f, animationSpec = tween(130)))
                },
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
                label = "filesLeadingSlot",
            ) { showBack ->
                if (showBack && onBack != null) {
                    FoundryIconButton(
                        icon = FoundryIcons.ArrowBack,
                        contentDescription = backContentDescription,
                        onClick = onBack,
                        tint = colors.accent,
                        size = 48.dp,
                        iconSize = 23.dp,
                        background = colors.accentTint,
                        shape = RoundedCornerShape(14.dp),
                    )
                } else {
                    FoundryEmblem(size = if (isTablet) 30.dp else 26.dp)
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = (if (isTablet) type.screenTitle else type.topBarTitle).copy(color = colors.ink),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        FoundryIconButton(
            icon = FoundryIcons.CreateNewFolder,
            contentDescription = "New folder",
            onClick = onNewFolder,
            tint = colors.ink,
        )
        FoundryIconButton(
            icon = FoundryIcons.Settings,
            contentDescription = "Settings",
            onClick = onSettings,
            tint = colors.ink,
        )
    }
}

// ── Text / formatting helpers ────────────────────────────────────────────────────────────

/** Highlights case-insensitive occurrences of [query] with accentTint background and accent text. */
@Composable
fun highlightMatch(text: String, query: String): AnnotatedString {
    val colors = FoundryTheme.colors
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    return remember(text, q, colors.accent, colors.accentTint) {
        val lower = text.lowercase(Locale.getDefault())
        val needle = q.lowercase(Locale.getDefault())
        buildAnnotatedString {
            var start = 0
            while (start < text.length) {
                val idx = lower.indexOf(needle, start)
                if (idx < 0) {
                    append(text.substring(start))
                    break
                }
                if (idx > start) append(text.substring(start, idx))
                pushStyle(SpanStyle(color = colors.accent, background = colors.accentTint))
                append(text.substring(idx, idx + needle.length))
                pop()
                start = idx + needle.length
            }
        }
    }
}

fun baseName(path: String): String = path.trimEnd('/').substringAfterLast('/')

fun parentPath(path: String): String {
    val trimmed = path.trim('/')
    val parent = trimmed.substringBeforeLast('/', "")
    return if (parent.isEmpty()) "In root" else "/$parent"
}

fun parentDirectory(path: String): String = path.trimEnd('/').substringBeforeLast('/', "")

fun serverHost(url: String): String =
    url.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')

/** Human metadata line for a listing entry (never raw MIME). */
fun entryMeta(entry: FileEntryDto): String {
    val modified = formatModified(entry.modified)
    return if (entry.isDir) "Folder · $modified" else "${formatBytes(entry.size)} · $modified"
}

/** Search metadata: size · path (or Folder · path). */
fun searchMeta(entry: FileEntryDto): String =
    if (entry.isDir) "Folder · /${entry.path.trimStart('/')}" else "${formatBytes(entry.size)} · /${entry.path.trimStart('/')}"

/** Upper-case type label from MIME / extension, e.g. JPEG, PNG, MP4. */
fun typeLabel(mimeType: String?, name: String): String {
    val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
    val subtype = mime.substringAfter('/', "")
    return when {
        subtype == "jpeg" || subtype == "jpg" -> "JPEG"
        subtype == "svg+xml" -> "SVG"
        subtype.isNotEmpty() && !subtype.contains("+") -> subtype.uppercase(Locale.ROOT)
        else -> {
            val ext = name.substringAfterLast('.', "").uppercase(Locale.ROOT)
            if (ext.isNotEmpty() && ext.length <= 5) ext else "FILE"
        }
    }
}

private fun parseInstant(raw: String): Instant? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    value.toLongOrNull()?.let { number ->
        // Heuristic: values below 10^11 are epoch seconds, otherwise milliseconds.
        return if (number < 100_000_000_000L) Instant.ofEpochSecond(number) else Instant.ofEpochMilli(number)
    }
    return runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull()
        ?: runCatching { Instant.parse(value) }.getOrNull()
        ?: runCatching { LocalDateTime.parse(value).toInstant(ZoneOffset.UTC) }.getOrNull()
        ?: runCatching {
            LocalDate.parse(value).atStartOfDay(ZoneId.systemDefault()).toInstant()
        }.getOrNull()
}

/** Relative-ish modified label: "Just now", "2h ago", "Yesterday", "5 Dec". */
fun formatModified(raw: String, nowMillis: Long = System.currentTimeMillis()): String {
    if (raw.isBlank()) return "Modified recently"
    val instant = parseInstant(raw) ?: return raw
    val millis = instant.toEpochMilli()
    val diff = nowMillis - millis
    val zone = ZoneId.systemDefault()
    val date = instant.atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return when {
        diff in 0..59_999 -> "Just now"
        diff in 60_000..3_599_999 -> "${diff / 60_000}m ago"
        diff in 3_600_000..86_399_999 && date == today -> "${diff / 3_600_000}h ago"
        date == today.minusDays(1) -> "Yesterday"
        date.year == today.year -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis))
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    }
}

/** Epoch-seconds timestamp label, e.g. "Today, 09:41", "Yesterday, 17:02", "4 Dec, 11:20". */
fun formatUnix(seconds: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochSecond(seconds).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val date = dateTime.toLocalDate()
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(seconds * 1000))
    return when {
        date == today -> "Today, $time"
        date == today.minusDays(1) -> "Yesterday, $time"
        date.year == today.year -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(seconds * 1000)) + ", $time"
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(seconds * 1000)) + ", $time"
    }
}

/** "Today", "Yesterday", "2 Dec" for trash "Deleted …" metadata. */
fun formatRelativeDay(seconds: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.year == today.year -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(seconds * 1000))
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(seconds * 1000))
    }
}
