package org.frknkrc44.hma_oss.regression

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.apps.AppsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parity bugs found in P17 (see docs/redesign/PARITY_CHECKLIST.md, Gaps). */
class ParityFixesTest {

    @Test
    fun `service options stay writable after a hook crash but not in no-hooks mode`() {
        // HMAService.writeConfig only refuses writes in MANAGER_WORK_MODE_NO_HOOKS; the legacy
        // Settings screen was reachable after a crash so the crashing hook could be disabled.
        assertTrue(ServiceStatus.HooksFailed(crashed = true).isReadOnly)
        assertTrue(ServiceStatus.HooksFailed(crashed = true).acceptsServiceOptions)
        assertFalse(ServiceStatus.HooksFailed(crashed = false).acceptsServiceOptions)
    }

    @Test
    fun `service options follow read-only in every other state`() {
        val states = listOf(
            ServiceStatus.Loading,
            ServiceStatus.NotRunning,
            ServiceStatus.ConfigVersionMismatch(95, 96),
            ServiceStatus.VersionNameMismatch("a", "b", 0, 0),
            ServiceStatus.Active(1, "a", 0, 0, hooksLoading = false),
        )
        states.forEach { assertEquals(it.toString(), !it.isReadOnly, it.acceptsServiceOptions) }
    }

    private fun row(pkg: String, config: JsonConfig) = AppsRepository.buildRow(pkg, config, pkg, isSystem = false)

    @Test
    fun `apps tab hides the manager app unless it is restricted`() {
        val manager = BuildConfig.APPLICATION_ID
        val plain = JsonConfig()
        val restricted = JsonConfig(scope = mutableMapOf(manager to AppConfig()))

        assertEquals(
            listOf("com.other"),
            AppsLogic.withoutManagerApp(listOf(row(manager, plain), row("com.other", plain))).map { it.packageName },
        )
        // A legacy config that restricted the manager stays visible so it can be removed
        assertEquals(
            listOf(manager, "com.other"),
            AppsLogic.withoutManagerApp(listOf(row(manager, restricted), row("com.other", restricted))).map { it.packageName },
        )
    }
}
