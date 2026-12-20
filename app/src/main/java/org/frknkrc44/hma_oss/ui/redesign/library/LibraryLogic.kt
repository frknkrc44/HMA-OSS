package org.frknkrc44.hma_oss.ui.redesign.library

import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.data.UsersChange
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.frknkrc44.hma_oss.ui.redesign.shell.toUiText
import java.text.Collator

/** One row of "Your lists". */
data class ListSummary(
    val name: String,
    val isWhitelist: Boolean,
    val memberCount: Int,
    val usage: Usage,
)

/**
 * One row of "Smart lists".
 *
 * @param detected detected apps that are not in "Never include"; null while unknown
 * (not loaded yet, or the service is not running)
 */
data class SmartListSummary(val name: String, val detected: Int?)

/**
 * An app shown in a list detail.
 *
 * @param installed false when the package is not installed (or unknown while apps load)
 */
data class MemberRow(
    val packageName: String,
    val label: String,
    val installed: Boolean,
    val restricted: Boolean = false,
    val profileName: String? = null,
    val isSystem: Boolean = false,
)

/** A detected member of a smart list. @param included false when it is in "Never include" */
data class SmartMemberRow(val member: MemberRow, val included: Boolean)

/** Result of "Compare with…". */
data class ListComparison(
    val otherName: String,
    val otherIsWhitelist: Boolean,
    val onlyInThis: List<MemberRow>,
    val onlyInOther: List<MemberRow>,
    val inBoth: List<MemberRow>,
)

/** One-off events of the Library screens; messages are joined with " · ". */
sealed interface LibraryEvent {
    /**
     * Report an edit with Undo.
     *
     * @param onUndone runs after a successful undo (e.g. restore a renamed list's old name)
     * @param navigateUpIfKept leave the screen once the change is kept (deleted list)
     * @param navigateUpIfUndone leave the screen once the change is undone (created list)
     */
    data class Edit(
        val result: EditResult<*>,
        val message: List<UiText>,
        val onUndone: (() -> Unit)? = null,
        val navigateUpIfKept: Boolean = false,
        val navigateUpIfUndone: Boolean = false,
    ) : LibraryEvent

    data class Error(val error: ConfigError) : LibraryEvent

    data class Message(val message: UiText) : LibraryEvent

    /** Open the detail of a list that was just created; its Undo snackbar waits in [LibraryHandoff]. */
    data class OpenList(val name: String, val isWhitelist: Boolean) : LibraryEvent
}

object LibraryLogic {

    /** Locale-aware, case-insensitive order for names and labels. */
    fun defaultCollator(): Comparator<String> {
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        return Comparator { a, b -> collator.compare(a, b) }
    }

    /** Where list [name] is referenced in [config]. Same rules as `ConfigRepository.listUsage`. */
    fun listUsage(config: JsonConfig, name: String): Usage = Usage(
        apps = config.scope.filterValues { name in it.applyTemplates }.keys.toSet(),
        profiles = config.profiles.filterValues { name in it.applyTemplates }.keys.toSet(),
        defaultConfig = config.defaultConfig?.applyTemplates?.contains(name) ?: false,
    )

    fun listSummaries(config: JsonConfig, order: Comparator<String> = String.CASE_INSENSITIVE_ORDER): List<ListSummary> =
        config.templates.entries
            .map { (name, list) -> ListSummary(name, list.isWhitelist, list.appList.size, listUsage(config, name)) }
            .sortedWith(compareBy(order) { it.name })

    /** Subtitle parts of a list row: "Hide list · 7 apps · used by 3 apps · in 1 profile". */
    fun listSubtitle(summary: ListSummary): List<UiText> = buildList {
        add(typeLabel(summary.isWhitelist))
        add(UiText.Plural(R.plurals.library_count_apps, summary.memberCount, listOf(summary.memberCount)))
        val apps = summary.usage.apps.size
        if (apps > 0) {
            add(UiText.Plural(R.plurals.library_used_by_apps, apps, listOf(apps)))
        } else if (summary.usage.profiles.isEmpty() && !summary.usage.defaultConfig) {
            add(UiText.Res(R.string.library_not_used))
        }
        val profiles = summary.usage.profiles.size
        if (profiles > 0) add(UiText.Plural(R.plurals.library_in_profiles, profiles, listOf(profiles)))
        if (summary.usage.defaultConfig) add(UiText.Res(R.string.library_in_defaults))
    }

