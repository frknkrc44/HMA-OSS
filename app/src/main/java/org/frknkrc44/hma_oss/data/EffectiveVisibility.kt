package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

/**
 * Preview of which packages an app can see, mirroring the precedence of
 * `HMAService.shouldHide` / `shouldHideInt` in the zygote module. For the Preview screen only;
 * the service remains the source of truth and is not affected by this code.
 *
 * Precedence for a query package, first match wins:
 * 1. caller is the manager app → visible ([Reason.ManagerApp])
 * 2. caller or query in [Constants.packagesShouldNotHide] → visible ([Reason.Protected])
 * 3. query == caller → visible ([Reason.Self])
 * 4. query in `extraAppList` → hidden in hide mode / visible in show-only mode ([Reason.Extra])
 * 5. query in `extraOppositeAppList` → hidden in show-only mode / visible in hide mode ([Reason.Extra])
 * 6. first applied list containing the query → hidden in hide mode, visible in show-only mode
 *    ([Reason.List]); hide is skipped when the caller is a risky Google package and the query
 *    connects to GMS ([Reason.GmsConnection])
 * 7. query not in `ignoredPackagesForPresets` and in an applied smart list → hidden in both
 *    modes ([Reason.SmartList]), with the same GMS exception
 * 8. show-only mode with `excludeSystemApps` and a system query → visible ([Reason.SystemApp])
 * 9. otherwise hidden in show-only mode, visible in hide mode ([Reason.ModeDefault])
 *
 * Differences to the service, by design:
 * - Smart list membership, system app flags and the GMS connection cache live in the service;
 *   callers provide them ([presetMembers] e.g. via `ServiceClient.getPackagesForPreset`,
 *   [isSystem], [hasGmsConnection], which defaults to "no connection").
 * - Lists that no longer exist are skipped, like in the service.
 */
object EffectiveVisibility {
    sealed interface Reason {
        data object ManagerApp : Reason
        data object Protected : Reason
        data object Self : Reason

        /** "Also hide" when hidden, "Always show" when visible. */
        data object Extra : Reason

        data class List(val name: String) : Reason
        data class SmartList(val name: String) : Reason

        /** A list or smart list would hide it, but the GMS exception keeps it visible. */
        data class GmsConnection(val listOrSmartList: Reason) : Reason

        data object SystemApp : Reason
        data object ModeDefault : Reason
    }

    data class Entry(val packageName: String, val hidden: Boolean, val reason: Reason)

    data class Result(val hidden: kotlin.collections.List<Entry>, val visible: kotlin.collections.List<Entry>)

    /**
     * @param caller package of the configured app
     * @param presetMembers smart list name → member packages
     * @param candidates packages to classify (typically all installed packages)
     */
    fun compute(
        caller: String,
        appConfig: JsonConfig.AppConfig,
        config: JsonConfig,
        presetMembers: Map<String, Set<String>>,
        isSystem: (String) -> Boolean,
        candidates: Collection<String>,
        hasGmsConnection: (String) -> Boolean = { false },
    ): Result {
        val entries = candidates.map { query ->
            classify(caller, query, appConfig, config, presetMembers, isSystem, hasGmsConnection)
        }
        val (hidden, visible) = entries.partition { it.hidden }
        return Result(hidden, visible)
    }

    fun classify(
        caller: String,
        query: String,
        appConfig: JsonConfig.AppConfig,
        config: JsonConfig,
        presetMembers: Map<String, Set<String>>,
        isSystem: (String) -> Boolean,
        hasGmsConnection: (String) -> Boolean = { false },
    ): Entry {
        fun entry(hidden: Boolean, reason: Reason) = Entry(query, hidden, reason)

        if (caller == CommonBuildConfig.APP_PACKAGE_NAME) return entry(false, Reason.ManagerApp)
        if (caller in Constants.packagesShouldNotHide || query in Constants.packagesShouldNotHide) {
            return entry(false, Reason.Protected)
        }
        if (caller == query) return entry(false, Reason.Self)

        val whitelist = appConfig.useWhitelist
        if (query in appConfig.extraAppList) return entry(!whitelist, Reason.Extra)
        if (query in appConfig.extraOppositeAppList) return entry(whitelist, Reason.Extra)

        val gmsIgnored = caller in Constants.riskyPackages && hasGmsConnection(query)

        for (name in appConfig.applyTemplates) {
            val template = config.templates[name] ?: continue
            if (query in template.appList) {
                val reason = Reason.List(name)
                return when {
                    whitelist -> entry(false, reason)
                    gmsIgnored -> entry(false, Reason.GmsConnection(reason))
                    else -> entry(true, reason)
                }
            }
        }

        if (query !in config.ignoredPackagesForPresets) {
            val preset = appConfig.applyPresets.firstOrNull { presetMembers[it]?.contains(query) == true }
            if (preset != null) {
                val reason = Reason.SmartList(preset)
                return if (gmsIgnored) entry(false, Reason.GmsConnection(reason)) else entry(true, reason)
            }
        }

        if (whitelist && appConfig.excludeSystemApps && isSystem(query)) return entry(false, Reason.SystemApp)

        return entry(whitelist, Reason.ModeDefault)
    }
}
