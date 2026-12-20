package org.frknkrc44.hma_oss.ui.redesign.apps

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppsLogicTest {

    private fun row(
        pkg: String,
        label: String = pkg,
        isSystem: Boolean = false,
        restricted: Boolean = false,
        useWhitelist: Boolean = false,
        profile: String? = null,
        outOfSync: Boolean = false,
        lists: List<String> = emptyList(),
        smartLists: List<String> = emptyList(),
        settingTemplates: List<String> = emptyList(),
        alsoHide: Int = 0,
        alwaysShow: Int = 0,
        extraSettings: Int = 0,
    ) = AppRowUi(
        packageName = pkg, label = label, isSystem = isSystem, restricted = restricted, useWhitelist = useWhitelist,
        profileName = profile, profileOutOfSync = outOfSync, listNames = lists, smartListNames = smartLists,
        settingTemplateNames = settingTemplates, settingsPresetNames = emptyList(), alsoHideCount = alsoHide,
        alwaysShowCount = alwaysShow, extraSettingCount = extraSettings,
    )

    /** English-like fragments so assertions read like the UI. */
    private object Text : RowSummaryText {
        override fun mode(useWhitelist: Boolean) = if (useWhitelist) "Show only allowed" else "Hide selected"
        override fun profile(name: String) = "$name profile"
        override fun profileOutOfSync(name: String) = "Profile “$name” out of sync"
        override fun smartListName(name: String) = mapOf("root_apps" to "Root & modding", "xposed" to "Xposed modules")[name] ?: name
        override fun listJoin(first: String, second: String) = "$first, $second"
        override fun more(names: String, count: Int) = "$names +$count"
        override fun appCount(count: Int) = if (count == 1) "1 app" else "$count apps"
        override fun settingOverrides(count: Int) = "$count setting overrides"
        override fun nothingYet(useWhitelist: Boolean) = if (useWhitelist) "No apps allowed yet" else "Nothing hidden yet"
        override fun join(first: String, second: String) = "$first · $second"
    }

    private fun summary(row: AppRowUi) = buildRowSummary(row, Text)

    // region Summary

    @Test
    fun `unrestricted apps have no summary`() {
        assertNull(summary(row("a", lists = listOf("ignored"))))
    }

    @Test
    fun `linked apps show the profile and ignore their lists`() {
        assertEquals(
            "Hide selected · Banking profile",
            summary(row("a", restricted = true, profile = "Banking", lists = listOf("Games"), alsoHide = 2)),
        )
        assertEquals(
            "Show only allowed · Profile “Banking” out of sync",
            summary(row("a", restricted = true, useWhitelist = true, profile = "Banking", outOfSync = true)),
        )
    }

    @Test
    fun `smart lists come first and extra names are counted`() {
        assertEquals(
            "Hide selected · Root & modding, Xposed modules +2",
            summary(row("a", restricted = true, smartLists = listOf("root_apps", "xposed"), lists = listOf("Games", "Banks"))),
        )
        assertEquals(
            "Hide selected · Games, Banks",
            summary(row("a", restricted = true, lists = listOf("Games", "Banks"))),
        )
        assertEquals("Hide selected · Games", summary(row("a", restricted = true, lists = listOf("Games"))))
    }

    @Test
    fun `manual apps count the side that matches the mode`() {
        assertEquals("Show only allowed · 12 apps", summary(row("a", restricted = true, useWhitelist = true, alsoHide = 3, alwaysShow = 12)))
        assertEquals("Hide selected · 1 app", summary(row("a", restricted = true, alsoHide = 1, alwaysShow = 5)))
        assertEquals(
            "Hide selected · Games · 2 apps",
            summary(row("a", restricted = true, lists = listOf("Games"), alsoHide = 2)),
        )
    }

    @Test
    fun `empty setups say so or mention setting overrides`() {
        assertEquals("Hide selected · Nothing hidden yet", summary(row("a", restricted = true, alwaysShow = 4)))
        assertEquals("Show only allowed · No apps allowed yet", summary(row("a", restricted = true, useWhitelist = true)))
        assertEquals(
            "Hide selected · 3 setting overrides",
            summary(row("a", restricted = true, settingTemplates = listOf("Dev"), extraSettings = 2)),
        )
    }

    // endregion

    // region Order and filters

    private val bank = row("com.example.bank", "Bank", restricted = true)
    private val wallet = row("com.example.wallet", "wallet")
    private val chess = row("org.games.chess", "Chess")
    private val settings = row("com.android.settings", "Settings", isSystem = true)
    private val phone = row("com.android.phone", "Phone", isSystem = true, restricted = true)
    private val rows = listOf(wallet, settings, chess, phone, bank)

    private fun order(sort: AppsSort, times: Map<String, Long> = emptyMap()) =
        AppsLogic.order(rows, sort, Locale.ROOT) { pkg, _ -> times[pkg] }.map { it.label }

    @Test
    fun `restricted apps come first, then the chosen sort`() {
        assertEquals(listOf("Bank", "Phone", "Chess", "Settings", "wallet"), order(AppsSort(SortMethod.BY_LABEL)))
        assertEquals(listOf("Phone", "Bank", "wallet", "Settings", "Chess"), order(AppsSort(SortMethod.BY_LABEL, reverse = true)))
        assertEquals(
            listOf("Phone", "Bank", "Settings", "wallet", "Chess"),
            order(AppsSort(SortMethod.BY_PACKAGE_NAME)),
        )
    }

    @Test
    fun `install time is newest first and unknown times go last`() {
        val times = mapOf("org.games.chess" to 30L, "com.example.wallet" to 10L, "com.example.bank" to 5L, "com.android.phone" to 50L)
        assertEquals(
            listOf("Phone", "Bank", "Chess", "wallet", "Settings"),
            order(AppsSort(SortMethod.BY_INSTALL_TIME), times),
        )
    }

    private fun visible(query: AppsQuery, selection: Set<String> = emptySet()) =
        AppsLogic.visibleRows(rows, query, Locale.ROOT, selection).map { it.label }

    private val userOnly = AppTypes.DEFAULT
    private val systemOnly = AppTypes(user = false, system = true)
    private val bothTypes = AppTypes(user = true, system = true)

    @Test
    fun `status and type chips combine`() {
        assertEquals(listOf("wallet", "Chess", "Bank"), visible(AppsQuery()))
        assertEquals(listOf("wallet", "Settings", "Chess", "Phone", "Bank"), visible(AppsQuery(types = bothTypes)))
        assertEquals(listOf("Settings", "Phone"), visible(AppsQuery(types = systemOnly)))

        assertEquals(listOf("Bank"), visible(AppsQuery(filter = AppsFilter.RESTRICTED)))
        assertEquals(listOf("Phone"), visible(AppsQuery(filter = AppsFilter.RESTRICTED, types = systemOnly)))
        assertEquals(listOf("Phone", "Bank"), visible(AppsQuery(filter = AppsFilter.RESTRICTED, types = bothTypes)))

        assertEquals(listOf("wallet", "Chess"), visible(AppsQuery(filter = AppsFilter.NOT_RESTRICTED)))
        assertEquals(listOf("Settings"), visible(AppsQuery(filter = AppsFilter.NOT_RESTRICTED, types = systemOnly)))
        assertEquals(
            listOf("wallet", "Settings", "Chess"),
            visible(AppsQuery(filter = AppsFilter.NOT_RESTRICTED, types = bothTypes)),
        )
    }

    @Test
    fun `restricted apps of a type that is off are hidden but selected rows stay`() {
        // A restricted system app no longer shows with user apps only.
        assertFalse("Phone" in visible(AppsQuery(filter = AppsFilter.RESTRICTED)))
        assertEquals(
            listOf("wallet", "Settings", "Chess"),
            visible(AppsQuery(filter = AppsFilter.NOT_RESTRICTED), selection = setOf("com.android.settings")),
        )
        assertEquals(
            listOf("wallet", "Settings", "Phone"),
            visible(AppsQuery(types = systemOnly), selection = setOf("com.example.wallet")),
        )
        // The status chip still applies to selected rows.
        assertEquals(listOf("Bank"), visible(AppsQuery(filter = AppsFilter.RESTRICTED), selection = setOf("com.example.wallet")))
    }

    @Test
    fun `restricted count follows the type chips`() {
        assertEquals(1, AppsLogic.restrictedCount(rows, userOnly))
        assertEquals(1, AppsLogic.restrictedCount(rows, systemOnly))
        assertEquals(2, AppsLogic.restrictedCount(rows, bothTypes))
    }

    @Test
    fun `the last type can't be turned off`() {
        assertEquals(userOnly, userOnly.withUser(false))
        assertEquals(systemOnly, systemOnly.withSystem(false))
        assertEquals(systemOnly, userOnly.withSystem(true).withUser(false))
        assertEquals(userOnly, bothTypes.withSystem(false))
        assertEquals(userOnly, AppTypes.of(user = false, system = false))
        assertTrue(AppTypes.DEFAULT.isDefault)
        assertFalse(bothTypes.isDefault)
    }

    @Test
    fun `search matches label or package case-insensitively`() {
        assertEquals(listOf("wallet"), visible(AppsQuery(text = "WALL")))
        assertEquals(listOf("Chess"), visible(AppsQuery(text = " org.games ")))
        assertEquals(emptyList<String>(), visible(AppsQuery(text = "settings")))
        assertEquals(listOf("Settings"), visible(AppsQuery(text = "settings", types = bothTypes)))
    }

    @Test
    fun `empty states distinguish no packages, no restricted apps and no match`() {
        assertEquals(AppsEmpty.NO_PACKAGES, AppsLogic.emptyKind(emptyList(), emptyList(), AppsQuery()))
        assertNull(AppsLogic.emptyKind(rows, rows, AppsQuery()))
        val unrestricted = listOf(wallet, chess)
        assertEquals(
            AppsEmpty.NO_RESTRICTED,
            AppsLogic.emptyKind(unrestricted, emptyList(), AppsQuery(text = "x", filter = AppsFilter.RESTRICTED)),
        )
        assertEquals(
            AppsEmpty.NO_MATCH,
            AppsLogic.emptyKind(rows, emptyList(), AppsQuery(text = "x", filter = AppsFilter.RESTRICTED)),
        )
        assertEquals(AppsEmpty.NO_MATCH, AppsLogic.emptyKind(unrestricted, emptyList(), AppsQuery(text = "x")))
        // Only a system app is restricted and system apps are off: nothing matches, but some app is restricted.
        val query = AppsQuery(filter = AppsFilter.RESTRICTED)
        val onlySystemRestricted = listOf(wallet, phone)
        assertEquals(
            AppsEmpty.NO_MATCH,
            AppsLogic.emptyKind(onlySystemRestricted, AppsLogic.visibleRows(onlySystemRestricted, query, Locale.ROOT), query),
        )
    }

    @Test
    fun `query knows when filters are active and clearing resets to all user apps`() {
        assertFalse(AppsQuery().hasActiveFilters)
        assertTrue(AppsQuery(types = bothTypes).hasActiveFilters)
        assertTrue(AppsQuery(types = systemOnly).hasActiveFilters)
        assertTrue(AppsQuery(text = "a").hasActiveFilters)
        assertTrue(AppsQuery(filter = AppsFilter.NOT_RESTRICTED).hasActiveFilters)
        assertEquals(AppsQuery(), AppsQuery("a", AppsFilter.RESTRICTED, systemOnly).cleared())
    }

    @Test
    fun `filter names fall back to all`() {
        assertEquals(AppsFilter.RESTRICTED, AppsFilter.fromName("RESTRICTED"))
        assertEquals(AppsFilter.ALL, AppsFilter.fromName(null))
        assertEquals(AppsFilter.ALL, AppsFilter.fromName("bogus"))
    }

    @Test
    fun `stored chips are restored and removed values migrate`() {
        assertEquals(
            RestoredChips(AppsFilter.NOT_RESTRICTED, systemOnly, migrated = false),
            AppsFilter.restore("NOT_RESTRICTED", systemOnly),
        )
        assertEquals(RestoredChips(AppsFilter.ALL, userOnly, migrated = false), AppsFilter.restore(null, userOnly))
        assertEquals(RestoredChips(AppsFilter.ALL, bothTypes, migrated = true), AppsFilter.restore("SYSTEM", userOnly))
        assertEquals(RestoredChips(AppsFilter.ALL, systemOnly, migrated = true), AppsFilter.restore("SYSTEM", systemOnly))
        assertEquals(RestoredChips(AppsFilter.ALL, userOnly, migrated = true), AppsFilter.restore("bogus", userOnly))
    }

    // endregion

    // region Selection helpers

    private val config = JsonConfig(
        templates = mutableMapOf(
            "Banks" to JsonConfig.Template(false, setOf("x", "y")),
            "allowed" to JsonConfig.Template(true, setOf("z")),
        ),
        profiles = mutableMapOf("Strict" to AppConfig(useWhitelist = true, applyTemplates = mutableSetOf("allowed"))),
        scope = mutableMapOf(
            "a" to AppConfig(),
            "b" to AppConfig(profile = "Strict"),
            "c" to AppConfig(profile = "Other"),
        ),
    )

    @Test
    fun `selection info splits restricted and unrestricted apps`() {
        val info = AppsLogic.selectionInfo(setOf("a", "b", "n"), config)
        assertEquals(SelectionInfo(3, setOf("a", "b"), setOf("n")), info)
    }

    @Test
    fun `profile preview lists replaced, new and already linked apps`() {
        assertEquals(
            ProfilePreview(replaced = setOf("a", "c"), newApps = setOf("n"), alreadyLinked = setOf("b")),
            AppsLogic.profilePreview(setOf("a", "b", "c", "n"), "Strict", config),
        )
    }

    @Test
    fun `choices are sorted and describe type and size`() {
        assertEquals(
            listOf(ListChoice("allowed", true, 1), ListChoice("Banks", false, 2)),
            AppsLogic.listChoices(config, Locale.ROOT),
        )
        assertEquals(listOf(ProfileChoice("Strict", true, 1)), AppsLogic.profileChoices(config, Locale.ROOT))
    }

    @Test
    fun `copy sources are restricted apps other than a single selected one`() {
        assertEquals(listOf("Phone", "Bank"), AppsLogic.copySources(rows, setOf("org.games.chess")).map { it.label })
        assertEquals(listOf("Phone"), AppsLogic.copySources(rows, setOf("com.example.bank")).map { it.label })
        assertEquals(
            listOf("Phone", "Bank"),
            AppsLogic.copySources(rows, setOf("com.example.bank", "org.games.chess")).map { it.label },
        )
    }

    @Test
    fun `risky packages warn unless bypassed`() {
        val risky = listOf("com.google.android.gms")
        assertTrue(AppsLogic.needsRiskyWarning("com.google.android.gms", bypass = false, riskyPackages = risky))
        assertFalse(AppsLogic.needsRiskyWarning("com.google.android.gms", bypass = true, riskyPackages = risky))
        assertFalse(AppsLogic.needsRiskyWarning("com.example.bank", bypass = false, riskyPackages = risky))
    }

    // endregion

    @Test
    fun `selection in display order puts unknown packages last`() {
        val rows = listOf("b", "a", "c").map { row(it) }
        assertEquals(listOf("b", "c", "gone"), AppsLogic.selectionInDisplayOrder(rows, setOf("gone", "c", "b")))
    }
}
