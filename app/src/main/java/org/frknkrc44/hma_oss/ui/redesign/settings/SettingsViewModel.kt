package org.frknkrc44.hma_oss.ui.redesign.settings

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.material.color.DynamicColors
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.OSUtils
import icu.nullptr.hidemyapplist.common.PropertyUtils
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import icu.nullptr.hidemyapplist.util.PackageHelper.findEnabledAppComponent
import icu.nullptr.hidemyapplist.util.SuUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.StatusRepository
import kotlin.coroutines.resume

/** Values of the "dataIsolation" sub-page; `*Default` are the system property values. */
data class DataIsolationState(
    val supported: Boolean,
    val appDataIsolation: Boolean,
    val appDataIsolationDefault: Boolean,
    val voldAppDataIsolation: Boolean,
    val voldAppDataIsolationDefault: Boolean,
    val skipSystemAppDataIsolation: Boolean,
    val forceMountData: Boolean,
    val showVoldCategory: Boolean,
)

data class SettingsUiState(
    val language: String,
    val darkTheme: Int,
    val dynamicColorAvailable: Boolean,
    val followSystemAccent: Boolean,
    val themeColor: String,
    val blackDarkTheme: Boolean,
    val systemWallpaper: Boolean,
    val systemWallpaperAlpha: Int,
    val hideIcon: Boolean,
    val launcherIconClass: String?,
    val disableActivityLaunchProtection: Boolean,
    val dataIsolation: DataIsolationState,
    val disabledHooks: Set<String>,
    val hookEntries: List<HookEntry>,
    val loggingLevel: String,
    val maxLogSize: Int,
    val bypassRiskyPackageWarning: Boolean,
    val enableInternet: Boolean,
    val disableUpdate: Boolean,
)

sealed interface SettingsMessage {
    data class Text(@param:StringRes val resId: Int) : SettingsMessage
    data class Error(val error: ConfigError) : SettingsMessage
}

/**
 * State and side effects of the redesigned Settings screen. Every key keeps the storage and
 * side effects of the legacy `SettingsFragment` (PrefManager for local options, ConfigManager
 * for options saved in the service config). Activity recreation is left to the screen.
 */
class SettingsViewModel : ViewModel() {

    private val _state = MutableStateFlow(readState(loadedHooks = emptyList()))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val _busy = MutableStateFlow(false)

    /** A long-running maintenance action is in progress. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = Channel<SettingsMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var loadedHooks: List<JsonConfig.HookItem> = emptyList()

    init {
        val invisible = findEnabledAppComponent(hmaApp) == null
        if (!PrefManager.isLauncherIconInvisible.tryEmit(invisible)) {
            viewModelScope.launch { PrefManager.isLauncherIconInvisible.emit(invisible) }
        }
        reload()
    }

    /** Re-reads every value; the loaded hooks come from the service. */
    fun reload() {
        viewModelScope.launch(Dispatchers.IO) {
            loadedHooks = runCatching {
                ServiceClient.loadedHooks?.map { JsonConfig.HookItem.parse(it) }
            }.getOrNull().orEmpty()
            _state.value = readState(loadedHooks)
        }
    }

