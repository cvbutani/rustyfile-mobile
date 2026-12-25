package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBottomSheet
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CommentDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TagDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.annotations.AnnotationsUiState
import java.text.DateFormat
import java.util.Date

private val TAG_COLORS = listOf(
    "#d9480f", "#e8a317", "#2b8a3e", "#0c8599", "#1c7ed6", "#7048e8", "#c2255c", "#868e96",
)

private fun tagColor(hex: String): Color =
    hex.removePrefix("#").toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: Color.Gray

/** The tags and comments of the item named by `state.path`. */
@Composable
internal fun DetailsSheet(
    state: AnnotationsUiState,
    onSetTagged: (Long, Boolean) -> Unit,
    onCreateTag: (String, String) -> Unit,
    onAddComment: (String) -> Unit,
    onEditComment: (Long, String) -> Unit,
    onDeleteComment: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val path = state.path ?: return
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(path.trimEnd('/').substringAfterLast('/'), style = type.sheetTitle.copy(color = colors.ink))
            state.error?.let { Text(it, style = type.body.copy(color = colors.danger)) }
            if (!state.unsupported) {
                TagSection(state, path, onSetTagged, onCreateTag)
                CommentSection(state, onAddComment, onEditComment, onDeleteComment)
            }
        }
    }
}

@Composable
internal fun TagDot(tag: TagDto, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp).background(tagColor(tag.color), CircleShape))
}

@Composable
private fun TagSection(
    state: AnnotationsUiState,
    path: String,
    onSetTagged: (Long, Boolean) -> Unit,
    onCreateTag: (String, String) -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val applied = state.tagIdsOf(path)
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(TAG_COLORS.first()) }

    Text("Tags", style = type.sheetAction.copy(color = colors.inkSecondary))
    state.tags.forEach { tag ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = tag.id in applied,
                    enabled = !state.busy,
                    role = Role.Checkbox,
                    onValueChange = { onSetTagged(tag.id, it) },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Checkbox(checked = tag.id in applied, onCheckedChange = null)
            TagDot(tag)
            Text(tag.name, style = type.body.copy(color = colors.ink))
        }
    }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(50) },
        label = { Text("New tag") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        TAG_COLORS.forEach { value ->
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable(role = Role.RadioButton) { color = value }
                    .semantics { contentDescription = "Tag color $value" }
                    .border(2.dp, if (color == value) colors.ink else Color.Transparent, CircleShape)
                    .padding(5.dp)
                    .background(tagColor(value), CircleShape),
            )
        }
    }
    TextButton(
        enabled = !state.busy && name.isNotBlank(),
        onClick = {
            onCreateTag(name, color)
            name = ""
        },
    ) { Text("Add tag") }
}

@Composable
private fun CommentSection(
    state: AnnotationsUiState,
    onAdd: (String) -> Unit,
    onEdit: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<CommentDto?>(null) }

    Text("Comments", style = type.sheetAction.copy(color = colors.inkSecondary))
    val comments = state.comments
    if (comments == null) {
        if (state.error == null) Text("Loading…", style = type.body.copy(color = colors.inkSecondary))
    } else {
        comments.forEach { comment ->
            val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(comment.createdAt * 1000))
            val edited = if (comment.updatedAt != null) " · edited" else ""
            Column {
                Text("${comment.username} · $date$edited", style = type.monoMeta.copy(color = colors.inkSecondary))
                Text(comment.body, style = type.body.copy(color = colors.ink))
                Row {
                    if (comment.canEdit) {
                        TextButton(onClick = {
                            editing = comment
                            draft = comment.body
                        }) { Text("Edit") }
                    }
                    if (comment.canDelete) {
                        TextButton(enabled = !state.busy, onClick = { onDelete(comment.id) }) {
                            Text("Delete", color = colors.danger)
                        }
                    }
                }
            }
        }
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it.take(4000) },
        label = { Text(if (editing == null) "Add a comment" else "Edit comment") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
    )
    Row {
        TextButton(
            enabled = !state.busy && draft.isNotBlank(),
            onClick = {
                editing?.let { onEdit(it.id, draft) } ?: onAdd(draft)
                editing = null
                draft = ""
            },
        ) { Text(if (editing == null) "Comment" else "Save") }
        if (editing != null) {
            TextButton(onClick = {
                editing = null
                draft = ""
            }) { Text("Cancel") }
        }
    }
}

/** Picks the tag the listing is limited to. */
@Composable
internal fun TagFilterSheet(state: AnnotationsUiState, onSelect: (Long?) -> Unit, onDismiss: () -> Unit) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = "Show items tagged",
                style = type.sheetTitle.copy(color = colors.ink),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            (listOf<TagDto?>(null) + state.tags).forEach { tag ->
                val active = tag?.id == state.filter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.RadioButton) { onSelect(tag?.id) }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    tag?.let { TagDot(it) }
                    Text(
                        text = tag?.name ?: "Any tag",
                        style = type.sheetAction.copy(color = if (active) colors.accent else colors.ink),
                    )
                }
            }
        }
    }
}
