package com.sonicstarsolutions.rustyfiles.app.ui.browse

import android.content.Context
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SortDirection
import com.sonicstarsolutions.rustyfiles.shared.domain.SortField

/** Device-local listing choices. Kept across disconnect: they describe the UI, not server data. */
interface BrowsePreferences {
    var sort: FileSort
    var gridView: Boolean
}

class SharedPreferencesBrowsePreferences(context: Context) : BrowsePreferences {
    private val prefs = context.getSharedPreferences("browse_prefs", Context.MODE_PRIVATE)

    override var sort: FileSort
        get() = decodeSort(prefs.getString("sort_field", null), prefs.getString("sort_order", null))
        set(value) = prefs.edit()
            .putString("sort_field", value.field.name)
            .putString("sort_order", value.order.name)
            .apply()

    override var gridView: Boolean
        get() = prefs.getBoolean("grid_view", false)
        set(value) = prefs.edit().putBoolean("grid_view", value).apply()
}

/** Unknown or missing stored values fall back to the default order. */
internal fun decodeSort(field: String?, order: String?): FileSort {
    val default = FileSort()
    return FileSort(
        field = SortField.entries.firstOrNull { it.name == field } ?: default.field,
        order = SortDirection.entries.firstOrNull { it.name == order } ?: default.order,
    )
}

/** Choosing the current field reverses it; a new field starts in its natural direction. */
internal fun nextSort(current: FileSort, field: SortField): FileSort = when {
    current.field != field -> FileSort(
        field,
        if (field == SortField.SIZE || field == SortField.MODIFIED) {
            SortDirection.DESCENDING
        } else {
            SortDirection.ASCENDING
        },
    )
    current.order == SortDirection.ASCENDING -> current.copy(order = SortDirection.DESCENDING)
    else -> current.copy(order = SortDirection.ASCENDING)
}

internal fun sortFieldLabel(field: SortField): String = when (field) {
    SortField.NAME -> "Name"
    SortField.SIZE -> "Size"
    SortField.MODIFIED -> "Modified"
    SortField.TYPE -> "Type"
}

internal fun sortDirectionLabel(sort: FileSort): String {
    val ascending = sort.order == SortDirection.ASCENDING
    return when (sort.field) {
        SortField.NAME, SortField.TYPE -> if (ascending) "A to Z" else "Z to A"
        SortField.SIZE -> if (ascending) "Smallest first" else "Largest first"
        SortField.MODIFIED -> if (ascending) "Oldest first" else "Newest first"
    }
}
