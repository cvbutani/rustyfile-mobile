package com.sonicstarsolutions.rustyfiles.app.ui.browse

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FileTileKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.TypeTile
import com.sonicstarsolutions.rustyfiles.app.ui.components.typeLabel
import com.sonicstarsolutions.rustyfiles.app.ui.theme.formatBytes
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryColors
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider

// ── Editor ───────────────────────────────────────────────────────────────────────────────

@Composable
fun EditorScreen(
    screen: ViewerScreen.Editor,
    onContentChange: (String) -> Unit,
    onSave: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var showDiscard by remember { mutableStateOf(false) }
    val dirty = screen.dirty
    val canSave = dirty && !screen.saving && !screen.conflict && !screen.loading && screen.loadError == null

    val requestBack: () -> Unit = {
        if (dirty) showDiscard = true else onBack()
    }
    BackHandler {
        if (dirty) showDiscard = true else onBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        // Detail bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoundryIconButton(
                icon = FoundryIcons.ArrowBack,
                contentDescription = "Back to files",
                onClick = requestBack,
                tint = colors.ink,
                iconSize = 22.dp,
            )
            Column(Modifier.weight(1f).padding(start = 2.dp)) {
                Text(
                    text = screen.name.ifBlank { screen.path },
                    style = type.rowName.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = colors.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "/${screen.path.trimStart('/')}",
                    style = type.monoSmall.copy(color = colors.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            FoundryButton(
                text = if (screen.saving) "Saving…" else "Save",
                onClick = onSave,
                style = com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButtonStyle.Tonal,
                enabled = canSave,
                loading = screen.saving,
                height = 48.dp,
            )
        }
        HorizontalDivider(color = colors.rule, thickness = 1.dp)

        // Conflict / save-error banners
        if (screen.conflict) {
            Banner(
                kind = BannerKind.Error,
                title = "File changed on the server.",
                body = "Reopen it to load the latest version before saving.",
                actionLabel = "Reload",
                onAction = onReload,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        } else if (screen.reloadError != null) {
            Banner(
                kind = BannerKind.Error,
                title = "Couldn't reload this file.",
                body = screen.reloadError,
                actionLabel = "Try again",
                onAction = onReload,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        } else if (screen.saveError != null) {
            Banner(
                kind = BannerKind.Error,
                title = "Couldn't save changes.",
                body = screen.saveError + " Your edits are still here — try saving again.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        when {
            screen.loadError != null && screen.content.isEmpty() && screen.originalContent.isEmpty() && !dirty -> {
                FoundryEmptyState(
                    icon = FoundryIcons.Error,
                    title = "Couldn't open this file",
                    body = screen.loadError + " Check your connection or server, then try again.",
                    actionLabel = "Try again",
                    onAction = onReload,
                    secondaryActionLabel = "Back to files",
                    onSecondaryAction = onBack,
                    iconTint = colors.danger,
                    iconBackground = colors.danger.copy(alpha = if (colors.isDark) 0.15f else 0.10f),
                    modifier = Modifier.weight(1f),
                )
            }
            screen.loading && screen.content.isEmpty() && screen.originalContent.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    PourSpinner(size = 24.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("Loading file…", style = type.monoMeta.copy(color = colors.inkSecondary))
                }
            }
            else -> {
                FoundryEditorSurface(
                    content = screen.content,
                    path = screen.path,
                    onContentChange = onContentChange,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Status strip
        val lineCount = remember(screen.content) { screen.content.count { it == '\n' } + 1 }
        val (stateLabel, dotColor) = when {
            screen.conflict -> "CONFLICT" to colors.danger
            screen.saving -> "SAVING" to colors.accent
            dirty -> "UNSAVED" to colors.accent
            else -> "SAVED" to colors.ok
        }
        HorizontalDivider(color = colors.rule, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$stateLabel · $lineCount LINES",
                style = type.monoSmall.copy(color = colors.inkSecondary, letterSpacing = 0.5.sp),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "UTF-8 · LF",
                style = type.monoSmall.copy(color = colors.inkSecondary, letterSpacing = 0.5.sp),
                maxLines = 1,
            )
        }
    }

    if (showDiscard) {
        FoundryConfirmDialog(
            title = "Discard changes?",
            body = "Your edits to this file have not been saved. Leaving now will lose them.",
            confirmLabel = "Discard",
            danger = true,
            onConfirm = {
                showDiscard = false
                onBack()
            },
            onDismiss = { showDiscard = false },
        )
    }
}

@Composable
private fun FoundryEditorSurface(
    content: String,
    path: String,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val codeStyle = type.code.copy(color = colors.codeHeading)
    val lineCount = content.count { it == '\n' } + 1
    val lineNumbers = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val highlighted = remember(content, path, colors) { highlightCode(content, path, colors) }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    var editorValue by remember {
        mutableStateOf(TextFieldValue(text = content, selection = TextRange(content.length)))
    }
    LaunchedEffect(content) {
        if (content != editorValue.text) {
            val start = minOf(editorValue.selection.start, editorValue.selection.end)
                .coerceIn(0, content.length)
            val end = maxOf(editorValue.selection.start, editorValue.selection.end)
                .coerceIn(start, content.length)
            editorValue = TextFieldValue(text = content, selection = TextRange(start, end))
        }
    }
    val selectionColors = TextSelectionColors(
        handleColor = colors.accent,
        backgroundColor = colors.accent.copy(alpha = 0.26f),
    )

    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        BoxWithConstraints(modifier.fillMaxWidth().background(colors.codeSurface)) {
            val viewportHeight = maxHeight
            val editorMinHeight = (viewportHeight - 34.dp).coerceAtLeast(0.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .verticalScroll(verticalScroll),
            ) {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = lineNumbers,
                        style = codeStyle.copy(color = colors.codeComment.copy(alpha = 0.85f)),
                        textAlign = TextAlign.End,
                        maxLines = lineCount,
                        modifier = Modifier
                            .width(42.dp)
                            .padding(start = 2.dp, end = 8.dp, top = 10.dp, bottom = 24.dp),
                    )
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val minWidth = maxWidth
                        Box(Modifier.horizontalScroll(horizontalScroll)) {
                            Box(Modifier.widthIn(min = minWidth)) {
                                Box(
                                    Modifier
                                        .padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 24.dp)
                                        .heightIn(min = editorMinHeight),
                                ) {
                                    Text(
                                        text = highlighted,
                                        style = codeStyle,
                                        softWrap = false,
                                    )
                                    BasicTextField(
                                        value = editorValue,
                                        onValueChange = { updated ->
                                            editorValue = updated
                                            if (updated.text != content) onContentChange(updated.text)
                                        },
                                        textStyle = codeStyle.copy(color = Color.Transparent),
                                        cursorBrush = SolidColor(colors.accent),
                                        modifier = Modifier
                                            .matchParentSize()
                                            .onPreviewKeyEvent { event ->
                                                if (event.type == KeyEventType.KeyDown && event.key == Key.Tab) {
                                                    val text = editorValue.text
                                                    val start = minOf(
                                                        editorValue.selection.start,
                                                        editorValue.selection.end,
                                                    ).coerceIn(0, text.length)
                                                    val end = maxOf(
                                                        editorValue.selection.start,
                                                        editorValue.selection.end,
                                                    ).coerceIn(start, text.length)
                                                    val updatedText = text.replaceRange(start, end, "  ")
                                                    editorValue = TextFieldValue(
                                                        text = updatedText,
                                                        selection = TextRange(start + 2),
                                                    )
                                                    if (updatedText != content) onContentChange(updatedText)
                                                    true
                                                } else {
                                                    false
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
    }
}

private fun highlightCode(content: String, path: String, colors: FoundryColors): AnnotatedString {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "md", "markdown" -> highlightMarkdown(content, colors)
        "toml", "ini", "conf" -> highlightToml(content, colors)
        else -> highlightGeneric(content, colors)
    }
}

private val markdownListRegex = Regex("^\\s*([-*]|\\d+\\.)\\s")
private val markdownHeadingRegex = Regex("^\\s*#{1,6}\\s")
private val markdownInlineRegex = Regex("`([^`]+)`|\\*\\*([^*]+)\\*\\*")

private fun AnnotatedString.Builder.appendMarkdownInline(line: String, colors: FoundryColors) {
    var last = 0
    for (match in markdownInlineRegex.findAll(line)) {
        if (match.range.first > last) append(line.substring(last, match.range.first))
        val code = match.groups[1]
        val bold = match.groups[2]
        if (code != null) {
            withStyle(SpanStyle(color = colors.codeString)) { append("`${code.value}`") }
        } else if (bold != null) {
            withStyle(SpanStyle(color = colors.codeHeading, fontWeight = FontWeight.SemiBold)) {
                append("**${bold.value}**")
            }
        }
        last = match.range.last + 1
    }
    if (last < line.length) append(line.substring(last))
}

private fun highlightMarkdown(content: String, colors: FoundryColors): AnnotatedString {
    val lines = content.split('\n')
    return buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            val trimmed = line.trimStart()
            when {
                markdownHeadingRegex.containsMatchIn(line) ->
                    withStyle(SpanStyle(color = colors.codeHeading, fontWeight = FontWeight.Medium)) {
                        append(line)
                    }
                trimmed.startsWith("<!--") || trimmed.startsWith("[/") ->
                    withStyle(SpanStyle(color = colors.codeComment)) { append(line) }
                markdownListRegex.containsMatchIn(line) ->
                    withStyle(SpanStyle(color = colors.codeKey)) {
                        appendMarkdownInline(line, colors)
                    }
                else -> appendMarkdownInline(line, colors)
            }
            if (index != lines.lastIndex) append('\n')
        }
    }
}

private val tomlSectionRegex = Regex("^\\s*\\[.*]\\s*$")
private val tomlKvRegex = Regex("^(\\s*)([A-Za-z0-9_.\\-\"]+)(\\s*=\\s*)(.*)$")

private fun highlightToml(content: String, colors: FoundryColors): AnnotatedString {
    val lines = content.split('\n')
    return buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            val trimmed = line.trimStart()
            val kv = tomlKvRegex.matchEntire(line)
            when {
                trimmed.startsWith("#") ->
                    withStyle(SpanStyle(color = colors.codeComment)) { append(line) }
                tomlSectionRegex.matches(line) ->
                    withStyle(SpanStyle(color = colors.codeHeading, fontWeight = FontWeight.Medium)) {
                        append(line)
                    }
                kv != null -> {
                    append(kv.groupValues[1])
                    withStyle(SpanStyle(color = colors.codeKey)) { append(kv.groupValues[2]) }
                    append(kv.groupValues[3])
                    withStyle(SpanStyle(color = colors.codeString)) { append(kv.groupValues[4]) }
                }
                else -> append(line)
            }
            if (index != lines.lastIndex) append('\n')
        }
    }
}

private val genericKeyRegex = Regex("^(\\s*)(\"[^\"]+\"|[A-Za-z0-9_\\-]+)(\\s*:\\s*)(.*)$")
private val genericStringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^']*)'")

private fun highlightGeneric(content: String, colors: FoundryColors): AnnotatedString {
    val lines = content.split('\n')
    return buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            val trimmed = line.trimStart()
            val keyMatch = genericKeyRegex.matchEntire(line)
            fun appendWithStrings(text: String) {
                var last = 0
                for (match in genericStringRegex.findAll(text)) {
                    if (match.range.first > last) append(text.substring(last, match.range.first))
                    withStyle(SpanStyle(color = colors.codeString)) { append(match.value) }
                    last = match.range.last + 1
                }
                if (last < text.length) append(text.substring(last))
            }
            when {
                trimmed.startsWith("//") || trimmed.startsWith("#") ->
                    withStyle(SpanStyle(color = colors.codeComment)) { append(line) }
                keyMatch != null -> {
                    append(keyMatch.groupValues[1])
                    withStyle(SpanStyle(color = colors.codeKey)) { append(keyMatch.groupValues[2]) }
                    append(keyMatch.groupValues[3])
                    appendWithStrings(keyMatch.groupValues[4])
                }
                else -> appendWithStrings(line)
            }
            if (index != lines.lastIndex) append('\n')
        }
    }
}

// ── Image viewer ─────────────────────────────────────────────────────────────────────────

@Composable
fun ImagePreviewScreen(
    screen: ViewerScreen.Image,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    BackHandler(onBack = onBack)

    val bytes = screen.bytes
    val bitmap = remember(bytes) {
        bytes?.let { data ->
            runCatching { BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap() }.getOrNull()
        }
    }
    val decoded = bytes != null && bitmap != null
    val meta = buildList {
        add(typeLabel(screen.mimeType, screen.name))
        if (bitmap != null) add("${bitmap.width} × ${bitmap.height}")
        if (screen.sizeBytes > 0) add(formatBytes(screen.sizeBytes))
    }.joinToString(" · ")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.mediaMatte)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoundryIconButton(
                icon = FoundryIcons.ArrowBack,
                contentDescription = "Back to files",
                onClick = onBack,
                tint = colors.mediaInk,
            )
            Text(
                text = screen.name,
                style = type.rowName.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp, color = colors.mediaInk),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            FoundryIconButton(
                icon = if (isFavourite) FoundryIcons.StarFill else FoundryIcons.Star,
                contentDescription = if (isFavourite) "Remove from favourites" else "Add to favourites",
                onClick = onToggleFavourite,
                tint = if (isFavourite) colors.accent else colors.mediaInk,
                background = if (isFavourite) colors.accent.copy(alpha = 0.16f) else null,
            )
            FoundryIconButton(
                icon = FoundryIcons.Download,
                contentDescription = "Download image",
                onClick = onDownload,
                tint = colors.mediaInk,
            )
        }

        // Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when {
                screen.loading -> DarkState(
                    title = "Loading image",
                    body = "Fetching ${screen.name} from your server.",
                    loading = true,
                )
                screen.error != null -> DarkErrorState(
                    title = "Couldn't load this image",
                    body = screen.error + " Check your connection and try again.",
                    retryLabel = "Try again",
                    onRetry = onRetry,
                )
                bytes != null && bitmap == null -> DarkErrorState(
                    title = "Couldn't load this image",
                    body = "The image data could not be decoded on this device. Try downloading it instead.",
                    retryLabel = "Try again",
                    onRetry = onRetry,
                )
                bitmap != null -> Image(
                    bitmap = bitmap,
                    contentDescription = "Preview of ${screen.name}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Bottom metadata bar
        HorizontalDivider(color = colors.mediaRule, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.mediaSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = screen.name,
                    style = type.rowName.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, color = colors.mediaInk),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = meta,
                    style = type.monoMeta.copy(color = colors.mediaInkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.mediaRule, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.mediaRuleStrong, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = FoundryIcons.Image,
                    contentDescription = null,
                    tint = colors.mediaInkSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DarkState(
    title: String,
    body: String,
    loading: Boolean,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            PourSpinner(size = 26.dp, color = colors.accent)
            Spacer(Modifier.height(16.dp))
        }
        Text(
            text = title,
            style = type.stateHeadline.copy(color = colors.mediaInk, fontSize = 27.sp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.mediaInkSecondary),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
    }
}

@Composable
private fun DarkErrorState(
    title: String,
    body: String,
    retryLabel: String,
    onRetry: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.danger.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = FoundryIcons.Error,
                contentDescription = "Error",
                tint = colors.danger,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = type.stateHeadline.copy(color = colors.mediaInk, fontSize = 27.sp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.mediaInkSecondary),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 330.dp),
        )
        Spacer(Modifier.height(18.dp))
        FoundryButton(
            text = retryLabel,
            onClick = onRetry,
            leadingIcon = FoundryIcons.Refresh,
        )
    }
}