    private fun readState(loadedHooks: List<JsonConfig.HookItem>): SettingsUiState {
        val disabled = ConfigManager.disabledHooks.toList()
        return SettingsUiState(
            language = PrefManager.locale,
            darkTheme = PrefManager.darkTheme,
            dynamicColorAvailable = DynamicColors.isDynamicColorAvailable(),
            followSystemAccent = PrefManager.followSystemAccent,
            themeColor = PrefManager.themeColor,
            blackDarkTheme = PrefManager.blackDarkTheme,
            systemWallpaper = PrefManager.systemWallpaper,
            systemWallpaperAlpha = PrefManager.systemWallpaperAlpha,
            hideIcon = findEnabledAppComponent(hmaApp) == null,
            launcherIconClass = findEnabledAppComponent(hmaApp)?.className,
            disableActivityLaunchProtection = ConfigManager.disableActivityLaunchProtection,
            dataIsolation = DataIsolationState(
                supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                appDataIsolation = ConfigManager.altAppDataIsolation,
                appDataIsolationDefault = PropertyUtils.isAppDataIsolationEnabled,
                voldAppDataIsolation = ConfigManager.altVoldAppDataIsolation,
                voldAppDataIsolationDefault = PropertyUtils.isVoldAppDataIsolationEnabled,
                skipSystemAppDataIsolation = ConfigManager.skipSystemAppDataIsolation,
                forceMountData = ConfigManager.forceMountData,
                showVoldCategory = !OSUtils.isSamsung(),
            ),
            disabledHooks = disabled.mapTo(linkedSetOf()) { it.toString() },
            hookEntries = SettingsLogic.hookEntries(disabled, loadedHooks),
            loggingLevel = SettingsLogic.loggingLevelOf(ConfigManager.detailLog, ConfigManager.errorOnlyLog),
            maxLogSize = ConfigManager.maxLogSize,
            bypassRiskyPackageWarning = PrefManager.bypassRiskyPackageWarning,
            enableInternet = PrefManager.enableInternet == Constants.ENABLE_INTERNET_ON,
            disableUpdate = PrefManager.disableUpdate,
        )
    }

    private fun send(message: SettingsMessage) {
        _messages.trySend(message)
    }

    // region Local options (PrefManager)

    fun setLanguage(tag: String) {
        PrefManager.locale = tag
        _state.update { it.copy(language = tag) }
    }

    fun setDarkTheme(mode: Int) {
        PrefManager.darkTheme = mode
        _state.update { it.copy(darkTheme = mode) }
    }

    fun setFollowSystemAccent(value: Boolean) {
        PrefManager.followSystemAccent = value
        _state.update { it.copy(followSystemAccent = value) }
    }

    fun setThemeColor(value: String) {
        PrefManager.themeColor = value
        _state.update { it.copy(themeColor = value) }
    }

    fun setBlackDarkTheme(value: Boolean) {
        PrefManager.blackDarkTheme = value
        _state.update { it.copy(blackDarkTheme = value) }
    }

    fun setSystemWallpaper(value: Boolean) {
        PrefManager.systemWallpaper = value
        _state.update { it.copy(systemWallpaper = value) }
    }

    fun setSystemWallpaperAlpha(value: Int) {
        PrefManager.systemWallpaperAlpha = value
        _state.update { it.copy(systemWallpaperAlpha = value) }
    }

    fun setHideIcon(value: Boolean) {
        PrefManager.hideIcon = value
        _state.update { it.copy(hideIcon = value, launcherIconClass = findEnabledAppComponent(hmaApp)?.className) }
    }

