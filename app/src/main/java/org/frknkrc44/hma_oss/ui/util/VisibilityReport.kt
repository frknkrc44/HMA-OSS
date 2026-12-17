package org.frknkrc44.hma_oss.ui.util

import android.content.Context
import android.content.pm.ApplicationInfo
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import org.frknkrc44.hma_oss.R

/**
 * Builds a "derived from configuration" report for one target app.
 *
 * This mirrors HMAService.shouldHideInt as closely as possible using the manager-side
 * configuration snapshot and the package lists available through ServiceClient or the
 * local PackageManager. It is intentionally a best-effort preview and never claims
 * runtime verification.
 */
object VisibilityReport {
    private const val MAX_ENTRY_ITEMS = 40
    private const val MAX_INLINE_PACKAGES = 20
    private const val MAX_HIDDEN_PACKAGES = 60
    private const val MAX_LABEL_CODE_POINTS = 120

    private enum class PackageSource { SERVICE, LOCAL, NONE }

    private data class LocalPackageData(
        val packageNames: Set<String>,
        val systemPackages: Set<String>,
        val available: Boolean,
    )

    private data class HiddenStats(
        val hidden: Set<String> = emptySet(),
        val fromExtraAppList: Int = 0,
        val fromExtraOppositeAppList: Int = 0,
        val fromTemplates: Int = 0,
        val fromPresets: Int = 0,
        val fromWhitelistDefault: Int = 0,
    )

