package org.frknkrc44.hma_oss.ui.redesign.library

import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import org.frknkrc44.hma_oss.ui.compose.util.AppListSort
import org.frknkrc44.hma_oss.ui.compose.util.AppListSorting
import java.util.Locale

/** Search, system toggle and sort of a smart list detail. */
data class SmartListQuery(
    val text: String = "",
    val showSystem: Boolean = false,
    val sort: AppListSort = AppListSort(),
)

/**
 * Visible members of a smart list.
 *
 * @param uninstalled detected packages that are not installed; never hidden by the system toggle
 * @param hiddenSystemCount installed system apps matching the search but hidden by the system toggle
 */
data class SmartListSections(
    val installed: List<SmartMemberRow>,
    val uninstalled: List<SmartMemberRow>,
    val hiddenSystemCount: Int,
) {
    val isEmpty: Boolean get() = installed.isEmpty() && uninstalled.isEmpty()
}

object SmartListFilter {

    /**
     * Splits [rows] into installed and uninstalled members matching [query]'s search (label or
     * package, case-insensitive for [locale]), each sorted by [SmartListQuery.sort]. Installed
     * system apps are only shown with [SmartListQuery.showSystem].
     */
    fun sections(
        rows: List<SmartMemberRow>,
        query: SmartListQuery,
        locale: Locale,
        timeOf: (packageName: String, method: SortMethod) -> Long?,
    ): SmartListSections {
        val matching = rows.filter { AppListSorting.matches(query.text, it.member.label, it.member.packageName, locale) }
        val (installed, uninstalled) = matching.partition { it.member.installed }
        val shown = installed.filter { query.showSystem || !it.member.isSystem }
        return SmartListSections(
            installed = sort(shown, query.sort, locale, timeOf),
            uninstalled = sort(uninstalled, query.sort, locale) { _, _ -> null },
            hiddenSystemCount = installed.size - shown.size,
        )
    }

    private fun sort(
        rows: List<SmartMemberRow>,
        sort: AppListSort,
        locale: Locale,
        timeOf: (String, SortMethod) -> Long?,
    ): List<SmartMemberRow> = AppListSorting.sorted(rows, sort, locale, { it.member.packageName }, { it.member.label }, timeOf)
}
