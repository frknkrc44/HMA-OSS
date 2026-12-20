package org.frknkrc44.hma_oss.regression

import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.EffectiveVisibility
import org.junit.Assert.assertEquals
import org.junit.Test
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

/**
 * Differential test of [EffectiveVisibility] against a verbatim port of
 * `HMAService.shouldHide` / `shouldHideInt` / `isAppInGMSIgnoredPackages`
 * (zygote/src/main/java/org/frknkrc44/hma_oss/zygote/service/HMAService.kt).
 *
 * Every combination of the inputs those branches read is enumerated, so a branch added to or
 * reordered in either side shows up as a mismatch. If the service changes, update the port
 * first (copy, don't paraphrase).
 */
class EffectiveVisibilityServiceParityTest {

    /** Port of the service; smart-list membership, system apps and GMS connections are inputs. */
    private class ServiceOracle(
        val presetMembers: Map<String, Set<String>>,
        val systemApps: Set<String>,
        val gmsConnected: Set<String>,
    ) {
        fun isAppInGMSIgnoredPackages(caller: String, query: String) =
            (caller in Constants.riskyPackages) && query in gmsConnected

        fun shouldHide(caller: String?, query: String?, config: JsonConfig): Boolean {
            if (caller == null || query == null) return false
            if (caller == CommonBuildConfig.APP_PACKAGE_NAME) return false
            if (caller in Constants.packagesShouldNotHide || query in Constants.packagesShouldNotHide) return false
            if (caller == query) return false

            val appConfig = config.scope[caller] ?: return false

            return shouldHideInt(caller, query, appConfig, config)
        }

        private fun shouldHideInt(caller: String, query: String, appConfig: AppConfig, config: JsonConfig): Boolean {
            if (query in appConfig.extraAppList) return !appConfig.useWhitelist
            if (query in appConfig.extraOppositeAppList) return appConfig.useWhitelist

            for (tplName in appConfig.applyTemplates) {
                val tpl = config.templates[tplName] ?: continue

                if (query in tpl.appList) {
                    return !appConfig.useWhitelist && !isAppInGMSIgnoredPackages(caller, query)
                }
            }

            if (query !in config.ignoredPackagesForPresets) {
                val presetContainsPackage = appConfig.applyPresets.any { presetName ->
                    presetMembers[presetName]?.contains(query) == true
                }

                if (presetContainsPackage) {
                    return !isAppInGMSIgnoredPackages(caller, query)
                }
            }

            if (appConfig.useWhitelist && appConfig.excludeSystemApps && query in systemApps) return false

            return appConfig.useWhitelist
        }
    }

    private val query = "com.query.app"
    private val systemQuery = "com.android.system.query"

    private val presetMembers = mapOf("root_apps" to setOf(query, systemQuery))

    private fun <T> choices(vararg values: T) = values.toList()

    @Test
    fun `hidden flag matches the service for every branch combination`() {
        val callers = choices(
            "com.target.app",
            Constants.GMS_PACKAGE_NAME,
            Constants.VENDING_PACKAGE_NAME,
            CommonBuildConfig.APP_PACKAGE_NAME,
            "android",
        )
        val queries = choices(query, systemQuery, "com.target.app", "com.android.permissioncontroller")
        var cases = 0
        val mismatches = mutableListOf<String>()

        for (caller in callers)
            for (q in queries)
                for (useWhitelist in choices(false, true))
                    for (excludeSystemApps in choices(false, true))
                        for (inExtra in choices(false, true))
                            for (inOpposite in choices(false, true))
                                // none / missing list only / own-mode list / other-mode list / missing then matching
                                for (lists in choices(emptyList(), listOf("Missing"), listOf("Hide"), listOf("Allow"), listOf("Missing", "Hide", "Other")))
                                    for (listsContainQuery in choices(false, true))
                                        for (presets in choices(emptyList(), listOf("root_apps"), listOf("unknown_preset")))
                                            for (ignored in choices(false, true))
                                                for (system in choices(false, true))
                                                    for (gms in choices(false, true)) {
                                                        val members = if (listsContainQuery) setOf(q, "x") else setOf("x")
                                                        val app = AppConfig(
                                                            useWhitelist = useWhitelist,
                                                            excludeSystemApps = excludeSystemApps,
                                                            applyTemplates = lists.toMutableSet(),
                                                            applyPresets = presets.toMutableSet(),
                                                            extraAppList = if (inExtra) mutableSetOf(q) else mutableSetOf(),
                                                            extraOppositeAppList = if (inOpposite) mutableSetOf(q) else mutableSetOf(),
                                                        )
                                                        val config = JsonConfig(
                                                            templates = mutableMapOf(
                                                                "Hide" to JsonConfig.Template(false, members),
                                                                "Allow" to JsonConfig.Template(true, members),
                                                                "Other" to JsonConfig.Template(false, setOf("y")),
                                                            ),
                                                            ignoredPackagesForPresets = if (ignored) mutableSetOf(q) else mutableSetOf(),
                                                            scope = mutableMapOf(caller to app),
                                                        )
                                                        val systemApps = if (system) setOf(q) else emptySet()
                                                        val gmsConnected = if (gms) setOf(q) else emptySet()

                                                        val expected = ServiceOracle(presetMembers, systemApps, gmsConnected)
                                                            .shouldHide(caller, q, config)
                                                        val actual = EffectiveVisibility.classify(
                                                            caller, q, app, config, presetMembers,
                                                            { it in systemApps }, { it in gmsConnected },
                                                        ).hidden

                                                        if (expected != actual) {
                                                            mismatches += "caller=$caller query=$q app=$app ignored=$ignored system=$system gms=$gms " +
                                                                "service=$expected preview=$actual"
                                                        }
                                                        cases++
                                                    }

        assertEquals(mismatches.take(5).joinToString("\n"), 0, mismatches.size)
        assertEquals(5 * 4 * 2 * 2 * 2 * 2 * 5 * 2 * 3 * 2 * 2 * 2, cases)
    }

