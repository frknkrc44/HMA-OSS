package org.frknkrc44.hma_oss.ui.redesign.overview

import icu.nullptr.hidemyapplist.common.FilterHolder
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.data.UpdateInfo
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewLogicTest {

    private fun active(restricted: Int = 3, hooksLoading: Boolean = false) = ServiceStatus.Active(
        serviceVersion = 90,
        serviceVersionName = "1.0",
        filterCount = 42,
        restrictedCount = restricted,
        hooksLoading = hooksLoading,
    )

    private fun shown(status: ServiceStatus) = OverviewLogic.statusCard(status) as StatusCardSpec.Shown

    @Test
    fun `every failing state offers its own action`() {
        assertEquals(StatusCardSpec.Loading, OverviewLogic.statusCard(ServiceStatus.Loading))
        assertEquals(StatusAction.HowToActivate, shown(ServiceStatus.NotRunning).action)
        assertEquals(StatusAction.FixIssues, shown(ServiceStatus.HooksFailed(crashed = false)).action)
        assertEquals(StatusAction.ViewLogs, shown(ServiceStatus.HooksFailed(crashed = true)).action)
        assertEquals(StatusAction.GetLatestRelease, shown(ServiceStatus.ConfigVersionMismatch(3, 4)).action)
        assertEquals(
            StatusAction.UpdateModule,
            shown(ServiceStatus.VersionNameMismatch("0.9", "1.0", 1, 2)).action,
        )
        assertNull(shown(active()).action)
    }

    @Test
    fun `active card states the protected app count and versions`() {
        val card = shown(active(restricted = 6))
        assertEquals(StatusBannerVariant.Success, card.variant)
        assertEquals(UiText.Res(R.string.overview_status_active_title), card.title)
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.overview_status_protecting, 6, listOf(6)),
                UiText.Res(R.string.overview_status_versions, listOf("1.0", 90)),
            ),
            card.body,
        )
        val starting = shown(active(hooksLoading = true))
        assertEquals(StatusBannerVariant.Info, starting.variant)
        assertEquals(UiText.Res(R.string.overview_status_starting_title), starting.title)
    }

    @Test
    fun `version mismatch shows both versions and config mismatch both formats`() {
        val versions = shown(ServiceStatus.VersionNameMismatch(null, "1.0", 0, 2))
        assertEquals(UiText.Res(R.string.overview_status_version_mismatch_body, listOf("?", "1.0")), versions.body.first())
        val formats = shown(ServiceStatus.ConfigVersionMismatch(serviceConfigVersion = 3, appConfigVersion = 4))
        assertEquals(listOf(UiText.Res(R.string.overview_status_config_mismatch_body, listOf(3, 4))), formats.body)
    }

    @Test
    fun `counts need the service and filter count only when it reports one`() {
        assertFalse(OverviewLogic.showsCounts(ServiceStatus.Loading))
        assertFalse(OverviewLogic.showsCounts(ServiceStatus.NotRunning))
        assertTrue(OverviewLogic.showsCounts(ServiceStatus.HooksFailed(false)))
        assertEquals(42, OverviewLogic.filterCount(active()))
        assertNull(OverviewLogic.filterCount(ServiceStatus.ConfigVersionMismatch(1, 2)))
    }

    @Test
    fun `first run only when restricting is possible`() {
        assertTrue(OverviewLogic.isFirstRun(active(), JsonConfig()))
        assertFalse(OverviewLogic.isFirstRun(ServiceStatus.NotRunning, JsonConfig()))
        assertFalse(OverviewLogic.isFirstRun(active(), JsonConfig(scope = mutableMapOf("a" to AppConfig()))))
    }

    @Test
    fun `most active ignores apps without filtered queries`() {
        val holder = FilterHolder(
            mutableMapOf(
                "a" to FilterHolder.FilterCount(settingsCount = 2),
                "b" to FilterHolder.FilterCount(othersCount = 5, installerCount = 1),
            ),
        )
        assertEquals("b" to 6, OverviewLogic.mostActive(holder))
        assertNull(OverviewLogic.mostActive(FilterHolder(mutableMapOf("a" to FilterHolder.FilterCount()))))
    }

    @Test
    fun `update card only for a different release`() {
        val info = UpdateInfo("1.1", "notes", "url")
        assertEquals(info, OverviewLogic.newerUpdate(info, "1.0"))
        assertNull(OverviewLogic.newerUpdate(info, "1.1"))
        assertNull(OverviewLogic.newerUpdate(null, "1.0"))
    }

    private val profileBody = AppConfig(applyTemplates = mutableSetOf("L"))

    private fun attentionConfig() = JsonConfig(
        templates = mutableMapOf("L" to JsonConfig.Template(false, setOf("x"))),
        profiles = mutableMapOf("Bank" to profileBody),
        scope = mutableMapOf(
            "linked.same" to AppConfig(profile = "Bank", applyTemplates = mutableSetOf("L")),
            "linked.diff1" to AppConfig(profile = "Bank"),
            "linked.diff2" to AppConfig(profile = "Bank", useWhitelist = true),
            "twin.a" to AppConfig(hideInstallationSource = true),
            "twin.b" to AppConfig(hideInstallationSource = true),
        ),
    )

    @Test
    fun `attention cards in order`() {
        val module = ConflictingModule("com.tsng.hidemyapplist", "HMA")
        val state = OverviewUiState(
            status = active(),
            config = attentionConfig(),
            uninstalled = listOf("gone"),
            conflicting = listOf(module),
            update = UpdateInfo("2.0", "", ""),
        )
        val cards = OverviewLogic.attentionCards(state, "1.0", emptySet())
        assertEquals(
            listOf(
                AttentionCard.Conflict(module),
                AttentionCard.UpdateAvailable("2.0", "1.0"),
                AttentionCard.UninstalledApps(listOf("gone")),
                AttentionCard.ProfileOutOfSync("Bank", 2),
                AttentionCard.IdenticalSetups(setOf("twin.a", "twin.b")),
            ),
            cards,
        )
    }

    @Test
    fun `dismissed suggestion and read-only clean-up are left out`() {
        val state = OverviewUiState(
            status = ServiceStatus.HooksFailed(crashed = false),
            config = attentionConfig(),
            uninstalled = listOf("gone"),
        )
        val cards = OverviewLogic.attentionCards(state, "1.0", setOf(setOf("twin.a", "twin.b")))
        assertEquals(listOf(AttentionCard.ProfileOutOfSync("Bank", 2)), cards)
    }

    @Test
    fun `while loading only service-independent cards show`() {
        val state = OverviewUiState(
            status = ServiceStatus.Loading,
            config = attentionConfig(),
            uninstalled = listOf("gone"),
            update = UpdateInfo("2.0", "", ""),
        )
        assertEquals(
            listOf(AttentionCard.UpdateAvailable("2.0", "1.0")),
            OverviewLogic.attentionCards(state, "1.0", emptySet()),
        )
    }
}