    fun build(
        context: Context,
        packageName: String,
        enabled: Boolean,
        appConfig: JsonConfig.AppConfig,
        config: JsonConfig,
    ): String {
        val sb = StringBuilder()
        val local = loadLocalPackages(context)
        val (universe, packageSource) = loadUniverse(local)

        sb.appendLine(context.getString(R.string.visibility_report_header, sanitizeLabel(packageName)))
        sb.appendLine(
            context.getString(
                if (enabled) R.string.visibility_report_state_enabled
                else R.string.visibility_report_state_disabled
            )
        )
        sb.appendLine(
            context.getString(
                if (appConfig.useWhitelist) R.string.visibility_report_mode_whitelist
                else R.string.visibility_report_mode_blacklist
            )
        )
        sb.appendLine(
            context.getString(
                R.string.visibility_report_exclude_system,
                yesNo(context, appConfig.excludeSystemApps)
            )
        )
        sb.appendLine()

        val templates = config.templates
        val appliedTemplateNames = appConfig.applyTemplates.sorted()
        val missingTemplates = appliedTemplateNames.filter { templates[it] == null }
        val templateUnion = HashSet<String>()
        appliedTemplateNames.forEach { name ->
            templates[name]?.appList?.let { templateUnion.addAll(it) }
        }

        sb.appendLine(context.getString(R.string.visibility_report_templates_header, appliedTemplateNames.size))
        if (appliedTemplateNames.isEmpty()) {
            sb.appendLine("  " + context.getString(R.string.visibility_report_none))
        } else {
            appliedTemplateNames.take(MAX_ENTRY_ITEMS).forEach { name ->
                val tpl = templates[name]
                val safeName = sanitizeLabel(name)
                if (tpl == null) {
                    sb.appendLine(context.getString(R.string.visibility_report_template_missing, safeName))
                } else {
                    val type = context.getString(
                        if (tpl.isWhitelist) R.string.visibility_report_template_whitelist
                        else R.string.visibility_report_template_blacklist
                    )
                    val mismatch = if (tpl.isWhitelist != appConfig.useWhitelist) {
                        context.getString(R.string.visibility_report_template_mismatch)
                    } else {
                        ""
                    }
                    sb.appendLine(
                        context.getString(
                            R.string.visibility_report_template_item,
                            safeName,
                            tpl.appList.size,
                            type,
                            mismatch,
                        )
                    )
                }
            }
            appendRemainingEntries(context, sb, appliedTemplateNames.size, "  ")
        }
        sb.appendLine()

        val appliedPresets = appConfig.applyPresets.sorted()
        val presetCounts = LinkedHashMap<String, Int>()
        val presetUnion = HashSet<String>()
        val unresolvedPresets = ArrayList<String>()
        appliedPresets.forEach { presetName ->
            val packages = runCatching { ServiceClient.getPackagesForPreset(presetName) }.getOrNull()
            if (packages == null) {
                unresolvedPresets.add(presetName)
            } else {
                presetCounts[presetName] = packages.size
                presetUnion.addAll(packages)
            }
        }

        sb.appendLine(context.getString(R.string.visibility_report_presets_header, appliedPresets.size))
        if (appliedPresets.isEmpty()) {
            sb.appendLine("  " + context.getString(R.string.visibility_report_none))
        } else {
            appliedPresets.take(MAX_ENTRY_ITEMS).forEach { name ->
                val label = sanitizeLabel(presetLabel(context, name))
                val count = presetCounts[name]
                if (count == null) {
                    sb.appendLine(context.getString(R.string.visibility_report_preset_unavailable, label))
                } else {
                    sb.appendLine(context.getString(R.string.visibility_report_preset_item, label, count))
                }
            }
            appendRemainingEntries(context, sb, appliedPresets.size, "  ")
        }
        sb.appendLine(context.getString(R.string.visibility_report_ignored_packages, config.ignoredPackagesForPresets.size))
        sb.appendLine()

        sb.appendLine(context.getString(R.string.visibility_report_extra_header))
        val extraHidden = !appConfig.useWhitelist
        val oppositeHidden = appConfig.useWhitelist
        sb.appendLine(
            context.getString(
                R.string.visibility_report_extra_app_list,
                appConfig.extraAppList.size,
                context.getString(
                    if (extraHidden) R.string.visibility_report_mode_hidden
                    else R.string.visibility_report_mode_visible
                ),
            )
        )
        appendPackageList(context, sb, appConfig.extraAppList)
        sb.appendLine(
            context.getString(
                R.string.visibility_report_extra_opposite_list,
                appConfig.extraOppositeAppList.size,
                context.getString(
                    if (oppositeHidden) R.string.visibility_report_mode_hidden
                    else R.string.visibility_report_mode_visible
                ),
            )
        )
        appendPackageList(context, sb, appConfig.extraOppositeAppList)
        sb.appendLine()

        val guarded = packageName == context.packageName || packageName in Constants.packagesShouldNotHide
        when {
            !enabled -> {
                sb.appendLine(context.getString(R.string.visibility_report_effective_none_disabled))
            }
            guarded -> {
                sb.appendLine(context.getString(R.string.visibility_report_effective_none_guard))
            }
            universe.isEmpty() -> {
                sb.appendLine(context.getString(R.string.visibility_report_effective_unavailable))
                appendPackageSource(context, sb, packageSource)
            }
            else -> {
                val stats = computeHidden(
                    appConfig = appConfig,
                    packageName = packageName,
                    universe = universe,
                    systemPackages = local.systemPackages,
                    templateUnion = templateUnion,
                    presetUnion = presetUnion,
                    ignoredPackagesForPresets = config.ignoredPackagesForPresets,
                )
                sb.appendLine(
                    context.getString(
                        R.string.visibility_report_effective_header,
                        stats.hidden.size,
                        universe.size,
                    )
                )
                appendPackageSource(context, sb, packageSource)
                sb.appendLine(context.getString(R.string.visibility_report_breakdown_extra_app, stats.fromExtraAppList))
                sb.appendLine(
                    context.getString(
                        R.string.visibility_report_breakdown_extra_opposite,
                        stats.fromExtraOppositeAppList,
                    )
                )
                sb.appendLine(context.getString(R.string.visibility_report_breakdown_templates, stats.fromTemplates))
                sb.appendLine(context.getString(R.string.visibility_report_breakdown_presets, stats.fromPresets))
                sb.appendLine(
                    context.getString(
                        R.string.visibility_report_breakdown_whitelist_default,
                        stats.fromWhitelistDefault,
                    )
                )
                if (stats.hidden.isEmpty()) {
                    sb.appendLine(context.getString(R.string.visibility_report_hidden_none))
                } else {
                    sb.appendLine(
                        context.getString(
                            R.string.visibility_report_hidden_list,
                            formatPackages(context, stats.hidden, MAX_HIDDEN_PACKAGES),
                        )
                    )
                }
            }
        }
        sb.appendLine()

        val altConfigured = config.altVoldAppDataIsolation
        val altEffective = runCatching { ConfigManager.altVoldAppDataIsolation }.getOrDefault(false)
        val skipSystem = config.skipSystemAppDataIsolation
        val targetSystem = when {
            !local.available -> null
            local.systemPackages.contains(packageName) -> true
            else -> false
        }

        sb.appendLine(context.getString(R.string.visibility_report_vold_header))
        sb.appendLine(context.getString(R.string.visibility_report_vold_alt_configured, yesNo(context, altConfigured)))
        sb.appendLine(context.getString(R.string.visibility_report_vold_alt_effective, yesNo(context, altEffective)))
        sb.appendLine(context.getString(R.string.visibility_report_vold_skip_system, yesNo(context, skipSystem)))
        sb.appendLine(
            context.getString(
                R.string.visibility_report_vold_excluded,
                yesNo(context, appConfig.excludeVoldIsolation)
            )
        )
        sb.appendLine(
            context.getString(
                R.string.visibility_report_vold_target_system,
                when (targetSystem) {
                    true -> context.getString(R.string.visibility_report_yes)
                    false -> context.getString(R.string.visibility_report_no)
                    null -> context.getString(R.string.visibility_report_unknown)
                }
            )
        )
        val voldStatus = when {
            !altEffective -> R.string.visibility_report_vold_status_off
            appConfig.excludeVoldIsolation -> R.string.visibility_report_vold_status_excluded
            skipSystem && targetSystem == true -> R.string.visibility_report_vold_status_system
            else -> R.string.visibility_report_vold_status_active
        }
        sb.appendLine(
            context.getString(
                R.string.visibility_report_vold_status,
                context.getString(voldStatus)
            )
        )
        sb.appendLine()

        sb.appendLine(context.getString(R.string.visibility_report_warnings_header))
        sb.appendLine(context.getString(R.string.visibility_report_warning_fuse))
        if (packageName in Constants.riskyPackages) {
            sb.appendLine(context.getString(R.string.visibility_report_warning_gms))
        }
        if (unresolvedPresets.isNotEmpty()) {
            sb.appendLine(
                context.getString(
                    R.string.visibility_report_warning_unresolved_presets,
                    formatPackages(context, unresolvedPresets, MAX_INLINE_PACKAGES),
                )
            )
        }
        if (missingTemplates.isNotEmpty()) {
            sb.appendLine(
                context.getString(
                    R.string.visibility_report_warning_missing_templates,
                    formatPackages(context, missingTemplates, MAX_INLINE_PACKAGES),
                )
            )
        }
        if (!local.available && appConfig.useWhitelist && appConfig.excludeSystemApps && enabled && !guarded) {
            sb.appendLine(context.getString(R.string.visibility_report_warning_system_unknown))
        }
        sb.appendLine(context.getString(R.string.visibility_report_warning_runtime))

        return sb.toString().trimEnd()
    }