    @Test
    fun `table - branches the original table tests did not cover`() {
        val oracle = { system: Set<String>, gms: Set<String> -> ServiceOracle(presetMembers, system, gms) }
        fun check(caller: String, app: AppConfig, config: JsonConfig, system: Set<String> = emptySet(), gms: Set<String> = emptySet(), expectedReason: EffectiveVisibility.Reason) {
            val withScope = JsonConfig.parse(config.toString()).apply { scope[caller] = app }
            val entry = EffectiveVisibility.classify(caller, query, app, withScope, presetMembers, { it in system }, { it in gms })
            assertEquals(oracle(system, gms).shouldHide(caller, query, withScope), entry.hidden)
            assertEquals(expectedReason, entry.reason)
        }
        val lists = JsonConfig(
            templates = mutableMapOf(
                "Hide" to JsonConfig.Template(false, setOf(query)),
                "Allow" to JsonConfig.Template(true, setOf(query)),
            ),
        )

        // A list of the other mode (possible in legacy configs) acts by the app's mode, not the list's
        check("com.c", AppConfig(useWhitelist = true, applyTemplates = mutableSetOf("Hide")), lists, expectedReason = EffectiveVisibility.Reason.List("Hide"))
        check("com.c", AppConfig(useWhitelist = false, applyTemplates = mutableSetOf("Allow")), lists, expectedReason = EffectiveVisibility.Reason.List("Allow"))
        // Allow lists in show-only mode are visible even for risky callers with GMS connection (no GMS reason)
        check(
            Constants.GMS_PACKAGE_NAME, AppConfig(useWhitelist = true, applyTemplates = mutableSetOf("Allow")), lists,
            gms = setOf(query), expectedReason = EffectiveVisibility.Reason.List("Allow"),
        )
        // Smart lists in show-only mode with the GMS exception
        check(
            Constants.GSF_PACKAGE_NAME, AppConfig(useWhitelist = true, applyPresets = mutableSetOf("root_apps")), JsonConfig(),
            gms = setOf(query), expectedReason = EffectiveVisibility.Reason.GmsConnection(EffectiveVisibility.Reason.SmartList("root_apps")),
        )
        // Unknown smart list names are ignored
        check("com.c", AppConfig(applyPresets = mutableSetOf("unknown_preset")), JsonConfig(), expectedReason = EffectiveVisibility.Reason.ModeDefault)
        // Extra lists beat the GMS exception and the protected-package rule only applies to listed packages
        check(
            Constants.VENDING_PACKAGE_NAME, AppConfig(extraAppList = mutableSetOf(query)), JsonConfig(),
            gms = setOf(query), expectedReason = EffectiveVisibility.Reason.Extra,
        )
        // Show-only mode keeps system apps visible only with excludeSystemApps
        check("com.c", AppConfig(useWhitelist = true, excludeSystemApps = true), JsonConfig(), system = setOf(query), expectedReason = EffectiveVisibility.Reason.SystemApp)
        check("com.c", AppConfig(useWhitelist = true, excludeSystemApps = false), JsonConfig(), system = setOf(query), expectedReason = EffectiveVisibility.Reason.ModeDefault)
    }
}
