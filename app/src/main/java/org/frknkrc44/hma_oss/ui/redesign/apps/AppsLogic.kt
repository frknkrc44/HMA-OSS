package org.frknkrc44.hma_oss.ui.redesign.apps

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.data.AppDependencyVisibility
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.Dependency
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes
import java.text.Collator
import java.util.Locale

/** "Status" chip group of the Apps tab (single choice); app types are a separate group ([AppTypes]). */
enum class AppsFilter {
    ALL, RESTRICTED, NOT_RESTRICTED;

    companion object {
        /** Stored value of the former "System" chip, before system apps became a type group. */
        private const val LEGACY_SYSTEM = "SYSTEM"

        fun fromName(name: String?): AppsFilter = entries.firstOrNull { it.name == name } ?: ALL

        /**
         * Status and types from preferences. A removed status value is [RestoredChips.migrated]:
         * the former "System" chip becomes "All" with system apps added to [types], anything
         * else unknown becomes "All".
         */
        fun restore(storedFilter: String?, types: AppTypes): RestoredChips {
            val known = entries.firstOrNull { it.name == storedFilter }
            return when {
                known != null -> RestoredChips(known, types, migrated = false)
                storedFilter == null -> RestoredChips(ALL, types, migrated = false)
                storedFilter == LEGACY_SYSTEM -> RestoredChips(ALL, types.withSystem(true), migrated = true)
                else -> RestoredChips(ALL, types, migrated = true)
            }
        }
    }
}

/** Chips restored from preferences; when [migrated], they should be written back. */
data class RestoredChips(val filter: AppsFilter, val types: AppTypes, val migrated: Boolean)

/** Search text and chips of the Apps tab. */
data class AppsQuery(
    val text: String = "",
    val filter: AppsFilter = AppsFilter.ALL,
    val types: AppTypes = AppTypes.DEFAULT,
) {
    val hasActiveFilters: Boolean get() = text.isNotBlank() || filter != AppsFilter.ALL || !types.isDefault

    /** "Clear filters": no search, all statuses, user apps only. */
    fun cleared() = AppsQuery()
}

data class AppsSort(val method: SortMethod = SortMethod.BY_LABEL, val reverse: Boolean = false)

/** Which empty state replaces the list. */
enum class AppsEmpty {
    /** No installed package could be read (package visibility or the service). */
    NO_PACKAGES,

    /** The "Restricted" chip is selected and no app is restricted yet. */
    NO_RESTRICTED,

    /** Search or chips exclude every app. */
    NO_MATCH,
}

/**
 * How the current selection relates to the config.
 *
 * @param restricted selected apps that have a config
 * @param unrestricted selected apps without a config
 */
data class SelectionInfo(
    val count: Int = 0,
    val restricted: Set<String> = emptySet(),
    val unrestricted: Set<String> = emptySet(),
)

/** A user list offered by "Add lists…". */
data class ListChoice(val name: String, val isWhitelist: Boolean, val memberCount: Int)

/** A profile offered by "Apply profile…". */
data class ProfileChoice(val name: String, val useWhitelist: Boolean, val listCount: Int)

/**
 * What "Apply profile…" does to the selection.
 *
 * @param replaced restricted apps whose own setup (or another profile) is replaced
 * @param newApps apps that become restricted
 * @param alreadyLinked apps already using the profile
 */
data class ProfilePreview(
    val replaced: Set<String>,
    val newApps: Set<String>,
    val alreadyLinked: Set<String>,
)

object AppsLogic {

    /** Selected packages in list order; selected apps missing from [rows] (e.g. uninstalled) last. */
    fun selectionInDisplayOrder(rows: List<AppRowUi>, selection: Set<String>): List<String> {
        val ordered = rows.map { it.packageName }.filter { it in selection }
        return ordered + (selection - ordered.toSet())
    }

    /**
     * [rows] without the manager app unless it is restricted, like the legacy app list
     * (`hideMyself = true`); the service never filters what the manager itself sees.
     */
    fun withoutManagerApp(rows: List<AppRowUi>, managerPackage: String = BuildConfig.APPLICATION_ID): List<AppRowUi> =
        rows.filterNot { it.packageName == managerPackage && !it.restricted }

