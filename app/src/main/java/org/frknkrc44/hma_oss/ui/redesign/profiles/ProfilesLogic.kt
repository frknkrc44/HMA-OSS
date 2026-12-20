package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.annotation.StringRes
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.AppConfigEdits.sameSetupAs
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ProfileUsersChange
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

/**
 * What a profile body (or any setup) contains, as counts.
 *
 * @param lists applied lists that exist
 * @param smartLists applied smart lists
 * @param alsoHide packages in "Also hide"
 * @param alwaysShow packages in "Always show"
 * @param settingOverrides shared and built-in override sets plus app-specific overrides
 * @param advanced Advanced options that differ from a new setup (spoofing, activity launch
 * protection, isolation, zygote permissions)
 */
data class ProfileSummary(
    val useWhitelist: Boolean,
    val lists: Int = 0,
    val smartLists: Int = 0,
    val alsoHide: Int = 0,
    val alwaysShow: Int = 0,
    val settingOverrides: Int = 0,
    val advanced: Int = 0,
) {
    /** Nothing chosen that changes what the apps can see. */
    val choosesNothing: Boolean get() = lists == 0 && smartLists == 0 && alsoHide == 0 && alwaysShow == 0
}

/** One line of the profile detail summary: "[label]: part · part", or just the parts. */
data class SummaryLine(@param:StringRes val label: Int?, val parts: List<UiText>)

/**
 * A row of the Library's Profiles section.
 *
 * @param users apps linked to the profile
 * @param outOfSync linked apps whose values differ from the profile
 * @param usedByDefaults "Defaults for new apps" are linked to the profile
 */
data class ProfileItem(
    val name: String,
    val summary: ProfileSummary,
    val users: Int,
    val outOfSync: Int,
    val usedByDefaults: Boolean,
)

/** How a new profile starts. */
sealed interface ProfileStart {
    /** An empty body: "Hide selected apps" with nothing chosen. */
    data object Empty : ProfileStart

    /** A copy of a restricted app's setup; [link] also links that app to the new profile. */
    data class FromApp(val packageName: String, val link: Boolean) : ProfileStart

    /** A copy of "Defaults for new apps". */
    data object FromDefaults : ProfileStart
}

/**
 * Outcome of an operation made of several repository writes.
 *
 * @param undoSteps successful writes, i.e. how many repository undos revert it
 */
data class MultiStepResult<T>(val result: EditResult<T>, val undoSteps: Int)

object ProfilesLogic {

    fun summaryOf(body: AppConfig, config: JsonConfig): ProfileSummary = ProfileSummary(
        useWhitelist = body.useWhitelist,
        lists = body.applyTemplates.count { it in config.templates },
        smartLists = body.applyPresets.size,
        alsoHide = body.alsoHide.size,
        alwaysShow = body.alwaysShow.size,
        settingOverrides = body.applySettingTemplates.count { it in config.settingsTemplates } +
            body.applySettingsPresets.size +
            body.extraSettings.settingsList.size,
        advanced = advancedCount(body),
    )

    /** Advanced options that differ from a new setup; the mode-specific system apps option is not counted. */
    fun advancedCount(body: AppConfig): Int = listOf(
        body.hideInstallationSource,
        body.hideInstallationSource && body.hideSystemInstallationSource,
        body.hideInstallationSource && body.excludeTargetInstallationSource,
        body.invertActivityLaunchProtection,
        body.excludeVoldIsolation,
        body.restrictedZygotePermissions.isNotEmpty(),
    ).count { it }

    /** Profile rows in [order] by name. */
    fun profileItems(config: JsonConfig, order: Comparator<String> = String.CASE_INSENSITIVE_ORDER): List<ProfileItem> =
        config.profiles.entries
            .map { (name, body) ->
                val users = config.scope.filterValues { it.profile == name }.keys
                ProfileItem(
                    name = name,
                    summary = summaryOf(body, config),
                    users = users.size,
                    outOfSync = users.count { ConfigRepository.outOfSync(config, it) },
                    usedByDefaults = config.defaultConfig?.profile == name,
                )
            }
            .sortedWith(compareBy(order) { it.name })

