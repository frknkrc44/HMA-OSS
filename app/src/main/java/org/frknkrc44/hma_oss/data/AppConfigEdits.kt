package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig

/**
 * Pure helpers on [AppConfig] shared by [ConfigRepository] and editors that keep a draft
 * (e.g. the profile editor).
 *
 * ### Extra list mapping
 * The raw fields depend on the mode, mirroring `HMAService.shouldHideInt`
 * (`extraAppList` → hidden when `!useWhitelist`, `extraOppositeAppList` → hidden when `useWhitelist`)
 * and the current app settings screen labels:
 *
 * | Mode                    | `extraAppList`        | `extraOppositeAppList` |
 * |-------------------------|-----------------------|------------------------|
 * | Hide (blacklist)        | Also hide (invisible) | Always show (visible)  |
 * | Show only (whitelist)   | Always show (visible) | Also hide (invisible)  |
 *
 * Switching the mode swaps both raw lists (current behavior), so every package keeps its meaning.
 */
object AppConfigEdits {
    fun AppConfig.deepCopy(): AppConfig = AppConfig.parse(toString())

    fun JsonConfig.deepCopy(): JsonConfig = JsonConfig.parse(toString())

    /** Packages always hidden from the app, regardless of lists. */
    val AppConfig.alsoHide: Set<String>
        get() = if (useWhitelist) extraOppositeAppList else extraAppList

    /** Packages always visible to the app, unless the service protects them anyway. */
    val AppConfig.alwaysShow: Set<String>
        get() = if (useWhitelist) extraAppList else extraOppositeAppList

    fun AppConfig.setExtraLists(alsoHide: Collection<String>, alwaysShow: Collection<String>) {
        if (useWhitelist) {
            extraOppositeAppList = alsoHide.toMutableSet()
            extraAppList = alwaysShow.toMutableSet()
        } else {
            extraAppList = alsoHide.toMutableSet()
            extraOppositeAppList = alwaysShow.toMutableSet()
        }
    }

    /**
     * Lists that would be dropped when switching to [useWhitelist]: lists whose type differs
     * from the new mode and lists that no longer exist.
     */
    fun AppConfig.listsIncompatibleWith(
        useWhitelist: Boolean,
        templates: Map<String, JsonConfig.Template>,
    ): Set<String> = applyTemplates.filterTo(linkedSetOf()) { templates[it]?.isWhitelist != useWhitelist }

    /**
     * Switches the mode in place: drops incompatible lists and swaps the raw extra lists.
     *
     * @return the dropped lists; empty when the mode is unchanged
     */
    fun AppConfig.applyMode(
        useWhitelist: Boolean,
        templates: Map<String, JsonConfig.Template>,
    ): Set<String> {
        if (this.useWhitelist == useWhitelist) return emptySet()

        val removed = listsIncompatibleWith(useWhitelist, templates)
        applyTemplates.removeAll(removed)

        val oldExtra = extraAppList
        extraAppList = extraOppositeAppList
        extraOppositeAppList = oldExtra
        this.useWhitelist = useWhitelist

        return removed
    }

    /**
     * Unions the set-valued fields of [source] into this config, keeping this config's mode
     * and scalar fields.
     *
     * Lists are restricted to the ones compatible with this config's mode; extra lists are
     * merged by meaning (Also hide / Always show), and this config wins on conflicts.
     * Setting overrides of [source] are added unless this config already overrides the same
     * setting in the same database.
     *
     * @return lists of [source] that were skipped because of mode
     */
    fun AppConfig.mergeFrom(
        source: AppConfig,
        templates: Map<String, JsonConfig.Template>,
    ): Set<String> {
        val compatible = source.applyTemplates.filter { templates[it]?.isWhitelist == useWhitelist }
        val skipped = source.applyTemplates.toSet() - compatible.toSet()
        applyTemplates.addAll(compatible)
        applyPresets.addAll(source.applyPresets)
        applySettingTemplates.addAll(source.applySettingTemplates)
        applySettingsPresets.addAll(source.applySettingsPresets)

        val ownHide = alsoHide.toSet()
        val ownShow = alwaysShow.toSet()
        val hide = ownHide + (source.alsoHide - ownShow)
        val show = ownShow + (source.alwaysShow - ownHide) - hide
        setExtraLists(hide, show)

        val ownKeys = extraSettings.settingsList.mapTo(hashSetOf()) { it.name to it.database }
        source.extraSettings.settingsList.forEach {
            if (ownKeys.add(it.name to it.database)) extraSettings.settingsList.add(it)
        }

        restrictedZygotePermissions = (restrictedZygotePermissions + source.restrictedZygotePermissions).distinct()

        return skipped
    }

    /**
     * Whether two configs describe the same setup, ignoring the [AppConfig.profile] link.
     *
     * Uses data class equality (sets compare by content) instead of serialized JSON, which
     * would depend on insertion order.
     */
    fun AppConfig.sameSetupAs(other: AppConfig): Boolean = normalized() == other.normalized()

    private fun AppConfig.normalized() = copy(
        profile = null,
        restrictedZygotePermissions = restrictedZygotePermissions.distinct().sorted(),
    )

    /** A fresh, materialized copy of [body] linked to [profileName]. */
    fun materializeProfile(profileName: String, body: AppConfig): AppConfig =
        body.deepCopy().apply { profile = profileName }
}
