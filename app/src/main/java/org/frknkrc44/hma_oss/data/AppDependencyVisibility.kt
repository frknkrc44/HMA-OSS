package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig

/** A dependency of an app and whether the app's setup hides it from the app. */
data class DependencyStatus(
    val dependency: Dependency,
    val hidden: Boolean,
) {
    val packageName: String get() = dependency.packageName
}

/**
 * Whether an app's restriction hides packages the app itself needs, computed with
 * [EffectiveVisibility] (a preview of the service's filtering; the service is not affected).
 */
object AppDependencyVisibility {
    /**
     * Status of every dependency of [caller]; all visible when the app isn't restricted
     * ([appConfig] null).
     *
     * @param presetMembers members of a smart list; only called for smart lists the app applies,
     *   at most once per list
     */
    fun statuses(
        caller: String,
        dependencies: List<Dependency>,
        appConfig: AppConfig?,
        config: JsonConfig,
        presetMembers: (String) -> Set<String>,
        isSystem: (String) -> Boolean,
    ): List<DependencyStatus> {
        if (appConfig == null) return dependencies.map { DependencyStatus(it, hidden = false) }
        val members = LazyPresetMembers(appConfig.applyPresets, presetMembers)
        return dependencies.map { dependency ->
            val entry = EffectiveVisibility.classify(
                caller = caller,
                query = dependency.packageName,
                appConfig = appConfig,
                config = config,
                presetMembers = members,
                isSystem = isSystem,
            )
            DependencyStatus(dependency, entry.hidden)
        }
    }

    /** Dependencies of [caller] that its setup hides from it, in dependency order. */
    fun hiddenDependencies(
        caller: String,
        dependencies: List<Dependency>,
        appConfig: AppConfig?,
        config: JsonConfig,
        presetMembers: (String) -> Set<String>,
        isSystem: (String) -> Boolean,
    ): List<String> = statuses(caller, dependencies, appConfig, config, presetMembers, isSystem)
        .filter { it.hidden }
        .map { it.packageName }

    /**
     * Restricted apps of [config] that hide at least one of their own dependencies → those
     * dependencies. Smart list members are fetched once per list across all apps.
     */
    fun hiddenDependenciesByApp(
        config: JsonConfig,
        dependencies: Map<String, List<Dependency>>,
        presetMembers: (String) -> Set<String>,
        isSystem: (String) -> Boolean,
    ): Map<String, List<String>> {
        val cache = HashMap<String, Set<String>>()
        val cachedMembers: (String) -> Set<String> = { name -> cache.getOrPut(name) { presetMembers(name) } }
        val result = LinkedHashMap<String, List<String>>()
        for ((pkg, appConfig) in config.scope) {
            val needs = dependencies[pkg]
            if (needs.isNullOrEmpty()) continue
            val hidden = hiddenDependencies(pkg, needs, appConfig, config, cachedMembers, isSystem)
            if (hidden.isNotEmpty()) result[pkg] = hidden
        }
        return result
    }

    /** Apps in [dependencies] that need [packageName], sorted by package name. */
    fun usedBy(dependencies: Map<String, List<Dependency>>, packageName: String): List<String> =
        dependencies.filter { (app, needs) -> app != packageName && needs.any { it.packageName == packageName } }
            .keys
            .sorted()

    /** Smart list name → members, fetched on first access and only for [applied] lists. */
    private class LazyPresetMembers(
        private val applied: Set<String>,
        private val fetch: (String) -> Set<String>,
    ) : AbstractMap<String, Set<String>>() {
        private val cache = HashMap<String, Set<String>>()

        override fun get(key: String): Set<String>? =
            if (key in applied) cache.getOrPut(key) { fetch(key) } else null

        override fun containsKey(key: String): Boolean = key in applied

        override val entries: Set<Map.Entry<String, Set<String>>>
            get() = applied.associateWith { get(it).orEmpty() }.entries
    }
}
