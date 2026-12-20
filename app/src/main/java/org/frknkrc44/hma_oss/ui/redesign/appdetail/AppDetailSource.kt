package org.frknkrc44.hma_oss.ui.redesign.appdetail

import android.util.Log
import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.FilterHolder
import icu.nullptr.hidemyapplist.common.OSUtils
import icu.nullptr.hidemyapplist.common.SettingsPresets
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.frknkrc44.hma_oss.data.AppDependencyRepository
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.Dependency

/**
 * Device and global settings that change what the App detail screen shows.
 *
 * @param samsung hides the vold app data isolation exclusion (legacy rule)
 * @param altVoldIsolation the exclusion only works with the alternative vold isolation
 * @param activityLaunchProtectionGlobal global state shown next to the per-app inversion
 * @param bypassRiskyWarning `PrefManager.bypassRiskyPackageWarning`
 * @param riskyPackages packages that get the risky warning
 * @param zygotePermissions GID name → value (`Constants.GID_PAIRS`)
 */
data class DetailEnvironment(
    val samsung: Boolean = false,
    val altVoldIsolation: Boolean = false,
    val activityLaunchProtectionGlobal: Boolean = true,
    val bypassRiskyWarning: Boolean = false,
    val riskyPackages: Set<String> = emptySet(),
    val zygotePermissions: Map<String, Int> = emptyMap(),
)

/** Data and side effects used by the App detail screen; replaced by fakes in tests. */
interface AppDetailSource {
    val repository: ConfigRepository

    /** Installed packages; the first emission arrives once the package list is loaded. */
    val installedPackages: Flow<List<String>>

    fun environment(): DetailEnvironment

    /** All smart list (app preset) names. */
    fun smartListNames(): List<String>

    /** All built-in setting override (settings preset) names. */
    fun settingsPresetNames(): List<String>

    // The functions below may block (IPC or waiting for the package cache).

    fun label(packageName: String): String

    fun isSystem(packageName: String): Boolean

    /** Detected members of a smart list, or null when the service can't answer. */
    fun smartListMembers(name: String): Set<String>?

    /** Queries filtered for [packageName] since boot, or null when unavailable. */
    fun filterCount(packageName: String): Int?

    fun userIds(packageName: String): Set<Int>

    /** Starts the app's main activity as [userId], force-stopping it first; false on failure. */
    fun launch(packageName: String, userId: Int, forceStop: Boolean): Boolean

    /** Detected dependencies of one app; fast compared to [allDependencies]. */
    suspend fun dependenciesOf(packageName: String): List<Dependency> = emptyList()

    /** Dependencies of every installed app; emits again when the installed apps change. */
    val allDependencies: Flow<Map<String, List<Dependency>>> get() = flowOf(emptyMap())
}

object DefaultAppDetailSource : AppDetailSource {
    private const val TAG = "AppDetail"

    override val repository: ConfigRepository get() = ConfigRepository.instance

    override val installedPackages: Flow<List<String>> get() = PackageHelper.appList

    override fun environment() = DetailEnvironment(
        samsung = OSUtils.isSamsung(),
        altVoldIsolation = ConfigManager.altVoldAppDataIsolation,
        activityLaunchProtectionGlobal = !ConfigManager.disableActivityLaunchProtection,
        bypassRiskyWarning = PrefManager.bypassRiskyPackageWarning,
        riskyPackages = Constants.riskyPackages.toSet(),
        zygotePermissions = Constants.GID_PAIRS,
    )

    override fun smartListNames(): List<String> = AppPresets.instance.presetNames.toList()

    override fun settingsPresetNames(): List<String> = SettingsPresets.instance.presetNames.toList()

    override fun label(packageName: String): String = PackageHelper.loadAppLabel(packageName)

    override fun isSystem(packageName: String): Boolean = PackageHelper.isSystem(packageName)

    override fun smartListMembers(name: String): Set<String>? {
        if (ServiceClient.serviceVersion <= 0) return null
        return ServiceClient.getPackagesForPreset(name)?.toSet()
    }

    override fun filterCount(packageName: String): Int? {
        val json = runCatching { ServiceClient.detailedFilterStats }.getOrNull() ?: return null
        val holder = runCatching { FilterHolder.parse(json) }.getOrNull() ?: return null
        return holder.filterCounts[packageName]?.totalCount ?: 0
    }

    override fun userIds(packageName: String): Set<Int> = PackageHelper.loadUserIds(packageName)

    // Same calls as the legacy app settings screen
    override fun launch(packageName: String, userId: Int, forceStop: Boolean): Boolean {
        if (forceStop) ServiceClient.forceStop(packageName, userId)
        return try {
            ServiceClient.startMainActivityAsUser(packageName, userId)
            true
        } catch (e: Throwable) {
            ServiceClient.log(Log.ERROR, TAG, e.stackTraceToString())
            false
        }
    }

    override suspend fun dependenciesOf(packageName: String): List<Dependency> =
        AppDependencyRepository.instance.dependenciesOf(packageName)

    override val allDependencies: Flow<Map<String, List<Dependency>>>
        get() = AppDependencyRepository.instance.allDependencies
}
