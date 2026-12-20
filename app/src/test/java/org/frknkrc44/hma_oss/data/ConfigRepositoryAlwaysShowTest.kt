package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.AppConfigEdits.materializeProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigRepositoryAlwaysShowTest {

    private fun repository(writable: Boolean = true): Pair<ConfigRepository, FakeConfigStore> {
        val store = FakeConfigStore(
            JsonConfig(
                profiles = mutableMapOf(PROFILE to AppConfig(applyPresets = mutableSetOf("root_apps"))),
                scope = mutableMapOf(
                    HIDE_APP to AppConfig(
                        extraAppList = mutableSetOf(GMS, "com.hidden"),
                        extraOppositeAppList = mutableSetOf(STORE),
                    ),
                    SHOW_ONLY_APP to AppConfig(useWhitelist = true, extraOppositeAppList = mutableSetOf(GMS)),
                    LINKED_APP to materializeProfile(PROFILE, AppConfig(applyPresets = mutableSetOf("root_apps"))),
                ),
            ),
        )
        return ConfigRepository(store, isWritable = { writable }) to store
    }

    private fun app(repo: ConfigRepository, pkg: String) = repo.config.value.scope.getValue(pkg)

    @Test
    fun `hide mode moves packages from Also hide to Always show and reports new ones`() {
        val (repo, _) = repository()
        val result = repo.addToAlwaysShow(HIDE_APP, listOf(GMS, STORE, GSF)) as EditResult.Success
        assertEquals(setOf(GMS, GSF), result.value)
        val app = app(repo, HIDE_APP)
        assertEquals(setOf("com.hidden"), app.alsoHide)
        assertEquals(setOf(STORE, GMS, GSF), app.alwaysShow)
        // Raw mapping in hide mode
        assertEquals(setOf(STORE, GMS, GSF), app.extraOppositeAppList)
    }

    @Test
    fun `show-only mode writes the raw lists the other way round`() {
        val (repo, _) = repository()
        repo.addToAlwaysShow(SHOW_ONLY_APP, listOf(GMS)) as EditResult.Success
        val app = app(repo, SHOW_ONLY_APP)
        assertEquals(setOf(GMS), app.extraAppList)
        assertEquals(emptySet<String>(), app.extraOppositeAppList)
    }

    @Test
    fun `can be undone in one step`() {
        val (repo, store) = repository()
        val before = store.read()
        repo.addToAlwaysShow(HIDE_APP, listOf(GMS)) as EditResult.Success
        assertTrue(repo.undo() is EditResult.Success)
        assertEquals(before, store.read())
    }

    @Test
    fun `nothing changes when every package is already shown`() {
        val (repo, _) = repository()
        val result = repo.addToAlwaysShow(HIDE_APP, listOf(STORE)) as EditResult.Success
        assertFalse(result.changed)
        assertEquals(emptySet<String>(), result.value)
        assertFalse(repo.canUndo.value)
    }

    @Test
    fun `detaches linked apps and fails when read-only or not restricted`() {
        val (repo, _) = repository()
        val linked = repo.addToAlwaysShow(LINKED_APP, listOf(GMS)) as EditResult.Success
        assertEquals(setOf(LINKED_APP), linked.detachedFromProfile)
        assertEquals(null, app(repo, LINKED_APP).profile)

        assertTrue(repo.addToAlwaysShow("com.example.unknown", listOf(GMS)) is EditResult.Failure)

        val (readOnly, store) = repository(writable = false)
        val before = store.read()
        assertEquals(EditResult.Failure(ConfigError.ReadOnly), readOnly.addToAlwaysShow(HIDE_APP, listOf(GMS)))
        assertEquals(before, store.read())
    }

    private companion object {
        const val HIDE_APP = "com.example.pay"
        const val SHOW_ONLY_APP = "com.example.bank"
        const val LINKED_APP = "com.example.linked"
        const val PROFILE = "Strict"
        const val GMS = "com.google.android.gms"
        const val GSF = "com.google.android.gsf"
        const val STORE = "com.android.vending"
    }
}
