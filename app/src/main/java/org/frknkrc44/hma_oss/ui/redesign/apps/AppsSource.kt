package org.frknkrc44.hma_oss.ui.redesign.apps

import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import icu.nullptr.hidemyapplist.util.ConfigUtils
import icu.nullptr.hidemyapplist.util.PackageHelper
import icu.nullptr.hidemyapplist.service.ServiceClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.frknkrc44.hma_oss.data.AppDependencyRepository
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.Dependency
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes
import org.frknkrc44.hma_oss.ui.redesign.picker.PrefManagerAppTypes
import java.util.Locale

/** Data and edits used by the Apps tab; replaced by fakes in tests. */
interface AppsSource {
    val repository: ConfigRepository
    val rows: Flow<List<AppRowUi>>
    val isRefreshing: Flow<Boolean>

    fun refresh()

    /** First install or last update time, or null when unknown. */
    fun timeOf(packageName: String, method: SortMethod): Long?

    fun locale(): Locale

    /** Dependencies of every installed app; may take a while to emit. */
    val dependencies: Flow<Map<String, List<Dependency>>> get() = flowOf(emptyMap())

    /** Detected members of a smart list, or null when the service can't answer; may block (IPC). */
    fun smartListMembers(name: String): Set<String>? = null

    /** Whether [packageName] is a system app; used for packages missing from [rows]. */
    fun isSystem(packageName: String): Boolean = false
}

object DefaultAppsSource : AppsSource {
    override val repository: ConfigRepository get() = ConfigRepository.instance
    // The manager app is not listed unless it is restricted (legacy hideMyself = true): the
    // service never filters what the manager itself sees, so restricting it has no effect.
    override val rows: Flow<List<AppRowUi>>
        get() = AppsRepository.instance.rows.map { rows -> AppsLogic.withoutManagerApp(rows) }
    override val isRefreshing: Flow<Boolean> get() = AppsRepository.instance.isRefreshing

    override fun refresh() {
        AppsRepository.instance.refresh()
    }

    override fun timeOf(packageName: String, method: SortMethod): Long? = runCatching {
        val info = PackageHelper.loadPackageInfo(packageName)
        if (method == SortMethod.BY_UPDATE_TIME) info.lastUpdateTime else info.firstInstallTime
    }.getOrNull()

    override fun locale(): Locale = ConfigUtils.getLocale()

    override val dependencies: Flow<Map<String, List<Dependency>>>
        get() = AppDependencyRepository.instance.allDependencies

    override fun smartListMembers(name: String): Set<String>? {
        if (ServiceClient.serviceVersion <= 0) return null
        return ServiceClient.getPackagesForPreset(name)?.toSet()
    }

    override fun isSystem(packageName: String): Boolean = PackageHelper.isSystem(packageName)
}

/**
 * Persisted list preferences; sort and app types are shared with the legacy lists and the picker.
 *
 * @property filterName stored status chip; read through [AppsFilter.restore] to map removed values.
 */
interface AppsPrefs {
    var types: AppTypes
    var sortMethod: SortMethod
    var reverseOrder: Boolean
    var filterName: String?
    var selectionTipDismissed: Boolean
}

object PrefManagerAppsPrefs : AppsPrefs {
    override var types: AppTypes by PrefManagerAppTypes::types

    override var sortMethod: SortMethod
        get() = PrefManager.appFilter_sortMethod
        set(value) {
            PrefManager.appFilter_sortMethod = value
        }

    override var reverseOrder: Boolean
        get() = PrefManager.appFilter_reverseOrder
        set(value) {
            PrefManager.appFilter_reverseOrder = value
        }

    override var filterName: String?
        get() = PrefManager.appsTab_filter
        set(value) {
            PrefManager.appsTab_filter = value
        }

    override var selectionTipDismissed: Boolean
        get() = PrefManager.appsTab_selectionTipDismissed
        set(value) {
            PrefManager.appsTab_selectionTipDismissed = value
        }
}
