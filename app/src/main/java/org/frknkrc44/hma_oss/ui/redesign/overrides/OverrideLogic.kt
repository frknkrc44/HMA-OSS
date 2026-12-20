package org.frknkrc44.hma_oss.ui.redesign.overrides

import androidx.annotation.StringRes
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.appdetail.EditInfo
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

/** Settings table a [ReplacementItem] applies to (`ReplacementItem.database`). */
enum class OverrideDatabase(val key: String, @param:StringRes val label: Int) {
    GLOBAL(Constants.SETTINGS_GLOBAL, R.string.overrides_db_global),
    SECURE(Constants.SETTINGS_SECURE, R.string.overrides_db_secure),
    SYSTEM(Constants.SETTINGS_SYSTEM, R.string.overrides_db_system),
    ;

    companion object {
        fun fromKey(key: String?): OverrideDatabase? = entries.firstOrNull { it.key == key }
    }
}

/** How the value of an override is shown. */
sealed interface OverrideValue {
    /** `value == null`: apps see the setting as not set. */
    data object NotSet : OverrideValue

    /** An empty string. */
    data object Empty : OverrideValue

    /** Built-in item whose value is computed by the module at runtime (`connectToHook`). */
    data object Dynamic : OverrideValue

    data class Text(val value: String) : OverrideValue
}

/**
 * Editable state of the override editor sheet.
 *
 * @param database null until the user chooses one (new custom overrides start without a table,
 * like the legacy editor)
 * @param notSet the override reports the setting as not set (`value == null`)
 */
data class OverrideDraft(
    val database: OverrideDatabase?,
    val key: String,
    val value: String,
    val notSet: Boolean,
)

enum class OverrideDraftError {
    MissingDatabase,
    BlankKey,

    /** Another entry of the same set already overrides this key in this table. */
    Duplicate,
}

/** One shared set row in the Library. */
data class OverrideSetSummary(val name: String, val itemCount: Int, val usage: Usage)

/** One built-in set row in the Library. */
data class BuiltInSetSummary(val name: String, val itemCount: Int, val usage: Usage)

object OverrideLogic {

    /** Snackbar parts after editing the overrides of the defaults or a profile. */
    fun ownerEditSuffix(info: EditInfo?): List<UiText> = buildList {
        if (info == null) return@buildList
        if (info.syncedApps.isNotEmpty()) {
            add(UiText.Plural(R.plurals.app_detail_msg_synced, info.syncedApps.size, listOf(info.syncedApps.size)))
        }
        if (info.syncedDefaults) add(UiText.Res(R.string.app_detail_msg_defaults_synced))
        info.unlinkedFrom?.let { add(UiText.Res(R.string.app_detail_msg_defaults_unlinked, listOf(it))) }
    }

    /** Overrides are identified by key and table: the service looks them up that way. */
    fun sameSetting(a: ReplacementItem, b: ReplacementItem): Boolean = a.name == b.name && a.database == b.database

    /** [builtIn] items with `connectToHook` get their value from the module at runtime. */
    fun valueOf(item: ReplacementItem, builtIn: Boolean = false): OverrideValue {
        val value = item.value
        return when {
            builtIn && item.connectToHook -> OverrideValue.Dynamic
            value == null -> OverrideValue.NotSet
            value.isEmpty() -> OverrideValue.Empty
            else -> OverrideValue.Text(value)
        }
    }

    fun valueText(value: OverrideValue): UiText? = when (value) {
        OverrideValue.NotSet -> UiText.Res(R.string.overrides_not_set)
        OverrideValue.Empty -> UiText.Res(R.string.overrides_value_empty)
        OverrideValue.Dynamic -> UiText.Res(R.string.overrides_value_dynamic)
        is OverrideValue.Text -> null
    }

    /** Draft for editing [item]; a blank draft without table when null. */
    fun draftOf(item: ReplacementItem?): OverrideDraft = if (item == null) {
        OverrideDraft(database = null, key = "", value = "", notSet = false)
    } else {
        OverrideDraft(
            database = OverrideDatabase.fromKey(item.database),
            key = item.name,
            value = item.value.orEmpty(),
            notSet = item.value == null,
        )
    }

    /**
     * Validates [draft] against the other entries of its set.
     *
     * @param original the entry being edited (not a duplicate of itself); null when adding
     */
    fun validate(draft: OverrideDraft, items: Collection<ReplacementItem>, original: ReplacementItem?): OverrideDraftError? {
        val database = draft.database ?: return OverrideDraftError.MissingDatabase
        val key = draft.key.trim()
        if (key.isEmpty()) return OverrideDraftError.BlankKey
        val duplicate = items.any { it.name == key && it.database == database.key && (original == null || !sameSetting(it, original)) }
        return if (duplicate) OverrideDraftError.Duplicate else null
    }