    fun typeLabel(isWhitelist: Boolean): UiText =
        UiText.Res(if (isWhitelist) R.string.library_type_allow else R.string.library_type_hide)

    /**
     * Smart list rows in [names] order; [members] holds the detected packages per smart list
     * (null = unknown). Packages in "Never include" are not counted, like the service ignores them.
     */
    fun smartListSummaries(
        names: Collection<String>,
        members: Map<String, List<String>?>,
        neverInclude: Set<String>,
    ): List<SmartListSummary> = names.map { name ->
        SmartListSummary(name, members[name]?.count { it !in neverInclude })
    }

    /** Installed apps first, then by label. */
    fun memberRows(
        packages: Collection<String>,
        rows: Map<String, AppRowUi>?,
        order: Comparator<String> = String.CASE_INSENSITIVE_ORDER,
    ): List<MemberRow> = packages
        .map { pkg ->
            val row = rows?.get(pkg)
            MemberRow(
                packageName = pkg,
                label = row?.label ?: pkg,
                // Unknown while the installed apps are still loading: don't mark anything
                installed = rows == null || row != null,
                restricted = row?.restricted ?: false,
                profileName = row?.profileName,
                isSystem = row?.isSystem ?: false,
            )
        }
        .sortedWith(compareByDescending<MemberRow> { it.installed }.then(compareBy(order) { it.label }).thenBy { it.packageName })

    fun smartMemberRows(
        packages: Collection<String>,
        neverInclude: Set<String>,
        rows: Map<String, AppRowUi>?,
        order: Comparator<String> = String.CASE_INSENSITIVE_ORDER,
    ): List<SmartMemberRow> = memberRows(packages.distinct(), rows, order).map { SmartMemberRow(it, it.packageName !in neverInclude) }

    fun compare(
        thisMembers: Set<String>,
        otherName: String,
        other: JsonConfig.Template,
        rows: Map<String, AppRowUi>?,
        order: Comparator<String> = String.CASE_INSENSITIVE_ORDER,
    ): ListComparison = ListComparison(
        otherName = otherName,
        otherIsWhitelist = other.isWhitelist,
        onlyInThis = memberRows(thisMembers - other.appList, rows, order),
        onlyInOther = memberRows(other.appList - thisMembers, rows, order),
        inBoth = memberRows(thisMembers intersect other.appList, rows, order),
    )

    /**
     * Inline error of a name field. A blank name is only reported after the user typed
     * ([touched]), so an empty new form doesn't start with an error.
     */
    fun nameFieldError(error: ConfigError?, touched: Boolean): UiText? = when {
        error == null -> null
        error == ConfigError.BlankName && !touched -> null
        else -> error.toUiText()
    }

    /** First free name of the form produced by [candidate] (1 = "X (copy)", 2 = "X (copy 2)", …). */
    fun copyName(existing: Set<String>, candidate: (Int) -> String): String {
        var n = 1
        while (true) {
            val name = candidate(n).trim()
            if (name !in existing) return name
            n++
        }
    }

    /** Snackbar parts after "Used by" was edited. */
    fun usersChangeMessage(listName: String, users: Int, change: UsersChange): List<UiText> = buildList {
        add(UiText.Plural(R.plurals.library_users_saved, users, listOf(users, listName)))
        if (change.created.isNotEmpty()) {
            add(UiText.Plural(R.plurals.library_users_created, change.created.size, listOf(change.created.size)))
        }
        if (change.incompatible.isNotEmpty()) {
            add(UiText.Plural(R.plurals.library_users_incompatible, change.incompatible.size, listOf(change.incompatible.size)))
        }
    }

    /** Where a deleted list is removed from, e.g. "3 apps, 1 profile". Empty when unused. */
    fun usageParts(usage: Usage): List<UiText> = buildList {
        if (usage.apps.isNotEmpty()) add(UiText.Plural(R.plurals.library_count_apps, usage.apps.size, listOf(usage.apps.size)))
        if (usage.profiles.isNotEmpty()) {
            add(UiText.Plural(R.plurals.library_count_profiles, usage.profiles.size, listOf(usage.profiles.size)))
        }
        if (usage.defaultConfig) add(UiText.Res(R.string.shell_title_defaults))
    }
}