    /** Same component switch as the legacy `AppIconPreference`. */
    fun setLauncherIcon(className: String) {
        val pm = hmaApp.packageManager
        findEnabledAppComponent(hmaApp)?.let {
            pm.setComponentEnabledSetting(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        pm.setComponentEnabledSetting(
            ComponentName(BuildConfig.APPLICATION_ID, className),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        _state.update { it.copy(launcherIconClass = className) }
    }

    fun setBypassRiskyPackageWarning(value: Boolean) {
        PrefManager.bypassRiskyPackageWarning = value
        _state.update { it.copy(bypassRiskyPackageWarning = value) }
    }

    fun setEnableInternet(value: Boolean) {
        PrefManager.setEnableInternet(value)
        _state.update { it.copy(enableInternet = value) }
    }

    fun setDisableUpdate(value: Boolean) {
        PrefManager.disableUpdate = value
        _state.update { it.copy(disableUpdate = value) }
    }

    // endregion

    // region Service config options (ConfigManager)

    // Service options stay writable after a hook crash (see ServiceStatus.acceptsServiceOptions)
    private val isReadOnly get() = !StatusRepository.instance.status.value.acceptsServiceOptions

    /**
     * Applies [write] to the service config on the IO dispatcher and re-reads the state.
     * Refused while the service is read-only.
     */
    private fun writeConfig(rebootMessage: Boolean = false, write: () -> Unit) {
        if (isReadOnly) {
            send(SettingsMessage.Error(ConfigError.ReadOnly))
            _state.value = readState(loadedHooks)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            write()
            ConfigRepository.instance.refresh()
            _state.value = readState(loadedHooks)
            if (rebootMessage) send(SettingsMessage.Text(R.string.settings_need_reboot))
        }
    }

    fun setDisableActivityLaunchProtection(value: Boolean) = writeConfig {
        ConfigManager.disableActivityLaunchProtection = value
    }

    fun setAppDataIsolation(value: Boolean) = writeConfig(rebootMessage = true) {
        ConfigManager.altAppDataIsolation = value
    }

    /** Enabling needs the warning confirmed first (see the screen). */
    fun setVoldAppDataIsolation(value: Boolean) = writeConfig(rebootMessage = true) {
        ConfigManager.altVoldAppDataIsolation = value
    }

    fun setSkipSystemAppDataIsolation(value: Boolean) = writeConfig {
        ConfigManager.skipSystemAppDataIsolation = value
    }

    fun setForceMountData(value: Boolean) = writeConfig {
        ConfigManager.forceMountData = value
    }

    fun setDisabledHooks(values: Set<String>) = writeConfig(rebootMessage = true) {
        ConfigManager.disabledHooks = values.map { JsonConfig.HookItem.parse(it) }
    }

    /** The detail/error-only setters don't save by themselves. */
    fun setLoggingLevel(level: String) = writeConfig {
        val (detail, errorOnly) = SettingsLogic.logFlagsOf(level)
        ConfigManager.detailLog = detail
        ConfigManager.errorOnlyLog = errorOnly
        ConfigManager.saveConfig()
    }

    fun setMaxLogSize(value: Int) = writeConfig {
        ConfigManager.maxLogSize = value
    }

    // endregion

    // region Maintenance

    private fun runBusy(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                _busy.value = false
            }
        }
    }

    fun clearUninstalledAppConfigs() {
        if (isReadOnly) return send(SettingsMessage.Error(ConfigError.ReadOnly))
        runBusy {
            val success = suspendCancellableCoroutine { cont ->
                ConfigManager.clearUninstalledAppConfigs { cont.resume(it) }
            }
            withContext(Dispatchers.IO) { ConfigRepository.instance.refresh() }
            send(
                SettingsMessage.Text(
                    if (success) R.string.settings_v2_clear_uninstalled_done else R.string.settings_v2_installed_apps_unavailable,
                ),
            )
        }
    }

    /** Only while the service runs, like the legacy screen. */
    fun resetToDefaults() {
        if (ServiceClient.serviceVersion == 0) return send(SettingsMessage.Text(R.string.home_xposed_service_off))
        if (isReadOnly) return send(SettingsMessage.Error(ConfigError.ReadOnly))
        runBusy {
            withContext(Dispatchers.IO) {
                ConfigManager.resetConfig()
                ConfigRepository.instance.refresh()
                _state.value = readState(loadedHooks)
            }
            send(SettingsMessage.Text(R.string.settings_v2_reset_done))
        }
    }

    fun forceCleanEnvironment() = runBusy {
        val result = withContext(Dispatchers.IO) { SuUtils.execPrivileged("rm -rf /data/misc/hide_my_applist*") }
        send(
            SettingsMessage.Text(
                if (result) R.string.settings_force_clean_env_toast_successful else R.string.settings_permission_denied,
            ),
        )
    }

    /** Explicit replacement of the legacy long-press on the home status card. */
    fun reloadConfigFromFile() = runBusy {
        withContext(Dispatchers.IO) {
            ConfigRepository.instance.reloadFromService()
            _state.value = readState(loadedHooks)
        }
        StatusRepository.instance.refresh()
        send(SettingsMessage.Text(R.string.settings_v2_reload_config_done))
    }

    // endregion
}
