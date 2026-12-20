package org.frknkrc44.hma_oss.ui.redesign.overrides

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverrideLogicTest {

    private val adb = ReplacementItem("adb_enabled", "0", "global")
    private val mock = ReplacementItem("mock_location", "0", "secure")
    private val items = listOf(adb, mock)

    private fun draft(db: OverrideDatabase?, key: String, value: String = "1", notSet: Boolean = false) =
        OverrideDraft(db, key, value, notSet)

    @Test
    fun `database keys map to the three settings tables`() {
        assertEquals(OverrideDatabase.SECURE, OverrideDatabase.fromKey("secure"))
        assertEquals(listOf("global", "secure", "system"), OverrideDatabase.entries.map { it.key })
        assertNull(OverrideDatabase.fromKey("other"))
        assertNull(OverrideDatabase.fromKey(null))
    }

    @Test
    fun `a new draft has no table and editing keeps null as not set`() {
        assertEquals(draft(null, "", ""), OverrideLogic.draftOf(null))
        assertEquals(
            draft(OverrideDatabase.SECURE, "x", "", notSet = true),
            OverrideLogic.draftOf(ReplacementItem("x", null, "secure")),
        )
        assertEquals(draft(OverrideDatabase.GLOBAL, "adb_enabled", "0"), OverrideLogic.draftOf(adb))
    }

    @Test
    fun `validation requires a table and a key and rejects duplicates of other entries`() {
        assertEquals(OverrideDraftError.MissingDatabase, OverrideLogic.validate(draft(null, "k"), items, null))
        assertEquals(OverrideDraftError.BlankKey, OverrideLogic.validate(draft(OverrideDatabase.GLOBAL, "  "), items, null))
        assertEquals(OverrideDraftError.Duplicate, OverrideLogic.validate(draft(OverrideDatabase.GLOBAL, " adb_enabled "), items, null))
        // Same key in another table is a different setting
        assertNull(OverrideLogic.validate(draft(OverrideDatabase.SYSTEM, "adb_enabled"), items, null))
        // Editing an entry is not a duplicate of itself, but can't take another entry's setting
        assertNull(OverrideLogic.validate(draft(OverrideDatabase.GLOBAL, "adb_enabled", "1"), items, adb))
        assertEquals(OverrideDraftError.Duplicate, OverrideLogic.validate(draft(OverrideDatabase.SECURE, "mock_location"), items, adb))
    }

    @Test
    fun `saved items trim the key and distinguish empty from not set`() {
        assertEquals(ReplacementItem("k", null, "system"), OverrideLogic.toItem(draft(OverrideDatabase.SYSTEM, " k ", "typed", notSet = true), null))
        assertEquals(ReplacementItem("k", "", "global"), OverrideLogic.toItem(draft(OverrideDatabase.GLOBAL, "k", ""), null))
        val hooked = ReplacementItem("ime", "a", "secure", connectToHook = true)
        assertEquals(hooked.copy(value = "b"), OverrideLogic.toItem(draft(OverrideDatabase.SECURE, "ime", "b"), hooked))
    }

    @Test
    fun `upsert replaces the edited entry in place and appends new ones`() {
        val changed = ReplacementItem("adb_wifi_enabled", "0", "global")
        assertEquals(listOf(changed, mock), OverrideLogic.upsert(items, adb, changed))
        val added = ReplacementItem("new", "1", "system")
        assertEquals(items + added, OverrideLogic.upsert(items, null, added))
        // A quick add for an overridden setting replaces its value
        val again = mock.copy(value = "1")
        assertEquals(listOf(adb, again), OverrideLogic.upsert(items, null, again))
        assertEquals(listOf(mock), OverrideLogic.remove(items, adb.copy(value = "other")))
        assertEquals(mock, OverrideLogic.existingMatch(items, mock.copy(value = "x")))
    }

    @Test
    fun `values distinguish not set, empty, text and built-in runtime values`() {
        assertEquals(OverrideValue.NotSet, OverrideLogic.valueOf(ReplacementItem("a", null)))
        assertEquals(OverrideValue.Empty, OverrideLogic.valueOf(ReplacementItem("a", "")))
        assertEquals(OverrideValue.Text("0"), OverrideLogic.valueOf(adb))
        val hooked = ReplacementItem("ime", null, "secure", connectToHook = true)
        assertEquals(OverrideValue.NotSet, OverrideLogic.valueOf(hooked))
        assertEquals(OverrideValue.Dynamic, OverrideLogic.valueOf(hooked, builtIn = true))
        assertEquals(UiText.Res(R.string.overrides_not_set), OverrideLogic.valueText(OverrideValue.NotSet))
        assertNull(OverrideLogic.valueText(OverrideValue.Text("x")))
    }

    @Test
    fun `suggestions put prefix matches first and skip the exact key`() {
        val all = listOf("adb_enabled", "wifi_adb", "adb_wifi_enabled", "airplane_mode_on")
        assertEquals(listOf("adb_enabled", "adb_wifi_enabled", "wifi_adb"), OverrideLogic.suggestions(all, "ADB"))
        assertEquals(listOf("adb_enabled"), OverrideLogic.suggestions(all, "adb_", limit = 1))
        assertEquals(emptyList<String>(), OverrideLogic.suggestions(all, "airplane_mode_on"))
        assertEquals(all.take(2), OverrideLogic.suggestions(all, " ", limit = 2))
    }

    @Test
    fun `summaries count settings and usage`() {
        val config = JsonConfig(
            settingsTemplates = mutableMapOf(
                "b set" to JsonConfig.SettingsTemplate(mutableSetOf(adb, mock)),
                "A set" to JsonConfig.SettingsTemplate(mutableSetOf(adb)),
            ),
            profiles = mutableMapOf("P" to AppConfig(applySettingTemplates = mutableSetOf("A set"))),
            scope = mutableMapOf(
                "app" to AppConfig(applySettingTemplates = mutableSetOf("A set"), applySettingsPresets = mutableSetOf("dev")),
            ),
            defaultConfig = AppConfig(applySettingsPresets = mutableSetOf("dev")),
        )
        val shared = OverrideLogic.sharedSummaries(config)
        assertEquals(listOf("A set", "b set"), shared.map { it.name })
        assertEquals(Usage(setOf("app"), setOf("P")), shared[0].usage)
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.overrides_count_settings, 1, listOf(1)),
                UiText.Plural(R.plurals.library_used_by_apps, 1, listOf(1)),
                UiText.Plural(R.plurals.library_in_profiles, 1, listOf(1)),
            ),
            OverrideLogic.sharedSubtitle(shared[0]),
        )
        assertEquals(
            listOf(UiText.Plural(R.plurals.overrides_count_settings, 2, listOf(2)), UiText.Res(R.string.library_not_used)),
            OverrideLogic.sharedSubtitle(shared[1]),
        )

        val builtIn = OverrideLogic.builtInSummaries(config, listOf("dev", "ime")) { if (it == "dev") 7 else 3 }
        assertEquals(Usage(setOf("app"), defaultConfig = true), builtIn[0].usage)
        assertEquals(
            listOf(
                UiText.Res(R.string.overrides_builtin),
                UiText.Plural(R.plurals.overrides_count_settings, 3, listOf(3)),
            ),
            OverrideLogic.builtInSubtitle(builtIn[1]),
        )
    }

    @Test
    fun `users message mentions newly restricted apps`() {
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.library_users_saved, 2, listOf(2, "S")),
                UiText.Plural(R.plurals.library_users_created, 1, listOf(1)),
            ),
            OverrideLogic.usersChangeMessage("S", 2, 1),
        )
        assertEquals(1, OverrideLogic.usersChangeMessage("S", 0, 0).size)
    }
}
