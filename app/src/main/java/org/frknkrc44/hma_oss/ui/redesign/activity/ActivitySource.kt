package org.frknkrc44.hma_oss.ui.redesign.activity

import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.common.OSUtils
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.data.StatusRepository

/** Whether the module service can be asked for logs and statistics. */
enum class ServiceAvailability {
    /** Still waiting for the service after app start. */
    Connecting,
    Down,
    Up,
}

/** Service and package queries used by [ActivityViewModel]; faked in tests. All calls block. */
interface ActivitySource {
    val availability: Flow<ServiceAvailability>

    /** Same check as the legacy logs screen (`serviceVersion > 0`). */
    val isServiceRunning: Boolean

    fun readLogs(): String
    fun clearLogs()
    val logFileLocation: String
    val appName: String

    /** JSON `FilterHolder`, or null when the service is unavailable or too old. */
    fun detailedFilterStats(): String?
    fun clearFilterStats()

    /** Device and module info written at the top of exported logs. */
    fun exportHeader(): String

    /** Whether the installed-package cache is being rebuilt (labels are not available yet). */
    val packagesRefreshing: Flow<Boolean>
    val isRefreshingPackages: Boolean

    /** App label, or [packageName] when it is not installed. */
    fun appLabel(packageName: String): String
}

/** Log list preferences shared with the legacy logs screen. */
interface LogPrefs {
    var minLevel: Int
    var oldestFirst: Boolean
}

object PrefManagerLogPrefs : LogPrefs {
    override var minLevel: Int
        get() = PrefManager.logFilter_level
        set(value) {
            PrefManager.logFilter_level = value
        }
    override var oldestFirst: Boolean
        get() = PrefManager.logFilter_reverseOrder
        set(value) {
            PrefManager.logFilter_reverseOrder = value
        }
}

object ServiceActivitySource : ActivitySource {
    override val availability: Flow<ServiceAvailability>
        get() = StatusRepository.instance.status.map {
            when (it) {
                ServiceStatus.Loading -> ServiceAvailability.Connecting
                ServiceStatus.NotRunning -> ServiceAvailability.Down
                else -> ServiceAvailability.Up
            }
        }

    override val isServiceRunning get() = ServiceClient.serviceVersion > 0
    override fun readLogs(): String = ServiceClient.logs
    override fun clearLogs() = ServiceClient.clearLogs()
    override val logFileLocation: String get() = ServiceClient.logFileLocation
    override val appName: String get() = hmaApp.getString(R.string.app_name)
    override fun detailedFilterStats(): String? = ServiceClient.detailedFilterStats
    override fun clearFilterStats() = ServiceClient.clearFilterStats()

    override fun exportHeader(): String =
        OSUtils.collectOSInfo(hmaApp, ServiceClient.serviceVersionName, ServiceClient.managerWorkMode)

    override val packagesRefreshing: Flow<Boolean> get() = PackageHelper.isRefreshing
    override val isRefreshingPackages: Boolean get() = PackageHelper.refreshing
    override fun appLabel(packageName: String): String = PackageHelper.loadAppLabel(packageName)
}