// ── Media player ─────────────────────────────────────────────────────────────────────────

private const val RATE_LIMIT_PLAYBACK_RETRY_MS = 2_000L

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun MediaScreen(
    screen: ViewerScreen.Media,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onRefreshMediaUrl: (positionMs: Long, playWhenReady: Boolean) -> Unit,
    onPlaybackReady: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    BackHandler(onBack = onBack)
    var attempt by remember(screen.path) { mutableStateOf(0) }
    val url = screen.url

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.mediaMatte)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Dark Foundry top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoundryIconButton(
                icon = FoundryIcons.ArrowBack,
                contentDescription = "Back to files",
                onClick = onBack,
                tint = colors.mediaInk,
            )
            Text(
                text = screen.name,
                style = type.rowName.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp, color = colors.mediaInk),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, colors.mediaRuleStrong, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (screen.isVideo) "HLS" else "Audio",
                    style = type.monoSmall.copy(color = colors.mediaInkSecondary, letterSpacing = 0.6.sp),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(2.dp))
            FoundryIconButton(
                icon = FoundryIcons.Download,
                contentDescription = "Download media",
                onClick = onDownload,
                tint = colors.mediaInk,
            )
        }

        // Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when {
                screen.loading || (url == null && screen.error == null) -> DarkState(
                    title = "Preparing playback",
                    body = if (screen.isVideo) {
                        "Requesting a signed HLS playlist for ${screen.name}."
                    } else {
                        "Requesting a signed media URL for ${screen.name}."
                    },
                    loading = true,
                )
                screen.error != null || url == null -> DarkErrorState(
                    title = "Couldn't start playback",
                    body = (screen.error ?: "The signed media URL could not be fetched.") +
                        " Check your connection or server, then try again.",
                    retryLabel = "Try again",
                    onRetry = {
                        attempt += 1
                        onRetry()
                    },
                )
                screen.isVideo -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val stageModifier = if (isTablet) {
                            Modifier.widthIn(max = 920.dp).fillMaxWidth().aspectRatio(16f / 9f)
                        } else {
                            Modifier.fillMaxSize()
                        }
                        MediaPlayer(
                            url = url,
                            urlVersion = screen.urlVersion,
                            isVideo = true,
                            attempt = attempt,
                            startPositionMs = screen.resumePositionMs,
                            autoPlay = screen.resumePlayWhenReady,
                            onRefreshUrl = onRefreshMediaUrl,
                            onReady = onPlaybackReady,
                            onRetry = {
                                attempt += 1
                                onRetry()
                            },
                            modifier = stageModifier,
                        )
                    }
                }
                else -> {
                    // Audio: rust glyph plate above the ExoPlayer system transport controls.
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(colors.mediaSurface, RoundedCornerShape(28.dp))
                                    .border(1.dp, colors.mediaRuleStrong, RoundedCornerShape(28.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = FoundryIcons.MusicNote,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(52.dp),
                                )
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = screen.name.substringBeforeLast('.').ifBlank { screen.name },
                                style = type.stateHeadline.copy(color = colors.mediaInk, fontSize = 30.sp),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = buildList {
                                    add(typeLabel(screen.mimeType, screen.name))
                                    if (screen.sizeBytes > 0) add(formatBytes(screen.sizeBytes))
                                }.joinToString(" · "),
                                style = type.monoMeta.copy(color = colors.mediaInkSecondary),
                                textAlign = TextAlign.Center,
                            )
                        }
                        MediaPlayer(
                            url = url,
                            urlVersion = screen.urlVersion,
                            isVideo = false,
                            attempt = attempt,
                            startPositionMs = screen.resumePositionMs,
                            autoPlay = screen.resumePlayWhenReady,
                            onRefreshUrl = onRefreshMediaUrl,
                            onReady = onPlaybackReady,
                            onRetry = {
                                attempt += 1
                                onRetry()
                            },
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .let { if (isTablet) it.widthIn(max = 760.dp).fillMaxWidth().height(140.dp) else it.fillMaxWidth().height(140.dp) },
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun mediaHttpFailureCode(error: Throwable?): Int? {
    var cause: Throwable? = error
    while (cause != null) {
        if (cause is HttpDataSource.InvalidResponseCodeException &&
            (cause.responseCode == 401 || cause.responseCode == 403 || cause.responseCode == 429)
        ) {
            return cause.responseCode
        }
        cause = cause.cause
    }
    return null
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MediaPlayer(
    url: String,
    urlVersion: Int,
    isVideo: Boolean,
    attempt: Int,
    startPositionMs: Long,
    autoPlay: Boolean,
    onRefreshUrl: (positionMs: Long, playWhenReady: Boolean) -> Unit,
    onReady: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var disableAudio by remember(url, urlVersion, attempt) { mutableStateOf(false) }
    var fatalError by remember(url, urlVersion, attempt) { mutableStateOf<String?>(null) }
    var ready by remember(url, urlVersion, attempt) { mutableStateOf(false) }
    val authRefreshAttempted = remember(url, urlVersion, attempt) { mutableStateOf(false) }
    val rateLimitRetryAttempted = remember(url, urlVersion, attempt) { mutableStateOf(false) }
    val currentOnRefreshUrl by rememberUpdatedState(onRefreshUrl)
    val currentOnReady by rememberUpdatedState(onReady)

    val player = remember(url, urlVersion, attempt, disableAudio) {
        ExoPlayer.Builder(context).build().apply {
            if (disableAudio) {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
            }

            val dataSource = DefaultDataSource.Factory(context)
            val item = MediaItem.fromUri(url)
            val source = if (isVideo) {
                HlsMediaSource.Factory(dataSource).createMediaSource(item)
            } else {
                ProgressiveMediaSource.Factory(dataSource).createMediaSource(item)
            }
            setMediaSource(source)

            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    // Only reset the re-sign budget once media is actually playing; HLS can
                    // report READY before a segment request is rejected.
                    if (isPlaying) currentOnReady()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        ready = true
                    }
                }

                override fun onPlayerError(playerError: PlaybackException) {
                    val httpCode = mediaHttpFailureCode(playerError)
                    if (httpCode == 429) {
                        if (!rateLimitRetryAttempted.value) {
                            // HLS playlist/segment routes share the API rate limiter; back off
                            // briefly and request a fresh signed URL instead of hammering.
                            rateLimitRetryAttempted.value = true
                            val positionMs = currentPosition.coerceAtLeast(0L)
                            val shouldPlay = playWhenReady
                            scope.launch {
                                delay(RATE_LIMIT_PLAYBACK_RETRY_MS)
                                currentOnRefreshUrl(positionMs, shouldPlay)
                            }
                        } else {
                            fatalError = "The server is rate limiting requests. Try again in a moment."
                        }
                        return
                    }
                    if (httpCode != null) {
                        if (!authRefreshAttempted.value) {
                            // The media secret may have rotated (web logout, password/2FA
                            // change). Re-sign once automatically and resume where we were.
                            authRefreshAttempted.value = true
                            val positionMs = currentPosition.coerceAtLeast(0L)
                            val shouldPlay = playWhenReady
                            currentOnRefreshUrl(positionMs, shouldPlay)
                        } else {
                            fatalError = "Signed media link was rejected (HTTP $httpCode)."
                        }
                        return
                    }
                    if (isVideo && !disableAudio) {
                        // Some devices (notably the emulator) reject HLS audio
                        // timestamps; retry once with video only.
                        disableAudio = true
                    } else {
                        fatalError = "${playerError.errorCodeName}: ${playerError.message.orEmpty()}"
                    }
                }
            })

            prepare()
            if (startPositionMs > 0L) seekTo(startPositionMs)
            playWhenReady = autoPlay
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    if (fatalError != null) {
        DarkErrorState(
            title = "Couldn't start playback",
            body = fatalError + " Check your connection or server, then try again.",
            retryLabel = "Try again",
            onRetry = onRetry,
        )
        return
    }

    Column(modifier = modifier) {
        if (disableAudio) {
            Text(
                text = "Audio track unavailable on this device — playing video only.",
                style = type.monoSmall.copy(color = colors.mediaInkSecondary),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(android.graphics.Color.parseColor("#0C0B0A"))
                        setBackgroundColor(android.graphics.Color.parseColor("#0C0B0A"))
                        if (isVideo) {
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } else {
                            controllerShowTimeoutMs = 0
                            controllerAutoShow = true
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.player = player
                    if (!isVideo) {
                        view.controllerShowTimeoutMs = 0
                        view.showController()
                    }
                },
                onRelease = { view -> view.player = null },
            )
            if (!ready && isVideo) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PourSpinner(size = 24.dp, color = colors.accent)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Preparing playback",
                        style = type.monoMeta.copy(color = colors.mediaInkSecondary),
                    )
                }
            }
        }
    }
}
