package com.sonicstarsolutions.rustyfiles.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.formatBytes

/** Disk the server stores files on. [freeBytes] is null when the server cannot tell. */
data class StorageUsage(val totalBytes: Long, val freeBytes: Long?) {
    val usedFraction: Float?
        get() = freeBytes?.let { ((totalBytes - it).toDouble() / totalBytes).toFloat() }
}

internal fun storageUsage(totalBytes: Long?, freeBytes: Long?): StorageUsage? {
    if (totalBytes == null || totalBytes <= 0) return null
    return StorageUsage(totalBytes, freeBytes?.coerceIn(0, totalBytes))
}

@Composable
internal fun StorageMeter(usage: StorageUsage, modifier: Modifier = Modifier) {
    val colors = FoundryTheme.colors
    val free = usage.freeBytes
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            text = if (free == null) {
                "Server disk · ${formatBytes(usage.totalBytes)} total"
            } else {
                "Server disk · ${formatBytes(free)} free of ${formatBytes(usage.totalBytes)}"
            },
            style = FoundryTheme.type.monoMeta.copy(color = colors.inkSecondary),
        )
        usage.usedFraction?.let { used ->
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.surfaceSunken)
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(used, 0f..1f) },
            ) {
                Box(Modifier.fillMaxWidth(used).fillMaxHeight().background(colors.accent))
            }
        }
    }
}
