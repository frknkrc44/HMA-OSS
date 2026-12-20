package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_CRASHED
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_LOADING
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_NO_HOOKS
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_UNKNOWN
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

sealed interface ServiceStatus {
    /** Whether config edits must be blocked. */
    val isReadOnly: Boolean

    /**
     * Whether the service accepts changes to its own options (Settings: hooks, logging, data
     * isolation, maintenance). Same as `!isReadOnly` except after a crash, see [HooksFailed].
     */
    val acceptsServiceOptions: Boolean get() = !isReadOnly

    data object Loading : ServiceStatus {
        override val isReadOnly get() = true
    }

    /** The module service is not reachable (module disabled, not installed, or not booted yet). */
    data object NotRunning : ServiceStatus {
        override val isReadOnly get() = true
    }

    /** The service runs but the framework hooks are not installed; [crashed] when they crashed. */
    data class HooksFailed(val crashed: Boolean) : ServiceStatus {
        override val isReadOnly get() = true

        /**
         * The service only refuses writes in no-hooks mode (`HMAService.ensureManagerWorkModeOK`).
         * After a crash the legacy Settings screen stayed writable so users could disable the
         * crashing hook; keep that recovery path.
         */
        override val acceptsServiceOptions get() = crashed
    }

    /** The service uses another config schema version; it would reject our writes. */
    data class ConfigVersionMismatch(val serviceConfigVersion: Int, val appConfigVersion: Int) : ServiceStatus {
        override val isReadOnly get() = true
    }

    /** App and module builds differ; editing works but the user should update. */
    data class VersionNameMismatch(
        val serviceVersionName: String?,
        val appVersionName: String,
        val filterCount: Int,
        val restrictedCount: Int,
    ) : ServiceStatus {
        override val isReadOnly get() = false
    }

    /** @param hooksLoading the service is still installing hooks */
    data class Active(
        val serviceVersion: Int,
        val serviceVersionName: String?,
        val filterCount: Int,
        val restrictedCount: Int,
        val hooksLoading: Boolean,
    ) : ServiceStatus {
        override val isReadOnly get() = false
    }
}

/** Service queries used by [StatusRepository]; faked in tests. */
interface ServiceProbe {
    val serviceVersion: Int
    val managerWorkMode: Int
    val serviceVersionName: String?
    val filterCount: Int

    /** See [ConfigManager.serviceConfigVersion]; read after [loadConfig]. */
    val serviceConfigVersion: Int?

    /** Loads the service config into the app (ConfigManager.init). */
    fun loadConfig()
}

object ServiceClientProbe : ServiceProbe {
    override val serviceVersion get() = ServiceClient.serviceVersion
    override val managerWorkMode get() = ServiceClient.managerWorkMode
    override val serviceVersionName: String? get() = ServiceClient.serviceVersionName
    override val filterCount get() = ServiceClient.filterCount
    override val serviceConfigVersion get() = ConfigManager.serviceConfigVersion
    override fun loadConfig() = hmaApp.loadConfiguration()
}

/**
 * Service state for the status banner and global read-only mode.
 *
 * [refresh] polls like the legacy home screen (up to 10 s) and loads the service config into
 * [ConfigRepository] once the service answers. The production instance starts polling when
 * created.
 */
class StatusRepository(
    private val probe: ServiceProbe,
    private val configRepository: ConfigRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val appVersionName: String = BuildConfig.VERSION_NAME,
    private val appConfigVersion: Int = CommonBuildConfig.CONFIG_VERSION,
) {
    private val rawStatus = MutableStateFlow<ServiceStatus>(ServiceStatus.Loading)
    private val refreshMutex = Mutex()

    /** Current status; restricted counts follow [ConfigRepository.config] live. */
    val status: StateFlow<ServiceStatus> = combine(rawStatus, configRepository.config) { status, config ->
        when (status) {
            is ServiceStatus.Active -> status.copy(restrictedCount = config.scope.size)
            is ServiceStatus.VersionNameMismatch -> status.copy(restrictedCount = config.scope.size)
            else -> status
        }
    }.stateIn(scope, SharingStarted.Eagerly, ServiceStatus.Loading)

    val isReadOnly: StateFlow<Boolean> = status
        .map { it.isReadOnly }
        .stateIn(scope, SharingStarted.Eagerly, true)

    /** Re-checks the service, waiting up to [POLL_ATTEMPTS] × [POLL_INTERVAL_MS] for it. */
    fun refresh(): Job = scope.launch(ioDispatcher) {
        refreshMutex.withLock {
            var version = probe.serviceVersion
            var attempts = 0
            while (version <= 0 && attempts++ < POLL_ATTEMPTS) {
                delay(POLL_INTERVAL_MS)
                version = probe.serviceVersion
            }

            if (version > 0) {
                probe.loadConfig()
                configRepository.refresh()
            }

            rawStatus.value = resolve(
                serviceVersion = version,
                workMode = if (version > 0) probe.managerWorkMode else MANAGER_WORK_MODE_UNKNOWN,
                serviceVersionName = if (version > 0) probe.serviceVersionName else null,
                filterCount = if (version > 0) probe.filterCount else 0,
                serviceConfigVersion = probe.serviceConfigVersion,
                restrictedCount = configRepository.config.value.scope.size,
                appVersionName = appVersionName,
                appConfigVersion = appConfigVersion,
            )
        }
    }

    companion object {
        const val POLL_ATTEMPTS = 100
        const val POLL_INTERVAL_MS = 100L

        val instance: StatusRepository by lazy {
            StatusRepository(ServiceClientProbe, ConfigRepository.instance, hmaApp.globalScope).also { it.refresh() }
        }

        /** Same precedence as the legacy home status card, plus the config version check. */
        fun resolve(
            serviceVersion: Int,
            workMode: Int,
            serviceVersionName: String?,
            filterCount: Int,
            serviceConfigVersion: Int?,
            restrictedCount: Int,
            appVersionName: String,
            appConfigVersion: Int,
        ): ServiceStatus = when {
            serviceVersion <= 0 || workMode == MANAGER_WORK_MODE_UNKNOWN -> ServiceStatus.NotRunning
            workMode == MANAGER_WORK_MODE_CRASHED -> ServiceStatus.HooksFailed(crashed = true)
            workMode == MANAGER_WORK_MODE_NO_HOOKS -> ServiceStatus.HooksFailed(crashed = false)
            serviceConfigVersion != null && serviceConfigVersion != appConfigVersion ->
                ServiceStatus.ConfigVersionMismatch(serviceConfigVersion, appConfigVersion)
            serviceVersionName != appVersionName ->
                ServiceStatus.VersionNameMismatch(serviceVersionName, appVersionName, filterCount, restrictedCount)
            else -> ServiceStatus.Active(
                serviceVersion = serviceVersion,
                serviceVersionName = serviceVersionName,
                filterCount = filterCount,
                restrictedCount = restrictedCount,
                hooksLoading = workMode == MANAGER_WORK_MODE_LOADING,
            )
        }
    }
}
