package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.fabCutShape
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.Breadcrumb

@Composable
internal fun Breadcrumbs(
    crumbs: List<Breadcrumb>,
    currentPath: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val scroll = rememberScrollState()
    LaunchedEffect(currentPath) { scroll.animateScrollTo(scroll.maxValue) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scroll),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, crumb ->
            val isCurrent = index == crumbs.lastIndex
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isCurrent, role = Role.Button) { onOpen(crumb.path) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = crumb.name.uppercase(),
                    style = type.monoLabel.copy(
                        color = if (isCurrent) colors.accent else colors.inkSecondary,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.9.sp,
                    ),
                    maxLines = 1,
                )
            }
            if (!isCurrent) {
                Text(
                    text = "/",
                    style = type.monoMeta.copy(color = colors.inkTertiary),
                    modifier = Modifier.padding(horizontal = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun UploadFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = FoundryTheme.colors
    val density = androidx.compose.ui.platform.LocalDensity.current
    val shape = remember(density) {
        with(density) { fabCutShape(radiusPx = 15.dp.toPx(), cutPx = 13.dp.toPx()) }
    }
    Row(
        modifier = modifier
            .height(56.dp)
            .shadow(elevation = 12.dp, shape = shape, clip = false)
            .clip(shape)
            .background(colors.accent, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = FoundryIcons.Upload,
            contentDescription = null,
            tint = colors.onAccent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = "Upload",
            style = FoundryTheme.type.button.copy(color = colors.onAccent),
            maxLines = 1,
        )
    }
}