    /**
     * Restricted apps first (like the legacy list), then [sort]. Install and update times are
     * newest first before [AppsSort.reverse] is applied; ties fall back to the package name.
     */
    fun order(
        rows: List<AppRowUi>,
        sort: AppsSort,
        locale: Locale,
        timeOf: (packageName: String, method: SortMethod) -> Long?,
    ): List<AppRowUi> {
        val collator = Collator.getInstance(locale)
        val packageKeys = rows.associate { it.packageName to collator.getCollationKey(it.packageName.lowercase(locale)) }
        val byPackage = Comparator<AppRowUi> { a, b ->
            packageKeys.getValue(a.packageName).compareTo(packageKeys.getValue(b.packageName))
        }
        val base: Comparator<AppRowUi> = when (sort.method) {
            SortMethod.BY_LABEL -> {
                val labelKeys = rows.associate { it.packageName to collator.getCollationKey(it.label.lowercase(locale)) }
                Comparator<AppRowUi> { a, b ->
                    labelKeys.getValue(a.packageName).compareTo(labelKeys.getValue(b.packageName))
                }.then(byPackage)
            }
            SortMethod.BY_PACKAGE_NAME -> byPackage
            SortMethod.BY_INSTALL_TIME, SortMethod.BY_UPDATE_TIME -> {
                val times = rows.associate { it.packageName to (timeOf(it.packageName, sort.method) ?: Long.MIN_VALUE) }
                compareByDescending<AppRowUi> { times.getValue(it.packageName) }.then(byPackage)
            }
        }
        val directed = if (sort.reverse) base.reversed() else base
        return rows.sortedWith(compareBy<AppRowUi> { !it.restricted }.then(directed))
    }

    /**
     * Rows of [ordered] matching [query], keeping the order.
     *
     * Search matches the label or the package name. Rows of a type that is off ([AppsQuery.types])
     * are hidden even when restricted, except selected rows, so they never vanish mid-selection.
     */
    fun visibleRows(
        ordered: List<AppRowUi>,
        query: AppsQuery,
        locale: Locale,
        selection: Set<String> = emptySet(),
    ): List<AppRowUi> {
        val needle = query.text.trim().lowercase(locale)
        return ordered.filter { row ->
            when (query.filter) {
                AppsFilter.ALL -> true
                AppsFilter.RESTRICTED -> row.restricted
                AppsFilter.NOT_RESTRICTED -> !row.restricted
            } &&
                (query.types.includes(row.isSystem) || row.packageName in selection) &&
                (needle.isEmpty() || row.label.lowercase(locale).contains(needle) ||
                    row.packageName.lowercase(locale).contains(needle))
        }
    }

    /** Count on the "Restricted" chip: restricted apps of the shown types, ignoring search. */
    fun restrictedCount(rows: List<AppRowUi>, types: AppTypes): Int =
        rows.count { it.restricted && types.includes(it.isSystem) }

    fun emptyKind(rows: List<AppRowUi>, visible: List<AppRowUi>, query: AppsQuery): AppsEmpty? = when {
        rows.isEmpty() -> AppsEmpty.NO_PACKAGES
        visible.isNotEmpty() -> null
        query.filter == AppsFilter.RESTRICTED && rows.none { it.restricted } -> AppsEmpty.NO_RESTRICTED
        else -> AppsEmpty.NO_MATCH
    }

    fun selectionInfo(selection: Set<String>, config: JsonConfig): SelectionInfo {
        val (restricted, unrestricted) = selection.partition { it in config.scope }
        return SelectionInfo(selection.size, restricted.toSet(), unrestricted.toSet())
    }