    /** Short row subtitle: "Hide · 2 lists · 1 smart list · 3 individual apps". */
    fun rowSubtitle(summary: ProfileSummary): List<UiText> = buildList {
        add(UiText.Res(if (summary.useWhitelist) R.string.profiles_mode_show_only_short else R.string.profiles_mode_hide_short))
        if (summary.lists > 0) add(plural(R.plurals.profiles_count_lists, summary.lists))
        if (summary.smartLists > 0) add(plural(R.plurals.profiles_count_smart_lists, summary.smartLists))
        val individual = summary.alsoHide + summary.alwaysShow
        if (individual > 0) add(plural(R.plurals.profiles_count_individual_apps, individual))
        if (summary.choosesNothing) {
            add(UiText.Res(if (summary.useWhitelist) R.string.profiles_nothing_allowed else R.string.profiles_nothing_hidden))
        }
        if (summary.settingOverrides > 0) add(plural(R.plurals.profiles_count_setting_overrides, summary.settingOverrides))
    }

    /** "Used by 4 apps · Defaults for new apps", "Not used yet". */
    fun usageText(users: Int, usedByDefaults: Boolean): List<UiText> = buildList {
        if (users > 0) add(plural(R.plurals.profiles_used_by, users))
        if (usedByDefaults) add(UiText.Res(R.string.profiles_used_by_defaults))
        if (isEmpty()) add(UiText.Res(R.string.profiles_not_used))
    }

    fun outOfSyncWarning(item: ProfileItem): UiText? =
        if (item.outOfSync > 0) plural(R.plurals.profiles_out_of_sync_warning, item.outOfSync) else null

    /**
     * Sentence-style summary of what a profile does, by meaning:
     * - Hide mode: "Hides: lists · smart lists · apps", "Always shows: apps".
     * - Show-only mode: "Allows: lists · apps", "Also hides: smart lists · apps" (smart lists always hide).
     * Followed by setting overrides and Advanced counts.
     */
    fun summaryLines(summary: ProfileSummary): List<SummaryLine> = buildList {
        add(
            SummaryLine(
                R.string.profiles_line_mode,
                listOf(UiText.Res(if (summary.useWhitelist) R.string.profiles_mode_show_only else R.string.profiles_mode_hide)),
            ),
        )
        val lists = countPart(R.plurals.profiles_count_lists, summary.lists)
        val smart = countPart(R.plurals.profiles_count_smart_lists, summary.smartLists)
        val alsoHide = countPart(R.plurals.profiles_count_apps, summary.alsoHide)
        val alwaysShow = countPart(R.plurals.profiles_count_apps, summary.alwaysShow)
        if (summary.useWhitelist) {
            addIfAny(R.string.profiles_line_allows, lists + alwaysShow)
            addIfAny(R.string.profiles_line_also_hides, smart + alsoHide)
        } else {
            addIfAny(R.string.profiles_line_hides, lists + smart + alsoHide)
            addIfAny(R.string.profiles_line_always_shows, alwaysShow)
        }
        if (summary.choosesNothing) {
            add(
                SummaryLine(
                    null,
                    listOf(UiText.Res(if (summary.useWhitelist) R.string.profiles_summary_empty_allow else R.string.profiles_summary_empty_hide)),
                ),
            )
        }
        if (summary.settingOverrides > 0) {
            add(SummaryLine(null, listOf(plural(R.plurals.profiles_count_setting_overrides, summary.settingOverrides))))
        }
        if (summary.advanced > 0) add(SummaryLine(null, listOf(plural(R.plurals.profiles_count_advanced, summary.advanced))))
    }

    private fun MutableList<SummaryLine>.addIfAny(@StringRes label: Int, parts: List<UiText>) {
        if (parts.isNotEmpty()) add(SummaryLine(label, parts))
    }

    private fun countPart(id: Int, count: Int): List<UiText> = if (count > 0) listOf(plural(id, count)) else emptyList()

    private fun plural(id: Int, count: Int) = UiText.Plural(id, count, listOf(count))