    /**
     * Mirrors HMAService.shouldHideInt for a single caller/target app. The GMS
     * connection exception is not observable from the manager process and is reported
     * separately as a caveat; counts here assume it does not apply.
     */
    private fun computeHidden(
        appConfig: JsonConfig.AppConfig,
        packageName: String,
        universe: Set<String>,
        systemPackages: Set<String>,
        templateUnion: Set<String>,
        presetUnion: Set<String>,
        ignoredPackagesForPresets: Set<String>,
    ): HiddenStats {
        val hidden = LinkedHashSet<String>()
        var extraApp = 0
        var extraOpposite = 0
        var templates = 0
        var presets = 0
        var whitelistDefault = 0
        val useWhitelist = appConfig.useWhitelist

        for (query in universe) {
            if (query == packageName || query in Constants.packagesShouldNotHide) continue

            if (query in appConfig.extraAppList) {
                if (!useWhitelist) {
                    hidden.add(query)
                    extraApp++
                }
                continue
            }

            if (query in appConfig.extraOppositeAppList) {
                if (useWhitelist) {
                    hidden.add(query)
                    extraOpposite++
                }
                continue
            }

            if (query in templateUnion) {
                if (!useWhitelist) {
                    hidden.add(query)
                    templates++
                }
                continue
            }

            if (query !in ignoredPackagesForPresets && query in presetUnion) {
                hidden.add(query)
                presets++
                continue
            }

            if (useWhitelist && appConfig.excludeSystemApps && query in systemPackages) continue

            if (useWhitelist) {
                hidden.add(query)
                whitelistDefault++
            }
        }

        return HiddenStats(
            hidden = hidden,
            fromExtraAppList = extraApp,
            fromExtraOppositeAppList = extraOpposite,
            fromTemplates = templates,
            fromPresets = presets,
            fromWhitelistDefault = whitelistDefault,
        )
    }