    /**
     * The entry saved for a valid [draft]. The key is trimmed; the value is kept as typed (an
     * empty value is allowed and differs from "not set", like the legacy editor).
     */
    fun toItem(draft: OverrideDraft, original: ReplacementItem?): ReplacementItem {
        val database = requireNotNull(draft.database) { "database not chosen" }
        val value = if (draft.notSet) null else draft.value
        val name = draft.key.trim()
        return original?.copy(name = name, value = value, database = database.key)
            ?: ReplacementItem(name = name, value = value, database = database.key)
    }

    /** Replaces [original] (or an entry for the same setting) in place, else appends [item]. */
    fun upsert(items: List<ReplacementItem>, original: ReplacementItem?, item: ReplacementItem): List<ReplacementItem> {
        val index = original?.let { o -> items.indexOfFirst { sameSetting(it, o) } }?.takeIf { it >= 0 }
            ?: items.indexOfFirst { sameSetting(it, item) }
        return if (index >= 0) {
            items.toMutableList().apply { set(index, item) }.distinctBy { it.name to it.database }
        } else {
            items + item
        }
    }

    fun remove(items: List<ReplacementItem>, item: ReplacementItem): List<ReplacementItem> =
        items.filterNot { sameSetting(it, item) }

    /** The entry of [items] for the same setting as [item], if any (quick add edits it instead). */
    fun existingMatch(items: Collection<ReplacementItem>, item: ReplacementItem): ReplacementItem? =
        items.firstOrNull { sameSetting(it, item) }

    /**
     * Setting names matching [query] (case-insensitive): names starting with it first, then names
     * containing it, each in their original order. An exact match is not suggested again.
     */
    fun suggestions(all: List<String>, query: String, limit: Int = SUGGESTION_LIMIT): List<String> =
        matching(all, query).filter { it != query.trim() }.take(limit)

    fun matching(all: List<String>, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return all
        val (prefix, other) = all.filter { it.contains(q, ignoreCase = true) }.partition { it.startsWith(q, ignoreCase = true) }
        return prefix + other
    }

    fun sharedUsage(config: JsonConfig, name: String): Usage = usageOf(config) { name in it.applySettingTemplates }

    fun builtInUsage(config: JsonConfig, name: String): Usage = usageOf(config) { name in it.applySettingsPresets }

    private fun usageOf(config: JsonConfig, uses: (AppConfig) -> Boolean) = Usage(
        apps = config.scope.filterValues(uses).keys.toSet(),
        profiles = config.profiles.filterValues(uses).keys.toSet(),
        defaultConfig = config.defaultConfig?.let(uses) ?: false,
    )

    fun sharedSummaries(config: JsonConfig, order: Comparator<String> = String.CASE_INSENSITIVE_ORDER): List<OverrideSetSummary> =
        config.settingsTemplates.entries
            .map { (name, set) -> OverrideSetSummary(name, set.settingsList.size, sharedUsage(config, name)) }
            .sortedWith(compareBy(order) { it.name })

    /** Built-in sets in [names] order with their item counts from [itemCount]. */
    fun builtInSummaries(config: JsonConfig, names: Collection<String>, itemCount: (String) -> Int): List<BuiltInSetSummary> =
        names.map { BuiltInSetSummary(it, itemCount(it), builtInUsage(config, it)) }

    /** "3 settings · used by 2 apps · in 1 profile". */
    fun sharedSubtitle(summary: OverrideSetSummary): List<UiText> = buildList {
        add(settingsCount(summary.itemCount))
        addAll(usageSubtitle(summary.usage))
    }

    /** "Built-in · 2 settings · used by 1 app". */
    fun builtInSubtitle(summary: BuiltInSetSummary): List<UiText> = buildList {
        add(UiText.Res(R.string.overrides_builtin))
        add(settingsCount(summary.itemCount))
        if (summary.usage.apps.isNotEmpty()) {
            add(UiText.Plural(R.plurals.library_used_by_apps, summary.usage.apps.size, listOf(summary.usage.apps.size)))
        }
    }

    private fun usageSubtitle(usage: Usage): List<UiText> = buildList {
        val apps = usage.apps.size
        if (apps > 0) {
            add(UiText.Plural(R.plurals.library_used_by_apps, apps, listOf(apps)))
        } else if (usage.profiles.isEmpty() && !usage.defaultConfig) {
            add(UiText.Res(R.string.library_not_used))
        }
        val profiles = usage.profiles.size
        if (profiles > 0) add(UiText.Plural(R.plurals.library_in_profiles, profiles, listOf(profiles)))
        if (usage.defaultConfig) add(UiText.Res(R.string.library_in_defaults))
    }

    fun settingsCount(count: Int): UiText = UiText.Plural(R.plurals.overrides_count_settings, count, listOf(count))

    /** Snackbar parts after "Used by" of a shared set was edited. */
    fun usersChangeMessage(setName: String, users: Int, created: Int): List<UiText> = buildList {
        add(UiText.Plural(R.plurals.library_users_saved, users, listOf(users, setName)))
        if (created > 0) add(UiText.Plural(R.plurals.library_users_created, created, listOf(created)))
    }

    const val SUGGESTION_LIMIT = 6
}