    /** Linked apps of profile [name] whose values differ from it. */
    fun outOfSyncApps(config: JsonConfig, name: String): Set<String> =
        config.scope.filter { (pkg, app) -> app.profile == name && ConfigRepository.outOfSync(config, pkg) }.keys

    /** Same rules as `ConfigRepository.profileUsage`, on a snapshot. */
    fun usage(config: JsonConfig, name: String): Usage = Usage(
        apps = config.scope.filterValues { it.profile == name }.keys.toSet(),
        defaultConfig = config.defaultConfig?.profile == name,
    )

    /**
     * Restricted apps in [picked] that are not linked to [name] yet and whose current setup
     * differs from the profile: linking replaces their setup, so the screen asks first.
     */
    fun replacedSetups(config: JsonConfig, name: String, picked: Set<String>): Set<String> {
        val body = config.profiles[name] ?: return emptySet()
        return picked.filterTo(linkedSetOf()) { pkg ->
            val app = config.scope[pkg] ?: return@filterTo false
            app.profile != name && !app.sameSetupAs(body)
        }
    }

    /** Snackbar parts after "Used by" was edited. */
    fun usersChangeMessage(name: String, users: Int, change: ProfileUsersChange): List<UiText> = buildList {
        add(UiText.Plural(R.plurals.profiles_users_saved, users, listOf(users, name)))
        if (change.created.isNotEmpty()) add(plural(R.plurals.profiles_users_created, change.created.size))
        if (change.unlinked.isNotEmpty()) add(plural(R.plurals.profiles_users_unlinked, change.unlinked.size))
    }

    /** Consequence of deleting a profile with [usage]. */
    fun deleteConsequence(usage: Usage): List<UiText> = buildList {
        if (usage.apps.isNotEmpty()) add(plural(R.plurals.profiles_delete_consequence, usage.apps.size))
        if (usage.defaultConfig) add(UiText.Res(R.string.profiles_delete_consequence_defaults))
        if (isEmpty()) add(UiText.Res(R.string.profiles_delete_unused))
    }

    /**
     * "Create profile" suggestions: groups of unlinked restricted apps with an identical setup,
     * largest first, without the groups dismissed in this session.
     */
    fun suggestions(config: JsonConfig, dismissed: Set<Set<String>>): List<Set<String>> =
        ConfigRepository.identicalSetupGroups(config).filter { it !in dismissed }

    /** First free name produced by [candidate] (1, 2, …). */
    fun freeName(existing: Set<String>, candidate: (Int) -> String): String {
        var n = 1
        while (true) {
            val name = candidate(n).trim()
            if (name !in existing) return name
            n++
        }
    }

    /**
     * Creates profile [name] from the first app of [packages] and links every app of the group.
     *
     * Two repository writes (create + link), so a successful result needs two undo steps. When
     * linking fails after the profile was created, the creation is rolled back (best effort) and
     * the failure is returned.
     */
    fun createFromGroup(repository: ConfigRepository, name: String, packages: List<String>): MultiStepResult<String> {
        val source = packages.firstOrNull() ?: return MultiStepResult(EditResult.Failure(ConfigError.BlankName), 0)
        val created = repository.createProfileFromApp(name, source, linkSource = true)
        if (created !is EditResult.Success) return MultiStepResult(created, 0)
        val rest = packages.drop(1)
        if (rest.isEmpty()) return MultiStepResult(created, 1)
        return when (val linked = repository.linkProfile(rest, created.value)) {
            is EditResult.Success -> MultiStepResult(
                EditResult.Success(created.value, changed = created.changed || linked.changed),
                1 + (if (linked.changed) 1 else 0),
            )
            is EditResult.Failure -> MultiStepResult(linked, if (repository.undo().isSuccess) 0 else 1)
        }
    }

    /** Creates a profile from [start]; one repository write. */
    fun create(repository: ConfigRepository, name: String, start: ProfileStart): EditResult<String> = when (start) {
        ProfileStart.Empty -> repository.createProfile(name, AppConfig())
        is ProfileStart.FromApp -> repository.createProfileFromApp(name, start.packageName, start.link)
        ProfileStart.FromDefaults -> repository.createProfile(name, repository.config.value.defaultConfig ?: AppConfig())
    }
}
