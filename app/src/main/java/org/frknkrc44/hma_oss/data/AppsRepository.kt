package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow

/**
 * Data for one row of the Apps tab; screens build sentences and load icons
 * ([PackageHelper.loadAppIcon]) themselves.
 *
 * Restriction fields are empty/false/0 when [restricted] is false.
 *
 * @param listNames applied lists that exist, in applied order
 * @param smartListNames applied smart lists (app presets)
 * @param settingTemplateNames applied shared setting overrides that exist
 * @param settingsPresetNames applied built-in setting overrides
 * @param extraSettingCount per-app setting overrides
 * @param profileOutOfSync linked app whose values differ from the profile body
 */
data class AppRowUi(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val restricted: Boolean,
    val useWhitelist: Boolean,
    val profileName: String?,
    val profileOutOfSync: Boolean,
    val listNames: List<String>,
    val smartListNames: List<String>,
    val settingTemplateNames: List<String>,
    val settingsPresetNames: List<String>,
    val alsoHideCount: Int,
    val alwaysShowCount: Int,
    val extraSettingCount: Int,
)

/** Installed apps joined with their restriction state. */
class AppsRepository(
    private val configRepository: ConfigRepository,
) {
    /** Rows in [PackageHelper.appList] order (the legacy sort); screens may re-sort. */
    val rows: Flow<List<AppRowUi>> = combine(PackageHelper.appList, configRepository.config) { packages, config ->
        buildRows(packages, config, PackageHelper::loadAppLabel, PackageHelper::isSystem)
    }.flowOn(Dispatchers.IO)

    /** Restricted packages that are no longer installed (for the Overview attention card). */
    val uninstalledRestricted: Flow<List<String>> =
        combine(PackageHelper.appList, configRepository.config) { packages, config ->
            val installed = packages.toHashSet()
            config.scope.keys.filter { it !in installed }
        }

    val isRefreshing: Flow<Boolean> get() = PackageHelper.isRefreshing

    /** Reloads installed packages from the service; behaves like [PackageHelper.invalidateCache]. */
    fun refresh(onFinished: ((Throwable?) -> Unit)? = null) = PackageHelper.invalidateCache(onFinished)

    companion object {
        val instance: AppsRepository by lazy { AppsRepository(ConfigRepository.instance) }

        fun buildRows(
            packages: List<String>,
            config: JsonConfig,
            labelOf: (String) -> String,
            isSystem: (String) -> Boolean,
        ): List<AppRowUi> = packages.map { pkg -> buildRow(pkg, config, labelOf(pkg), isSystem(pkg)) }

        fun buildRow(packageName: String, config: JsonConfig, label: String, isSystem: Boolean): AppRowUi {
            val app = config.scope[packageName]
            return AppRowUi(
                packageName = packageName,
                label = label,
                isSystem = isSystem,
                restricted = app != null,
                useWhitelist = app?.useWhitelist ?: false,
                profileName = app?.profile,
                profileOutOfSync = ConfigRepository.outOfSync(config, packageName),
                listNames = app?.applyTemplates?.filter { it in config.templates }.orEmpty(),
                smartListNames = app?.applyPresets?.toList().orEmpty(),
                settingTemplateNames = app?.applySettingTemplates?.filter { it in config.settingsTemplates }.orEmpty(),
                settingsPresetNames = app?.applySettingsPresets?.toList().orEmpty(),
                alsoHideCount = app?.alsoHide?.size ?: 0,
                alwaysShowCount = app?.alwaysShow?.size ?: 0,
                extraSettingCount = app?.extraSettings?.settingsList?.size ?: 0,
            )
        }
    }
}
