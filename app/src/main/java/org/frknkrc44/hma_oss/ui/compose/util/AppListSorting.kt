package org.frknkrc44.hma_oss.ui.compose.util

import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import icu.nullptr.hidemyapplist.util.PackageHelper
import java.text.Collator
import java.util.Locale

/** Sort of an app list; shared with the legacy lists, the Apps tab and the picker through [AppListPrefs]. */
data class AppListSort(val method: SortMethod = SortMethod.BY_LABEL, val reverse: Boolean = false)

object AppListSorting {

    /**
     * Sorts [items] by [sort], like the Apps tab: labels and package names use a [locale] collator,
     * install and update times are newest first (unknown last) before [AppListSort.reverse] is
     * applied, and ties fall back to the package name.
     */
    fun <T> sorted(
        items: List<T>,
        sort: AppListSort,
        locale: Locale,
        packageName: (T) -> String,
        label: (T) -> String,
        timeOf: (packageName: String, method: SortMethod) -> Long?,
    ): List<T> {
        val collator = Collator.getInstance(locale)
        val packageKeys = items.associate { packageName(it) to collator.getCollationKey(packageName(it).lowercase(locale)) }
        val byPackage = Comparator<T> { a, b ->
            packageKeys.getValue(packageName(a)).compareTo(packageKeys.getValue(packageName(b)))
        }
        val base: Comparator<T> = when (sort.method) {
            SortMethod.BY_LABEL -> {
                val labelKeys = items.associate { packageName(it) to collator.getCollationKey(label(it).lowercase(locale)) }
                Comparator<T> { a, b ->
                    labelKeys.getValue(packageName(a)).compareTo(labelKeys.getValue(packageName(b)))
                }.then(byPackage)
            }
            SortMethod.BY_PACKAGE_NAME -> byPackage
            SortMethod.BY_INSTALL_TIME, SortMethod.BY_UPDATE_TIME -> {
                val times = items.associate { packageName(it) to (timeOf(packageName(it), sort.method) ?: Long.MIN_VALUE) }
                compareByDescending<T> { times.getValue(packageName(it)) }.then(byPackage)
            }
        }
        return items.sortedWith(if (sort.reverse) base.reversed() else base)
    }

    /** Whether [query] matches the label or package name, case-insensitively for [locale]. Blank matches all. */
    fun matches(query: String, label: String, packageName: String, locale: Locale): Boolean {
        val needle = query.trim().lowercase(locale)
        return needle.isEmpty() || label.lowercase(locale).contains(needle) ||
            packageName.lowercase(locale).contains(needle)
    }

    /** First install or last update time of an installed package; null when unknown. */
    fun installedPackageTime(packageName: String, method: SortMethod): Long? = runCatching {
        val info = PackageHelper.loadPackageInfo(packageName)
        if (method == SortMethod.BY_UPDATE_TIME) info.lastUpdateTime else info.firstInstallTime
    }.getOrNull()
}

/** App list preferences shared by every app list (system toggle and sort). */
interface AppListPrefs {
    var showSystem: Boolean
    var sort: AppListSort
}

object PrefManagerAppListPrefs : AppListPrefs {
    override var showSystem: Boolean
        get() = PrefManager.appFilter_showSystem
        set(value) {
            PrefManager.appFilter_showSystem = value
        }

    override var sort: AppListSort
        get() = AppListSort(PrefManager.appFilter_sortMethod, PrefManager.appFilter_reverseOrder)
        set(value) {
            PrefManager.appFilter_sortMethod = value.method
            PrefManager.appFilter_reverseOrder = value.reverse
        }
}
