package org.frknkrc44.hma_oss.ui.redesign.library

import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import org.frknkrc44.hma_oss.ui.compose.util.AppListSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SmartListFilterTest {

    private fun row(pkg: String, label: String, installed: Boolean = true, system: Boolean = false, included: Boolean = true) =
        SmartMemberRow(MemberRow(pkg, label, installed, isSystem = system), included)

    private val rows = listOf(
        row("com.magisk", "Magisk"),
        row("com.alpha", "zeta tool"),
        row("android.root", "System root", system = true),
        row("com.gone", "com.gone", installed = false),
        row("com.away", "com.away", installed = false, included = false),
    )

    private val times = mapOf("com.magisk" to 20L, "com.alpha" to 10L, "android.root" to 30L)

    private fun sections(query: SmartListQuery, locale: Locale = Locale.ROOT) =
        SmartListFilter.sections(rows, query, locale) { pkg, _ -> times[pkg] }

    private fun SmartListSections.installedPackages() = installed.map { it.member.packageName }

    private fun SmartListSections.uninstalledPackages() = uninstalled.map { it.member.packageName }

    @Test
    fun `system apps are hidden and counted unless shown`() {
        val hidden = sections(SmartListQuery())
        assertEquals(listOf("com.magisk", "com.alpha"), hidden.installedPackages())
        assertEquals(1, hidden.hiddenSystemCount)

        val shown = sections(SmartListQuery(showSystem = true))
        assertEquals(listOf("com.magisk", "android.root", "com.alpha"), shown.installedPackages())
        assertEquals(0, shown.hiddenSystemCount)
    }

    @Test
    fun `uninstalled members are always in their own section`() {
        val result = sections(SmartListQuery(showSystem = false))
        assertEquals(listOf("com.away", "com.gone"), result.uninstalledPackages())
    }

    @Test
    fun `search matches label or package case-insensitively`() {
        assertEquals(listOf("com.magisk"), sections(SmartListQuery(text = "  MAGI ")).installedPackages())
        assertEquals(listOf("com.alpha"), sections(SmartListQuery(text = "ALPHA")).installedPackages())
        assertEquals(listOf("com.gone"), sections(SmartListQuery(text = "gone")).uninstalledPackages())

        val none = sections(SmartListQuery(text = "nothing"))
        assertTrue(none.isEmpty)
        assertEquals(0, none.hiddenSystemCount)
    }

    @Test
    fun `search uses the given locale`() {
        val turkish = Locale.forLanguageTag("tr")
        val dotless = listOf(row("com.isparta", "ISPARTA"))
        val query = SmartListQuery(text = "ısp")
        assertEquals(listOf("com.isparta"), SmartListFilter.sections(dotless, query, turkish) { _, _ -> null }.installedPackages())
        assertTrue(SmartListFilter.sections(dotless, query, Locale.ROOT) { _, _ -> null }.isEmpty)
    }

    @Test
    fun `hidden system count only includes apps matching the search`() {
        assertEquals(1, sections(SmartListQuery(text = "root")).hiddenSystemCount)
        assertEquals(0, sections(SmartListQuery(text = "magisk")).hiddenSystemCount)
    }

    @Test
    fun `sorts by package name, times newest first, and reverse`() {
        val all = SmartListQuery(showSystem = true)
        assertEquals(
            listOf("android.root", "com.alpha", "com.magisk"),
            sections(all.copy(sort = AppListSort(SortMethod.BY_PACKAGE_NAME))).installedPackages(),
        )
        assertEquals(
            listOf("android.root", "com.magisk", "com.alpha"),
            sections(all.copy(sort = AppListSort(SortMethod.BY_UPDATE_TIME))).installedPackages(),
        )
        assertEquals(
            listOf("com.alpha", "com.magisk", "android.root"),
            sections(all.copy(sort = AppListSort(SortMethod.BY_INSTALL_TIME, reverse = true))).installedPackages(),
        )
        assertEquals(
            listOf("com.alpha", "android.root", "com.magisk"),
            sections(all.copy(sort = AppListSort(SortMethod.BY_LABEL, reverse = true))).installedPackages(),
        )
        // Uninstalled apps have no times: they fall back to the package name
        assertEquals(
            listOf("com.away", "com.gone"),
            sections(all.copy(sort = AppListSort(SortMethod.BY_INSTALL_TIME))).uninstalledPackages(),
        )
    }
}
