package org.frknkrc44.hma_oss.ui.redesign.library

import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.data.UsersChange
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryLogicTest {

    @Test
    fun `list summaries are sorted by name and count members and usage`() {
        val config = libraryFixture().apply {
            templates["a list"] = JsonConfig.Template(false, setOf("x"))
        }
        val summaries = LibraryLogic.listSummaries(config)

        assertEquals(listOf("a list", ALLOW_BANK, HIDE_ROOT), summaries.map { it.name })
        val root = summaries.single { it.name == HIDE_ROOT }
        assertEquals(3, root.memberCount)
        assertEquals(Usage(setOf(APP_B, LINKED), setOf(PROFILE), defaultConfig = true), root.usage)
        assertEquals(Usage(emptySet()), summaries.first().usage)
    }

    @Test
    fun `list subtitle states type, size and where it is used`() {
        val config = libraryFixture()
        val summaries = LibraryLogic.listSummaries(config).associateBy { it.name }

        assertEquals(
            listOf(
                UiText.Res(R.string.library_type_hide),
                UiText.Plural(R.plurals.library_count_apps, 3, listOf(3)),
                UiText.Plural(R.plurals.library_used_by_apps, 2, listOf(2)),
                UiText.Plural(R.plurals.library_in_profiles, 1, listOf(1)),
                UiText.Res(R.string.library_in_defaults),
            ),
            LibraryLogic.listSubtitle(summaries.getValue(HIDE_ROOT)),
        )
        val unused = ListSummary("New", isWhitelist = true, memberCount = 1, usage = Usage(emptySet()))
        assertEquals(
            listOf(
                UiText.Res(R.string.library_type_allow),
                UiText.Plural(R.plurals.library_count_apps, 1, listOf(1)),
                UiText.Res(R.string.library_not_used),
            ),
            LibraryLogic.listSubtitle(unused),
        )
    }

    @Test
    fun `smart list counts skip never-included apps and keep unknown counts`() {
        val summaries = LibraryLogic.smartListSummaries(
            names = listOf("root_apps", "xposed_modules", "custom_rom"),
            members = mapOf("root_apps" to listOf("com.magisk", "com.ksu"), "xposed_modules" to null),
            neverInclude = setOf("com.ksu"),
        )
        assertEquals(
            listOf(
                SmartListSummary("root_apps", 1),
                SmartListSummary("xposed_modules", null),
                SmartListSummary("custom_rom", null),
            ),
            summaries,
        )
    }

    @Test
    fun `member rows list installed apps first by label`() {
        val rows = installedRows().associateBy { it.packageName }
        val members = LibraryLogic.memberRows(setOf("com.gone", "com.magisk", "com.lsposed", LINKED), rows)

        assertEquals(listOf(LINKED, "com.lsposed", "com.magisk", "com.gone"), members.map { it.packageName })
        assertEquals(listOf(true, true, true, false), members.map { it.installed })
        assertEquals(PROFILE, members[0].profileName)
        assertEquals("com.gone", members.last().label)
    }

    @Test
    fun `member rows don't mark apps uninstalled while apps load`() {
        val members = LibraryLogic.memberRows(setOf("b.pkg", "a.pkg"), rows = null)
        assertEquals(listOf("a.pkg", "b.pkg"), members.map { it.label })
        assertEquals(listOf(true, true), members.map { it.installed })
    }

    @Test
    fun `smart member rows flag never-included apps`() {
        val rows = LibraryLogic.smartMemberRows(listOf("com.ksu", "com.magisk", "com.ksu"), setOf("com.ksu"), null)
        assertEquals(listOf("com.ksu" to false, "com.magisk" to true), rows.map { it.member.packageName to it.included })
    }

    @Test
    fun `compare splits members into only-this, only-other and both`() {
        val result = LibraryLogic.compare(
            thisMembers = setOf("a", "b", "c"),
            otherName = "Other",
            other = JsonConfig.Template(true, setOf("b", "c", "d")),
            rows = null,
        )
        assertEquals("Other", result.otherName)
        assertEquals(true, result.otherIsWhitelist)
        assertEquals(listOf("a"), result.onlyInThis.map { it.packageName })
        assertEquals(listOf("d"), result.onlyInOther.map { it.packageName })
        assertEquals(listOf("b", "c"), result.inBoth.map { it.packageName })
    }

    @Test
    fun `blank name errors wait for typing, duplicates show at once`() {
        assertNull(LibraryLogic.nameFieldError(ConfigError.BlankName, touched = false))
        assertEquals(
            UiText.Res(R.string.shell_error_blank_name),
            LibraryLogic.nameFieldError(ConfigError.BlankName, touched = true),
        )
        assertEquals(
            UiText.Res(R.string.shell_error_duplicate_name, listOf("Root")),
            LibraryLogic.nameFieldError(ConfigError.DuplicateName("Root"), touched = false),
        )
        assertNull(LibraryLogic.nameFieldError(null, touched = true))
    }

    @Test
    fun `copy name picks the first free candidate`() {
        val candidate = { n: Int -> if (n == 1) "Root (copy)" else "Root (copy $n)" }
        assertEquals("Root (copy)", LibraryLogic.copyName(setOf("Root"), candidate))
        assertEquals("Root (copy 3)", LibraryLogic.copyName(setOf("Root", "Root (copy)", "Root (copy 2)"), candidate))
    }

    @Test
    fun `users change message reports restricted and skipped apps`() {
        val change = UsersChange(
            added = setOf("a", "b"),
            removed = emptySet(),
            created = setOf("b"),
            incompatible = setOf("c", "d"),
        )
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.library_users_saved, 3, listOf(3, "List")),
                UiText.Plural(R.plurals.library_users_created, 1, listOf(1)),
                UiText.Plural(R.plurals.library_users_incompatible, 2, listOf(2)),
            ),
            LibraryLogic.usersChangeMessage("List", 3, change),
        )
        assertEquals(
            listOf(UiText.Plural(R.plurals.library_users_saved, 0, listOf(0, "List"))),
            LibraryLogic.usersChangeMessage("List", 0, UsersChange(emptySet(), setOf("a"), emptySet())),
        )
    }

    @Test
    fun `usage parts name apps, profiles and defaults`() {
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.library_count_apps, 2, listOf(2)),
                UiText.Plural(R.plurals.library_count_profiles, 1, listOf(1)),
                UiText.Res(R.string.shell_title_defaults),
            ),
            LibraryLogic.usageParts(Usage(setOf("a", "b"), setOf("p"), defaultConfig = true)),
        )
        assertEquals(emptyList<UiText>(), LibraryLogic.usageParts(Usage(emptySet())))
    }
}
