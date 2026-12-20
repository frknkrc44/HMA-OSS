package org.frknkrc44.hma_oss.ui.redesign.picker

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import org.frknkrc44.hma_oss.data.AppRowUi
import java.util.Locale

/** "Status" chip group of the app picker (single choice); app types are a separate group ([AppTypes]). */
enum class AppPickerFilter { ALL, SELECTED }

/**
 * Immutable state of the app picker. Every operation returns a new instance, so the logic is
 * independent of Compose and can be unit-tested.
 *
 * Packages in [initialSelection] that are not installed or not shown (excluded packages) stay in
 * [selection] unless the user removes them, so confirming never drops entries silently.
 *
 * @param types shown app types, shared with the Apps tab.
 * @param touched packages the user toggled in this session; they stay visible even when the
 * type filter would hide them, so rows never vanish under the user's finger.
 * @param selectedSnapshot selection when [AppPickerFilter.SELECTED] was chosen; deselecting a row
 * in that filter keeps it visible until the filter changes.
 */
data class AppPickerState(
    val initialSelection: Set<String>,
    val selection: Set<String> = initialSelection,
    val query: String = "",
    val filter: AppPickerFilter = AppPickerFilter.ALL,
    val types: AppTypes = AppTypes.DEFAULT,
    val touched: Set<String> = emptySet(),
    val selectedSnapshot: Set<String> = emptySet(),
) {
    val isDirty: Boolean get() = selection != initialSelection

    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || filter != AppPickerFilter.ALL || !types.isDefault

    fun withQuery(query: String) = copy(query = query)

    fun withFilter(filter: AppPickerFilter) = copy(
        filter = filter,
        selectedSnapshot = if (filter == AppPickerFilter.SELECTED) selection else emptySet(),
    )

    fun withTypes(types: AppTypes) = copy(types = types)

    /** "Clear filters": no search, all apps, user apps only. */
    fun clearFilters() = withQuery("").withFilter(AppPickerFilter.ALL).withTypes(AppTypes.DEFAULT)

    /**
     * Toggles [packageName]. A [disabled] package cannot be selected, but can still be deselected
     * so that incompatible entries can be removed.
     */
    fun toggle(packageName: String, disabled: Boolean = false): AppPickerState = when {
        packageName in selection -> copy(selection = selection - packageName, touched = touched + packageName)
        disabled -> this
        else -> copy(selection = selection + packageName, touched = touched + packageName)
    }

    /** Selects every row in [visible] that is not disabled. */
    fun selectAll(visible: List<AppRowUi>, isDisabled: (AppRowUi) -> Boolean): AppPickerState {
        val added = visible.filterNot(isDisabled).map { it.packageName }
        return copy(selection = selection + added, touched = touched + added)
    }

    /** Deselects every row in [visible]; selected packages that are not shown are kept. */
    fun deselectAll(visible: List<AppRowUi>): AppPickerState {
        val removed = visible.map { it.packageName }
        return copy(selection = selection - removed.toSet(), touched = touched + removed)
    }

    /**
     * Rows of [ordered] that match the current search and filters, keeping the given order.
     *
     * - Search matches the label or the package name, case-insensitively for [locale].
     * - Apps of a type that is off ([types]) are hidden, even when restricted, unless initially
     *   selected, currently selected or toggled in this session.
     */
    fun visibleRows(ordered: List<AppRowUi>, locale: Locale, excluded: Set<String> = emptySet()): List<AppRowUi> {
        val needle = query.trim().lowercase(locale)
        return ordered.filter { row ->
            val pkg = row.packageName
            pkg !in excluded &&
                (filter == AppPickerFilter.ALL || pkg in selection || pkg in selectedSnapshot) &&
                (types.includes(row.isSystem) || pkg in initialSelection || pkg in selection || pkg in touched) &&
                (needle.isEmpty() || row.label.lowercase(locale).contains(needle) ||
                    pkg.lowercase(locale).contains(needle))
        }
    }

    companion object {
        /**
         * Orders [rows]: packages in [pinned] (the selection when the order is computed) first,
         * then by [comparator] on the package name. The picker recomputes this only when the rows
         * or the sort change, so toggling rows never reorders the list.
         */
        fun order(rows: List<AppRowUi>, pinned: Set<String>, comparator: Comparator<String>): List<AppRowUi> {
            val byPackage = compareBy<AppRowUi> { it.packageName !in pinned }
                .then { a, b -> comparator.compare(a.packageName, b.packageName) }
            return rows.sortedWith(byPackage)
        }

        val Saver: Saver<AppPickerState, Any> = listSaver(
            save = {
                listOf(
                    ArrayList(it.initialSelection),
                    ArrayList(it.selection),
                    it.query,
                    it.filter.name,
                    it.types.user,
                    it.types.system,
                    ArrayList(it.touched),
                    ArrayList(it.selectedSnapshot),
                )
            },
            restore = {
                @Suppress("UNCHECKED_CAST")
                AppPickerState(
                    initialSelection = (it[0] as List<String>).toSet(),
                    selection = (it[1] as List<String>).toSet(),
                    query = it[2] as String,
                    filter = AppPickerFilter.valueOf(it[3] as String),
                    types = AppTypes.of(user = it[4] as Boolean, system = it[5] as Boolean),
                    touched = (it[6] as List<String>).toSet(),
                    selectedSnapshot = (it[7] as List<String>).toSet(),
                )
            },
        )
    }
}