    /** Lists by name; hide lists and allow lists are told apart by [ListChoice.isWhitelist]. */
    fun listChoices(config: JsonConfig, locale: Locale): List<ListChoice> {
        val collator = Collator.getInstance(locale)
        return config.templates
            .map { (name, list) -> ListChoice(name, list.isWhitelist, list.appList.size) }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    fun profileChoices(config: JsonConfig, locale: Locale): List<ProfileChoice> {
        val collator = Collator.getInstance(locale)
        return config.profiles
            .map { (name, body) -> ProfileChoice(name, body.useWhitelist, body.applyTemplates.size + body.applyPresets.size) }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    fun profilePreview(selection: Set<String>, profileName: String, config: JsonConfig): ProfilePreview {
        val replaced = linkedSetOf<String>()
        val newApps = linkedSetOf<String>()
        val linked = linkedSetOf<String>()
        selection.forEach { pkg ->
            val app = config.scope[pkg]
            when {
                app == null -> newApps.add(pkg)
                app.profile == profileName -> linked.add(pkg)
                else -> replaced.add(pkg)
            }
        }
        return ProfilePreview(replaced, newApps, linked)
    }

    /**
     * Candidate sources for "Copy setup from…": restricted apps, except when the selection is
     * only that app (copying it onto itself does nothing).
     */
    fun copySources(rows: List<AppRowUi>, selection: Set<String>): List<AppRowUi> =
        rows.filter { it.restricted && (selection - it.packageName).isNotEmpty() }

    /**
     * Restricted apps whose setup hides some of the apps they need → how many, for the
     * "Needs hidden apps" row hint. System flags come from [rows] when listed, else [isSystem].
     */
    fun dependencyWarnings(
        config: JsonConfig,
        dependencies: Map<String, List<Dependency>>,
        rows: List<AppRowUi>,
        presetMembers: (String) -> Set<String>,
        isSystem: (String) -> Boolean,
    ): Map<String, Int> {
        if (dependencies.isEmpty() || config.scope.isEmpty()) return emptyMap()
        val systemFlags = rows.associate { it.packageName to it.isSystem }
        return AppDependencyVisibility.hiddenDependenciesByApp(
            config = config,
            dependencies = dependencies,
            presetMembers = presetMembers,
            isSystem = { pkg -> systemFlags[pkg] ?: isSystem(pkg) },
        ).mapValues { it.value.size }
    }

    /** The legacy confirmation before opening a risky package (GMS, GSF, Play Store). */
    fun needsRiskyWarning(packageName: String, bypass: Boolean, riskyPackages: Collection<String>): Boolean =
        !bypass && packageName in riskyPackages
}

/** Localized fragments used by [buildRowSummary]. */
interface RowSummaryText {
    /** "Hide selected" / "Show only allowed". */
    fun mode(useWhitelist: Boolean): String

    /** "Banking profile". */
    fun profile(name: String): String

    /** "Profile out of sync" warning for a linked app that differs from its profile. */
    fun profileOutOfSync(name: String): String

    /** Display name of a smart list (app preset). */
    fun smartListName(name: String): String

    /** Two names of a list of names: "Root & modding, Xposed modules". */
    fun listJoin(first: String, second: String): String

    /** "Root & modding, Xposed modules +2". */
    fun more(names: String, count: Int): String

    /** "12 apps". */
    fun appCount(count: Int): String

    fun settingOverrides(count: Int): String

    /** Restricted without any list or app: "Nothing hidden yet" / "No apps allowed yet". */
    fun nothingYet(useWhitelist: Boolean): String

    /** Sentence parts: "Hide selected · Banking profile". */
    fun join(first: String, second: String): String
}

/** Names shown before "+n". */
private const val SUMMARY_MAX_NAMES = 2

/**
 * One-line restriction summary of an Apps tab row, or null for unrestricted apps.
 *
 * - Linked to a profile: mode and profile (or the out-of-sync warning).
 * - Otherwise: mode, smart lists then lists (two names and "+n"), and the number of apps added
 *   manually (Also hide in hide mode, Always show in show-only mode). When none of these exist,
 *   setting overrides or "nothing yet".
 */
fun buildRowSummary(row: AppRowUi, text: RowSummaryText): String? {
    if (!row.restricted) return null
    val parts = mutableListOf(text.mode(row.useWhitelist))
    val profile = row.profileName
    if (profile != null) {
        parts += if (row.profileOutOfSync) text.profileOutOfSync(profile) else text.profile(profile)
    } else {
        val names = row.smartListNames.map(text::smartListName) + row.listNames
        if (names.isNotEmpty()) {
            val shown = names.take(SUMMARY_MAX_NAMES).reduce(text::listJoin)
            parts += if (names.size > SUMMARY_MAX_NAMES) text.more(shown, names.size - SUMMARY_MAX_NAMES) else shown
        }
        val manual = if (row.useWhitelist) row.alwaysShowCount else row.alsoHideCount
        if (manual > 0) parts += text.appCount(manual)
        if (parts.size == 1) {
            val overrides = row.settingTemplateNames.size + row.settingsPresetNames.size + row.extraSettingCount
            parts += if (overrides > 0) text.settingOverrides(overrides) else text.nothingYet(row.useWhitelist)
        }
    }
    return parts.reduce(text::join)
}
