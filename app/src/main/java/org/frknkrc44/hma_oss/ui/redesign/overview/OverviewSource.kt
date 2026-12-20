package org.frknkrc44.hma_oss.ui.redesign.overview

import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.Utils.conflictedModules
import icu.nullptr.hidemyapplist.data.UpdateInfo
import icu.nullptr.hidemyapplist.data.fetchLatestUpdate
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.BulkChange
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.data.StatusRepository
import icu.nullptr.hidemyapplist.ui.util.isTestBuild as appIsTestBuild

/** Conflicting HMA/HMAL builds and their migration; used by Overview and Fix issues. Plain functions block. */
interface ConflictingModuleSource {
    /** Installed HMA/HMAL builds (`Utils.conflictedModules` the service can see). */
    fun installedConflictingModules(): List<ConflictingModule>

    /** `ServiceClient.migrateData`: copies HMA/HMAL data; false on failure. */
    fun migrateData(packageName: String): Boolean
}

/** Data and service calls used by [OverviewViewModel]; faked in tests. Plain functions block. */
interface OverviewSource : ConflictingModuleSource {
    val status: StateFlow<ServiceStatus>
    val config: StateFlow<JsonConfig>

    /** Restricted packages that are not installed; null while the installed-package list is unknown. */
    val uninstalledRestricted: Flow<List<String>?>

    /** Whether installed-package labels are being reloaded. */
    val packagesRefreshing: Flow<Boolean>

    /** Latest release info once [checkForUpdate] succeeded. */
    val latestUpdate: StateFlow<UpdateInfo?>

    /** Re-checks the service and reloads its config (like the legacy home screen on start). */
    fun refreshStatus()

    /** JSON `FilterHolder`, or null when unavailable. */
    fun detailedFilterStats(): String?

    /** App label, or [packageName] when it is not installed. */
    fun appLabel(packageName: String): String

    fun unrestrict(packageNames: Collection<String>): EditResult<BulkChange>

    /** Fetches the latest release unless it is already known in this process. */
    fun checkForUpdate()

}

/** Preferences and build facts used by the startup dialogs; faked in tests. */
interface OverviewPrefs {
    var enableInternet: Int
    val disableUpdate: Boolean

    /** Process-wide flag: the update dialog was dismissed (see `MyApp.updateDialogSkipped`). */
    var updateDialogSkipped: Boolean
    val isTestBuild: Boolean
    val appVersionName: String
}

object AppOverviewPrefs : OverviewPrefs {
    override var enableInternet: Int
        get() = PrefManager.enableInternet
        set(value) {
            PrefManager.enableInternet = value
        }
    override val disableUpdate: Boolean get() = PrefManager.disableUpdate
    override var updateDialogSkipped: Boolean
        get() = hmaApp.updateDialogSkipped
        set(value) {
            hmaApp.updateDialogSkipped = value
        }
    override val isTestBuild: Boolean get() = appIsTestBuild
    override val appVersionName: String get() = BuildConfig.VERSION_NAME
}

object ServiceOverviewSource : OverviewSource {
    override val status: StateFlow<ServiceStatus> get() = StatusRepository.instance.status
    override val config: StateFlow<JsonConfig> get() = ConfigRepository.instance.config

    override val uninstalledRestricted: Flow<List<String>?> = combine(
        AppsRepository.instance.uninstalledRestricted,
        PackageHelper.appList,
        PackageHelper.isRefreshing,
    ) { uninstalled, installed, refreshing ->
        // An empty list means the service could not list packages, not that everything was removed
        if (refreshing || installed.isEmpty()) null else uninstalled
    }

    override val packagesRefreshing: Flow<Boolean> get() = PackageHelper.isRefreshing

    private val update = MutableStateFlow<UpdateInfo?>(null)
    override val latestUpdate: StateFlow<UpdateInfo?> = update.asStateFlow()

    override fun refreshStatus() {
        StatusRepository.instance.refresh()
    }

    override fun detailedFilterStats(): String? = ServiceClient.detailedFilterStats

    override fun appLabel(packageName: String): String = PackageHelper.loadAppLabel(packageName)

    override fun installedConflictingModules(): List<ConflictingModule> {
        if (ServiceClient.serviceVersion <= 0) return emptyList()
        return conflictedModules.mapNotNull { pkg ->
            val appInfo = ServiceClient.getPackageInfo(pkg, 0)?.applicationInfo ?: return@mapNotNull null
            ConflictingModule(pkg, hmaApp.packageManager.getApplicationLabel(appInfo).toString())
        }
    }

    override fun unrestrict(packageNames: Collection<String>) = ConfigRepository.instance.unrestrict(packageNames)

    override fun checkForUpdate() {
        // Like the legacy home screen, a failed fetch is retried the next time Overview starts
        if (update.value != null) return
        fetchLatestUpdate { info -> update.value = info }
    }

    override fun migrateData(packageName: String): Boolean = ServiceClient.migrateData(packageName)
}
