package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBottomSheet
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SortField

@Composable
internal fun ListingBar(
    sort: FileSort,
    gridView: Boolean,
    onOpenSort: () -> Unit,
    onToggleGrid: () -> Unit,
    /** Name of the tag filter, or `null` when there are no tags. */
    tagLabel: String?,
    onOpenTags: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = "Change sort order", onClick = onOpenSort)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FoundryIcons.SwapVert, null, tint = colors.inkSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${sortFieldLabel(sort.field)} · ${sortDirectionLabel(sort)}",
                style = FoundryTheme.type.monoMeta.copy(color = colors.inkSecondary),
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        if (tagLabel != null) {
            Text(
                text = tagLabel,
                style = FoundryTheme.type.monoMeta.copy(color = colors.inkSecondary),
                maxLines = 1,
                modifier = Modifier
                    .clickable(role = Role.Button, onClickLabel = "Filter by tag", onClick = onOpenTags)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
            )
        }
        FoundryIconButton(
            icon = if (gridView) FoundryIcons.ViewList else FoundryIcons.GridView,
            contentDescription = if (gridView) "Show as list" else "Show as grid",
            onClick = onToggleGrid,
            tint = colors.inkSecondary,
        )
    }
}

@Composable
internal fun SortSheet(current: FileSort, onSelect: (FileSort) -> Unit, onDismiss: () -> Unit) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    FoundryBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = "Sort by",
            style = type.sheetTitle.copy(color = colors.ink),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        SortField.entries.forEach { field ->
            val active = field == current.field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.RadioButton) { onSelect(nextSort(current, field)) }
                    .semantics { selected = active }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = sortFieldLabel(field),
                    style = type.sheetAction.copy(color = if (active) colors.accent else colors.ink),
                    modifier = Modifier.weight(1f),
                )
                if (active) {
                    Text(
                        text = sortDirectionLabel(current),
                        style = type.monoMeta.copy(color = colors.accent),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ContentSearchToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Search inside files",
            style = FoundryTheme.type.body.copy(color = colors.ink),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = colors.onAccent),
        )
    }
}
