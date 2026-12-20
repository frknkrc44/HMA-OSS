package org.frknkrc44.hma_oss.ui.redesign.picker

import androidx.compose.runtime.saveable.SaverScope
import org.frknkrc44.hma_oss.data.AppRowUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppPickerStateTest {

    private fun row(pkg: String, label: String = pkg, isSystem: Boolean = false, restricted: Boolean = false) =
        AppRowUi(
            packageName = pkg, label = label, isSystem = isSystem, restricted = restricted, useWhitelist = false,
            profileName = null, profileOutOfSync = false, listNames = emptyList(), smartListNames = emptyList(),
            settingTemplateNames = emptyList(), settingsPresetNames = emptyList(), alsoHideCount = 0,
            alwaysShowCount = 0, extraSettingCount = 0,
        )

    private val bank = row("com.example.bank", "Bank")
    private val wallet = row("com.example.wallet", "Wallet")
    private val game = row("org.games.chess", "Chess")
    private val settings = row("com.android.settings", "Settings", isSystem = true)
    private val phone = row("com.android.phone", "Phone", isSystem = true, restricted = true)
    private val rows = listOf(bank, wallet, game, settings, phone)

    private fun AppPickerState.visible(excluded: Set<String> = emptySet()) =
        visibleRows(rows, Locale.ROOT, excluded).map { it.packageName }

    @Test
    fun `search matches label or package case-insensitively`() {
        val state = AppPickerState(emptySet())
        assertEquals(listOf(bank.packageName), state.withQuery("  BAN ").visible())
        assertEquals(listOf(bank.packageName, wallet.packageName), state.withQuery("Com.Example").visible())
        assertEquals(listOf(game.packageName), state.withQuery("chess").visible())
    }

    @Test
    fun `search uses the given locale`() {
        val turkish = Locale.forLanguageTag("tr")
        val rows = listOf(row("a", "İstanbul"), row("b", "Ilık"))
        val state = AppPickerState(emptySet()).withQuery("ist")
        assertEquals(listOf("a"), state.visibleRows(rows, turkish).map { it.packageName })
    }

    private val systemOnly = AppTypes(user = false, system = true)
    private val bothTypes = AppTypes(user = true, system = true)

    @Test
    fun `type chips hide apps of a type that is off, even restricted ones, unless selected or touched`() {
        val state = AppPickerState(emptySet())
        assertEquals(listOf(bank, wallet, game).map { it.packageName }, state.visible())
        assertEquals(rows.map { it.packageName }, state.withTypes(bothTypes).visible())
        assertEquals(listOf(settings, phone).map { it.packageName }, state.withTypes(systemOnly).visible())
        assertTrue(settings.packageName in AppPickerState(setOf(settings.packageName)).visible())
        assertTrue(bank.packageName in AppPickerState(setOf(bank.packageName)).withTypes(systemOnly).visible())

        val selectedThenHidden = state.withTypes(bothTypes).toggle(settings.packageName).withTypes(AppTypes.DEFAULT)
        assertTrue(settings.packageName in selectedThenHidden.visible())
        // Deselecting keeps the row visible so it does not vanish under the finger.
        assertTrue(settings.packageName in selectedThenHidden.toggle(settings.packageName).visible())
    }

    @Test
    fun `selected filter combines with the type chips`() {
        val state = AppPickerState(setOf(bank.packageName, phone.packageName)).withFilter(AppPickerFilter.SELECTED)
        // Selected rows never disappear, whatever the type chips say.
        assertEquals(listOf(bank.packageName, phone.packageName), state.visible())
        assertEquals(listOf(bank.packageName, phone.packageName), state.withTypes(systemOnly).visible())
        assertEquals(
            listOf(settings.packageName, phone.packageName),
            AppPickerState(emptySet()).withTypes(systemOnly).withFilter(AppPickerFilter.ALL).visible(),
        )
    }

    @Test
    fun `excluded packages are hidden but stay selected`() {
        val state = AppPickerState(setOf(bank.packageName))
        assertFalse(bank.packageName in state.visible(excluded = setOf(bank.packageName)))
        assertEquals(setOf(bank.packageName), state.selection)
    }

    @Test
    fun `selected filter keeps rows deselected while in the filter`() {
        val state = AppPickerState(setOf(bank.packageName, wallet.packageName)).withFilter(AppPickerFilter.SELECTED)
        assertEquals(listOf(bank.packageName, wallet.packageName), state.visible())

        val deselected = state.toggle(bank.packageName)
        assertEquals(listOf(bank.packageName, wallet.packageName), deselected.visible())
        assertEquals(listOf(wallet.packageName), deselected.withFilter(AppPickerFilter.ALL)
            .withFilter(AppPickerFilter.SELECTED).visible())
    }

    @Test
    fun `toggle selects and deselects but never selects disabled packages`() {
        val state = AppPickerState(emptySet())
        val selected = state.toggle(bank.packageName)
        assertEquals(setOf(bank.packageName), selected.selection)
        assertEquals(emptySet<String>(), selected.toggle(bank.packageName).selection)

        assertSame(state, state.toggle(game.packageName, disabled = true))
        val withDisabled = AppPickerState(setOf(game.packageName))
        assertEquals(emptySet<String>(), withDisabled.toggle(game.packageName, disabled = true).selection)
    }

    @Test
    fun `select all visible respects disabled rows and filters`() {
        val state = AppPickerState(setOf("uninstalled.pkg")).withQuery("com.").withTypes(bothTypes)
        val visible = state.visibleRows(rows, Locale.ROOT)
        val next = state.selectAll(visible) { it.packageName == wallet.packageName }
        assertEquals(setOf("uninstalled.pkg", bank.packageName, settings.packageName, phone.packageName), next.selection)
    }

    @Test
    fun `deselect all only affects visible rows`() {
        val state = AppPickerState(setOf(bank.packageName, game.packageName, "uninstalled.pkg")).withQuery("example")
        val next = state.deselectAll(state.visibleRows(rows, Locale.ROOT))
        assertEquals(setOf(game.packageName, "uninstalled.pkg"), next.selection)
    }

    @Test
    fun `dirty only when the selection differs from the initial one`() {
        val state = AppPickerState(setOf(bank.packageName))
        assertFalse(state.isDirty)
        assertFalse(state.withQuery("x").withTypes(bothTypes).withFilter(AppPickerFilter.SELECTED).isDirty)
        val changed = state.toggle(wallet.packageName)
        assertTrue(changed.isDirty)
        assertFalse(changed.toggle(wallet.packageName).isDirty)
    }

    @Test
    fun `order pins the selection first then sorts`() {
        val byLabel = Comparator<String> { a, b ->
            rows.first { it.packageName == a }.label.compareTo(rows.first { it.packageName == b }.label)
        }
        val ordered = AppPickerState.order(rows, setOf(wallet.packageName, settings.packageName), byLabel)
        assertEquals(
            listOf(settings, wallet, bank, game, phone).map { it.packageName },
            ordered.map { it.packageName },
        )
    }

    @Test
    fun `visible rows keep the computed order while toggling`() {
        val ordered = AppPickerState.order(rows, setOf(game.packageName), compareBy { it })
        val state = AppPickerState(setOf(game.packageName))
        val before = state.visibleRows(ordered, Locale.ROOT)
        val after = state.toggle(game.packageName).toggle(bank.packageName).visibleRows(ordered, Locale.ROOT)
        assertEquals(before, after)
        assertEquals(game.packageName, after.first().packageName)
    }

    @Test
    fun `clear filters resets search, filter and types`() {
        assertTrue(AppPickerState(emptySet()).withTypes(systemOnly).hasActiveFilters)
        val state = AppPickerState(emptySet()).withQuery("x").withFilter(AppPickerFilter.SELECTED).withTypes(systemOnly)
        assertTrue(state.hasActiveFilters)
        val cleared = state.clearFilters()
        assertFalse(cleared.hasActiveFilters)
        assertEquals(AppTypes.DEFAULT, cleared.types)
    }

    @Test
    fun `saved state keeps the types`() {
        val state = AppPickerState(setOf(bank.packageName)).withTypes(systemOnly).toggle(phone.packageName)
            .withFilter(AppPickerFilter.SELECTED).withQuery("p")
        val saver = AppPickerState.Saver
        val saved = with(saver) { SaverScope { true }.save(state) }!!
        assertEquals(state, saver.restore(saved))
    }
}
