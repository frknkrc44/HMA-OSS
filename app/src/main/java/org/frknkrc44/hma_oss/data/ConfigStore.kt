package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.service.ServiceClient

/**
 * Persistence boundary of [ConfigRepository], so the repository stays free of
 * Android and service dependencies and can be tested on the JVM.
 */
interface ConfigStore {
    /** Returns a deep copy of the current config; the caller owns the instance. */
    fun read(): JsonConfig

    /** Persists [config]; the store must not keep a reference to it. */
    fun write(config: JsonConfig)

    /** Re-fetches the config from its source of truth (the service config file). */
    fun reload()
}

/** Production [ConfigStore] backed by [ConfigManager] and [ServiceClient]. */
object ManagerConfigStore : ConfigStore {
    override fun read(): JsonConfig = ConfigManager.getRawConfig(deepCopy = true)

    // importConfig parses a fresh instance, rewrites configVersion and saves through the service
    override fun write(config: JsonConfig) = ConfigManager.importConfig(config.toString())

    // Also re-runs ConfigManager.init()
    override fun reload() = ServiceClient.reloadConfigFromFile()
}
