package org.frknkrc44.hma_oss.ui.redesign.appdetail

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigObjectKind
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyChange
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.FakeConfigStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailEditorTest {

    private fun config() = JsonConfig(
        templates = mutableMapOf(
            "Banks" to JsonConfig.Template(false, setOf("x.bank")),
            "Games" to JsonConfig.Template(false, setOf("x.game")),
            "Allowed" to JsonConfig.Template(true, setOf("x.allowed")),
        ),
        profiles = mutableMapOf(
            "Strict" to AppConfig(applyTemplates = mutableSetOf("Banks")),
        ),
        scope = mutableMapOf(
            "p.plain" to AppConfig(applyTemplates = mutableSetOf("Banks")),
            "p.linked" to AppConfig(applyTemplates = mutableSetOf("Banks"), profile = "Strict"),
        ),
        defaultConfig = AppConfig(applyTemplates = mutableSetOf("Banks"), profile = "Strict"),
    )

    private val store = FakeConfigStore(config())
    private val repository = ConfigRepository(store, appPresetNames = { setOf("root_apps", "xposed") })

    private fun editor(target: DetailTarget) = DetailEditor(repository, target)

    private fun <T> EditResult<T>.success(): EditResult.Success<T> {
        assertTrue("Expected success but was $this", this is EditResult.Success)
        return this as EditResult.Success<T>
    }

    @Test
    fun `fromArgs needs exactly one target`() {
        assertEquals(DetailTarget.App("p"), DetailTarget.fromArgs("p", null, false))
        assertEquals(DetailTarget.Profile("Strict"), DetailTarget.fromArgs(null, "Strict", false))
        assertEquals(DetailTarget.Defaults, DetailTarget.fromArgs(null, null, true))
        assertNull(DetailTarget.fromArgs(null, null, false))
        assertNull(DetailTarget.fromArgs("p", "Strict", false))
        assertNull(DetailTarget.fromArgs("p", null, true))
    }

    @Test
    fun `body follows the target`() {
        val cfg = config()
        assertEquals(setOf("Banks"), DetailTarget.App("p.plain").bodyOf(cfg)?.applyTemplates)
        assertNull(DetailTarget.App("p.none").bodyOf(cfg))
        assertEquals("Strict", DetailTarget.Defaults.bodyOf(cfg)?.profile)
        assertEquals(setOf("Banks"), DetailTarget.Profile("Strict").bodyOf(cfg)?.applyTemplates)
        assertFalse(DetailTarget.Profile("Strict").supportsProfileLink)
    }

    @Test
    fun `app edits go through the repository and detach linked apps`() {
        val result = editor(DetailTarget.App("p.linked")).setMode(true).success()
        assertEquals(setOf("p.linked"), result.detachedFromProfile)
        val app = repository.config.value.scope.getValue("p.linked")
        assertTrue(app.useWhitelist)
        assertTrue(app.applyTemplates.isEmpty())
        assertNull(app.profile)
    }

    @Test
    fun `editing linked defaults unlinks them`() {
        val result = editor(DetailTarget.Defaults).edit { it.excludeSystemApps = false }.success()
        assertEquals("Strict", result.value.unlinkedFrom)
        val defaults = repository.config.value.defaultConfig!!
        assertNull(defaults.profile)
        assertFalse(defaults.excludeSystemApps)
        assertEquals(setOf("Banks"), defaults.applyTemplates)
    }

    @Test
    fun `mode change on a draft drops incompatible lists and keeps extra list meaning`() {
        repository.setDefaultConfig(AppConfig(applyTemplates = mutableSetOf("Banks"), extraAppList = mutableSetOf("x.hidden")))
        val editor = editor(DetailTarget.Defaults)
        val preview = editor.previewMode(true).success().value
        assertEquals(setOf("Banks"), preview.removedLists)
        assertTrue(preview.needsConfirmation)

        editor.setMode(true).success()
        val defaults = repository.config.value.defaultConfig!!
        assertTrue(defaults.useWhitelist)
        assertTrue(defaults.applyTemplates.isEmpty())
        assertEquals(setOf("x.hidden"), defaults.alsoHide)
    }

    @Test
    fun `profile edits rewrite linked apps and defaults`() {
        val result = editor(DetailTarget.Profile("Strict")).setExtraLists(setOf("x.extra"), emptySet()).success()
        assertEquals(setOf("p.linked"), result.value.syncedApps)
        assertTrue(result.value.syncedDefaults)

        val cfg = repository.config.value
        assertEquals(setOf("x.extra"), cfg.profiles.getValue("Strict").alsoHide)
        assertEquals(setOf("x.extra"), cfg.scope.getValue("p.linked").alsoHide)
        assertEquals("Strict", cfg.scope.getValue("p.linked").profile)
        assertEquals(setOf("x.extra"), cfg.defaultConfig!!.alsoHide)
        assertTrue(cfg.scope.getValue("p.plain").alsoHide.isEmpty())
    }

    @Test
    fun `draft targets reject an app in both extra lists`() {
        val result = editor(DetailTarget.Profile("Strict")).setExtraLists(setOf("x.a"), setOf("x.a", "x.b"))
        assertEquals(EditResult.Failure(ConfigError.ConflictingExtraLists(setOf("x.a"))), result)
    }

    @Test
    fun `missing profile fails without writing`() {
        val writes = store.writes
        val result = editor(DetailTarget.Profile("Gone")).edit { it.excludeSystemApps = false }
        assertEquals(EditResult.Failure(ConfigError.NotFound(ConfigObjectKind.PROFILE, "Gone")), result)
        assertEquals(writes, store.writes)
    }

    @Test
    fun `setLists appends new lists and changes lists and smart lists in one undo step`() {
        val editor = editor(DetailTarget.App("p.plain"))
        editor.setLists(listOf("Banks", "Games"), emptySet()).success()
        assertEquals(listOf("Banks", "Games"), repository.config.value.scope.getValue("p.plain").applyTemplates.toList())

        editor.setLists(listOf("Games"), setOf("root_apps")).success()
        val app = repository.config.value.scope.getValue("p.plain")
        assertEquals(setOf("Games"), app.applyTemplates)
        assertEquals(setOf("root_apps"), app.applyPresets)

        repository.undo()
        val restored = repository.config.value.scope.getValue("p.plain")
        assertEquals(listOf("Banks", "Games"), restored.applyTemplates.toList())
        assertTrue(restored.applyPresets.isEmpty())
    }

    @Test
    fun `setLists without changes saves nothing`() {
        val writes = store.writes
        val result = editor(DetailTarget.App("p.plain")).setLists(listOf("Banks"), emptySet()).success()
        assertFalse(result.changed)
        assertEquals(writes, store.writes)
    }

    @Test
    fun `restrict and unrestrict an app, turn defaults on and off`() {
        val app = editor(DetailTarget.App("p.new"))
        app.enable().success()
        // New apps start from the defaults, which are linked to Strict
        assertEquals("Strict", repository.config.value.scope.getValue("p.new").profile)
        app.disable().success()
        assertFalse("p.new" in repository.config.value.scope)

        val defaults = editor(DetailTarget.Defaults)
        defaults.disable().success()
        assertNull(repository.config.value.defaultConfig)
        defaults.enable().success()
        assertEquals(AppConfig(), repository.config.value.defaultConfig)
    }

    @Test
    fun `defaults link, detect out of sync, re-apply and unlink`() {
        val editor = editor(DetailTarget.Defaults)
        assertFalse(editor.isOutOfSync(repository.config.value))

        store.externalEdit { it.defaultConfig!!.applyTemplates.add("Games") }
        repository.refresh()
        assertTrue(editor.isOutOfSync(repository.config.value))

        editor.reapplyProfile().success()
        assertFalse(editor.isOutOfSync(repository.config.value))
        assertEquals(setOf("Banks"), repository.config.value.defaultConfig!!.applyTemplates)

        editor.detach().success()
        assertNull(repository.config.value.defaultConfig!!.profile)
        editor.linkProfile("Strict").success()
        assertEquals("Strict", repository.config.value.defaultConfig!!.profile)
    }

    @Test
    fun `saving defaults as a profile takes two undo steps`() {
        repository.setDefaultConfig(AppConfig(applyPresets = mutableSetOf("xposed")))
        val result = editor(DetailTarget.Defaults).saveAsProfile("  Mine ").success()
        assertEquals(2, result.value.undoSteps)
        assertEquals("Mine", result.value.value)
        val cfg = repository.config.value
        assertEquals(setOf("xposed"), cfg.profiles.getValue("Mine").applyPresets)
        assertEquals("Mine", cfg.defaultConfig!!.profile)

        repository.undo()
        repository.undo()
        assertFalse("Mine" in repository.config.value.profiles)
    }

    @Test
    fun `saving an app as a profile links it`() {
        val result = editor(DetailTarget.App("p.plain")).saveAsProfile("Copy").success()
        assertEquals(1, result.value.undoSteps)
        assertEquals("Copy", repository.config.value.scope.getValue("p.plain").profile)
        assertEquals(
            ConfigError.DuplicateName("Copy"),
            editor(DetailTarget.App("p.plain")).validateProfileName("Copy"),
        )
    }

    @Test
    fun `fromArgs builds the bulk target from distinct packages`() {
        assertEquals(DetailTarget.Bulk(listOf("a", "b")), DetailTarget.fromArgs(null, null, false, arrayOf("a", "b", "a")))
        assertNull(DetailTarget.fromArgs(null, null, false, emptyArray()))
        assertNull(DetailTarget.fromArgs("p", null, false, arrayOf("a")))
        assertFalse(DetailTarget.Bulk(listOf("a")).supportsProfileLink)
    }

    @Test
    fun `bulk edits change only the draft until applied`() {
        val draft = MutableStateFlow(AppConfig())
        val editor = DetailEditor(repository, DetailTarget.Bulk(listOf("p.plain", "p.new")), draft)

        val edit = editor.setLists(listOf("Banks"), listOf("root_apps")).success()
        assertEquals(0, edit.value.undoSteps)
        assertTrue(edit.changed)
        assertEquals(setOf("Banks"), draft.value.applyTemplates)
        assertFalse(editor.setLists(listOf("Banks"), listOf("root_apps")).success().changed)
        editor.setMode(true).success()
        assertTrue(draft.value.useWhitelist)
        assertEquals(emptySet<String>(), draft.value.applyTemplates)
        assertEquals(0, store.writes)
        assertFalse(repository.canUndo.value)

        val preview = editor.previewBulk()!!
        assertEquals(setOf("p.new"), preview.newApps)
        assertEquals(setOf("p.plain"), preview.alreadyRestricted)

        val applied = editor.applyBulk(CopyMode.REPLACE, excluded = setOf("p.plain")).success()
        assertEquals(CopyChange(setOf("p.new"), emptySet(), emptyMap()), applied.value.value)
        assertEquals(draft.value, repository.config.value.scope["p.new"])
        assertEquals(setOf("Banks"), repository.config.value.scope.getValue("p.plain").applyTemplates)
        assertEquals(1, store.writes)
    }

    @Test
    fun `bulk draft starts from the shared setup only when every app has it`() {
        val cfg = config().apply {
            scope["p.twin"] = AppConfig(applyTemplates = mutableSetOf("Banks"))
        }
        assertEquals(AppConfig(applyTemplates = mutableSetOf("Banks")), DetailLogic.bulkInitialDraft(cfg, listOf("p.plain", "p.twin")))
        // A profile link is ignored when comparing and never copied into the draft
        assertEquals(AppConfig(applyTemplates = mutableSetOf("Banks")), DetailLogic.bulkInitialDraft(cfg, listOf("p.plain", "p.linked")))
        assertEquals(AppConfig(), DetailLogic.bulkInitialDraft(cfg, listOf("p.plain", "p.unrestricted")))
        cfg.scope.getValue("p.twin").excludeSystemApps = false
        assertEquals(AppConfig(), DetailLogic.bulkInitialDraft(cfg, listOf("p.plain", "p.twin")))
    }
}
