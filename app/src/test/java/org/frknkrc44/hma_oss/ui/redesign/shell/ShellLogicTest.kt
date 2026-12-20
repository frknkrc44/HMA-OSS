package org.frknkrc44.hma_oss.ui.redesign.shell

import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigObjectKind
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellLogicTest {

    @Test
    fun `navigation chrome only appears on top-level destinations`() {
        assertEquals(
            listOf(R.id.nav_overview, R.id.nav_apps, R.id.nav_library, R.id.nav_activity),
            TopLevelDestinations.ids,
        )
        for (id in TopLevelDestinations.ids) {
            assertTrue(TopLevelDestinations.isTopLevel(id))
            assertEquals(NavigationChrome.BottomBar, TopLevelDestinations.chromeFor(id, 599))
            assertEquals(NavigationChrome.Rail, TopLevelDestinations.chromeFor(id, 600))
        }
        for (id in listOf(R.id.nav_app_detail, R.id.nav_backup_restore_v2, R.id.nav_settings_v2, R.id.nav_fix_issue)) {
            assertFalse(TopLevelDestinations.isTopLevel(id))
            assertEquals(NavigationChrome.None, TopLevelDestinations.chromeFor(id, 400))
            assertEquals(NavigationChrome.None, TopLevelDestinations.chromeFor(id, 900))
        }
        assertEquals(NavigationChrome.None, TopLevelDestinations.chromeFor(null, 400))
    }

    @Test
    fun `every config error maps to a human message`() {
        val cases = mapOf(
            ConfigError.ReadOnly to UiText.Res(R.string.shell_error_read_only),
            ConfigError.BlankName to UiText.Res(R.string.shell_error_blank_name),
            ConfigError.DuplicateName("Bank") to UiText.Res(R.string.shell_error_duplicate_name, listOf("Bank")),
            ConfigError.NotFound(ConfigObjectKind.LIST, "a") to UiText.Res(R.string.shell_error_not_found_list, listOf("a")),
            ConfigError.NotFound(ConfigObjectKind.SMART_LIST, "a") to
                UiText.Res(R.string.shell_error_not_found_smart_list, listOf("a")),
            ConfigError.NotFound(ConfigObjectKind.SETTINGS_TEMPLATE, "a") to
                UiText.Res(R.string.shell_error_not_found_override_set, listOf("a")),
            ConfigError.NotFound(ConfigObjectKind.SETTINGS_PRESET, "a") to
                UiText.Res(R.string.shell_error_not_found_builtin_override_set, listOf("a")),
            ConfigError.NotFound(ConfigObjectKind.PROFILE, "a") to
                UiText.Res(R.string.shell_error_not_found_profile, listOf("a")),
            ConfigError.EmptyMembers("L") to UiText.Res(R.string.shell_error_empty_members, listOf("L")),
            ConfigError.NotRestricted("com.a") to UiText.Res(R.string.shell_error_not_restricted, listOf("com.a")),
            ConfigError.ConflictingExtraLists(setOf("a", "b")) to
                UiText.Plural(R.plurals.shell_error_conflicting_extra_lists, 2, listOf(2)),
            ConfigError.NothingToUndo to UiText.Res(R.string.shell_error_nothing_to_undo),
        )
        for ((error, expected) in cases) {
            assertEquals(error.toString(), expected, error.toUiText())
        }
    }

    @Test
    fun `read-only banner explains each blocking status`() {
        ServiceStatus.Loading.readOnlyBanner()!!.let {
            assertEquals(StatusBannerVariant.Info, it.variant)
            assertNull(it.action)
        }
        ServiceStatus.NotRunning.readOnlyBanner()!!.let {
            assertEquals(StatusBannerVariant.Error, it.variant)
            assertEquals(ReadOnlyAction.HowToActivate, it.action)
            assertEquals(R.string.shell_action_how_to_activate, it.actionLabel)
        }
        ServiceStatus.HooksFailed(crashed = false).readOnlyBanner()!!.let {
            assertEquals(StatusBannerVariant.Warning, it.variant)
            assertEquals(UiText.Res(R.string.shell_readonly_limited_title), it.title)
            assertEquals(UiText.Res(R.string.shell_readonly_limited_body), it.body)
            assertEquals(ReadOnlyAction.FixIssues, it.action)
            assertEquals(R.string.shell_action_fix_issues, it.actionLabel)
        }
        ServiceStatus.HooksFailed(crashed = true).readOnlyBanner()!!.let {
            assertEquals(StatusBannerVariant.Error, it.variant)
            assertEquals(UiText.Res(R.string.shell_readonly_crashed_title), it.title)
            assertEquals(UiText.Res(R.string.shell_readonly_crashed_body), it.body)
            assertEquals(ReadOnlyAction.OpenSettings, it.action)
            assertEquals(R.string.shell_action_open_settings, it.actionLabel)
        }
        ServiceStatus.ConfigVersionMismatch(95, 96).readOnlyBanner()!!.let {
            assertEquals(StatusBannerVariant.Warning, it.variant)
            assertEquals(UiText.Res(R.string.shell_readonly_config_mismatch_body, listOf(95, 96)), it.body)
        }
    }

    @Test
    fun `editable statuses have no read-only banner`() {
        val statuses = listOf(
            ServiceStatus.Active(1, "1.0", 0, 0, hooksLoading = false),
            ServiceStatus.VersionNameMismatch("0.9", "1.0", 0, 0),
        )
        for (status in statuses) {
            assertFalse(status.isReadOnly)
            assertNull(status.readOnlyBanner())
        }
    }
}