    private fun loadUniverse(local: LocalPackageData): Pair<Set<String>, PackageSource> {
        val fromService = LinkedHashSet<String>()
        var serviceReturnedList = false
        val profiles = runCatching { ServiceClient.userProfiles }.getOrNull()
        if (profiles != null) {
            for (profile in profiles) {
                val names = runCatching { ServiceClient.getPackageNames(profile) }.getOrNull()
                if (names != null) {
                    serviceReturnedList = true
                    fromService.addAll(names)
                }
            }
        }

        if (serviceReturnedList && fromService.isNotEmpty()) {
            return fromService to PackageSource.SERVICE
        }
        if (local.available && local.packageNames.isNotEmpty()) {
            return local.packageNames to PackageSource.LOCAL
        }
        return emptySet<String>() to PackageSource.NONE
    }

    @Suppress("DEPRECATION")
    private fun loadLocalPackages(context: Context): LocalPackageData {
        val apps = runCatching {
            context.packageManager.getInstalledApplications(0)
        }.getOrNull() ?: return LocalPackageData(emptySet(), emptySet(), false)

        val names = HashSet<String>(apps.size)
        val system = HashSet<String>()
        for (appInfo in apps) {
            names.add(appInfo.packageName)
            if (appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) {
                system.add(appInfo.packageName)
            }
        }
        return LocalPackageData(names, system, true)
    }

    private fun appendPackageSource(context: Context, sb: StringBuilder, source: PackageSource) {
        val resId = when (source) {
            PackageSource.SERVICE -> R.string.visibility_report_package_source_service
            PackageSource.LOCAL -> R.string.visibility_report_package_source_local
            PackageSource.NONE -> R.string.visibility_report_package_source_none
        }
        sb.appendLine(context.getString(resId))
    }

    private fun appendPackageList(context: Context, sb: StringBuilder, packages: Collection<String>) {
        if (packages.isEmpty()) return
        sb.appendLine("  " + formatPackages(context, packages, MAX_INLINE_PACKAGES))
    }

    private fun appendRemainingEntries(context: Context, sb: StringBuilder, total: Int, indent: String) {
        if (total > MAX_ENTRY_ITEMS) {
            sb.appendLine(indent + context.getString(R.string.visibility_report_more, total - MAX_ENTRY_ITEMS))
        }
    }

    private fun formatPackages(context: Context, packages: Collection<String>, limit: Int): String {
        if (packages.isEmpty()) return context.getString(R.string.visibility_report_none)
        val sorted = packages.map { sanitizeLabel(it) }.sorted()
        val shown = sorted.take(limit).joinToString(", ")
        return if (sorted.size > limit) {
            "$shown ${context.getString(R.string.visibility_report_more, sorted.size - limit)}"
        } else {
            shown
        }
    }

    private fun presetLabel(context: Context, name: String): String {
        val resId = PresetUtils.presetMap[name] ?: return name
        val translated = runCatching { context.getString(resId) }.getOrNull() ?: return name
        return if (translated == name) name else "$translated ($name)"
    }

    private fun yesNo(context: Context, value: Boolean): String {
        return context.getString(
            if (value) R.string.visibility_report_yes else R.string.visibility_report_no
        )
    }

    private fun sanitizeLabel(value: String): String {
        val cleaned = value
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
        val codePoints = cleaned.codePointCount(0, cleaned.length)
        if (codePoints <= MAX_LABEL_CODE_POINTS) return cleaned
        val end = cleaned.offsetByCodePoints(0, MAX_LABEL_CODE_POINTS)
        return cleaned.substring(0, end) + "…"
    }
}
