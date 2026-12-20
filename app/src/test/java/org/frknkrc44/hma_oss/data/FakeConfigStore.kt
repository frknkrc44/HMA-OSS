package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

/** In-memory [ConfigStore] mimicking ConfigManager.importConfig (version rewrite, JSON round trip). */
class FakeConfigStore(initial: JsonConfig = JsonConfig()) : ConfigStore {
    var json: String = initial.toString()
        private set
    var writes = 0
        private set
    var reloads = 0
        private set

    /** Config the "service file" holds; used by [reload]. */
    var serviceFileJson: String? = null

    override fun read(): JsonConfig = JsonConfig.parse(json)

    override fun write(config: JsonConfig) {
        val parsed = JsonConfig.parse(config.toString())
        parsed.configVersion = CommonBuildConfig.CONFIG_VERSION
        json = parsed.toString()
        writes++
    }

    override fun reload() {
        reloads++
        serviceFileJson?.let { json = it }
    }

    /** Simulates a legacy screen writing through ConfigManager. */
    fun externalEdit(edit: (JsonConfig) -> Unit) {
        json = read().also(edit).toString()
    }
}
