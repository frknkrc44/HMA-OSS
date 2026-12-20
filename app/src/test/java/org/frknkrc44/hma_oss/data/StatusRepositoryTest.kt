package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_CRASHED
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_LOADING
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_NO_HOOKS
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_OK
import icu.nullptr.hidemyapplist.common.Constants.MANAGER_WORK_MODE_UNKNOWN
import icu.nullptr.hidemyapplist.common.JsonConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatusRepositoryTest {

    private fun resolve(
        version: Int = 1,
        workMode: Int = MANAGER_WORK_MODE_OK,
        versionName: String? = "1.0",
        serviceConfigVersion: Int? = 96,
    ) = StatusRepository.resolve(version, workMode, versionName, 5, serviceConfigVersion, 2, "1.0", 96)

    @Test
    fun `resolve follows the legacy precedence`() {
        assertEquals(ServiceStatus.NotRunning, resolve(version = 0))
        assertEquals(ServiceStatus.NotRunning, resolve(workMode = MANAGER_WORK_MODE_UNKNOWN))
        assertEquals(ServiceStatus.HooksFailed(crashed = true), resolve(workMode = MANAGER_WORK_MODE_CRASHED, serviceConfigVersion = 1))
        assertEquals(ServiceStatus.HooksFailed(crashed = false), resolve(workMode = MANAGER_WORK_MODE_NO_HOOKS))
        assertEquals(ServiceStatus.ConfigVersionMismatch(95, 96), resolve(serviceConfigVersion = 95, versionName = "0.9"))
        assertEquals(ServiceStatus.VersionNameMismatch("0.9", "1.0", 5, 2), resolve(versionName = "0.9"))
        assertEquals(ServiceStatus.Active(1, "1.0", 5, 2, hooksLoading = false), resolve(serviceConfigVersion = null))
        assertEquals(ServiceStatus.Active(1, "1.0", 5, 2, hooksLoading = true), resolve(workMode = MANAGER_WORK_MODE_LOADING))
    }

    @Test
    fun `read-only states`() {
        assertTrue(ServiceStatus.Loading.isReadOnly)
        assertTrue(resolve(version = 0).isReadOnly)
        assertTrue(resolve(workMode = MANAGER_WORK_MODE_NO_HOOKS).isReadOnly)
        assertTrue(resolve(serviceConfigVersion = 1).isReadOnly)
        assertFalse(resolve(versionName = "0.9").isReadOnly)
        assertFalse(resolve().isReadOnly)
    }

    private class FakeProbe(private val answerAfterPolls: Int, private val store: FakeConfigStore) : ServiceProbe {
        var polls = 0
        var loads = 0
        override val serviceVersion get() = if (polls++ >= answerAfterPolls) 90 else 0
        override val managerWorkMode get() = MANAGER_WORK_MODE_OK
        override val serviceVersionName get() = "1.0"
        override val filterCount get() = 7
        override val serviceConfigVersion get() = 96
        override fun loadConfig() {
            loads++
            store.externalEdit { it.scope["com.app"] = JsonConfig.AppConfig() }
        }
    }

    @Test
    fun `refresh waits for the service and loads its config`() = runTest {
        val store = FakeConfigStore()
        val configRepository = ConfigRepository(store)
        val probe = FakeProbe(answerAfterPolls = 3, store = store)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = StatusRepository(probe, configRepository, backgroundScope, dispatcher, "1.0", 96)

        repo.refresh().join()
        runCurrent()

        assertEquals(1, probe.loads)
        assertEquals(ServiceStatus.Active(90, "1.0", 7, 1, hooksLoading = false), repo.status.value)
        assertFalse(repo.isReadOnly.value)

        configRepository.restrict("com.other")
        runCurrent()
        assertEquals(2, (repo.status.value as ServiceStatus.Active).restrictedCount)
    }

    @Test
    fun `refresh gives up after the timeout`() = runTest {
        val store = FakeConfigStore()
        val probe = FakeProbe(answerAfterPolls = Int.MAX_VALUE, store = store)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = StatusRepository(probe, ConfigRepository(store), backgroundScope, dispatcher, "1.0", 96)

        repo.refresh().join()
        runCurrent()

        assertEquals(0, probe.loads)
        assertEquals(StatusRepository.POLL_ATTEMPTS + 1, probe.polls)
        assertEquals(ServiceStatus.NotRunning, repo.status.value)
        assertTrue(repo.isReadOnly.value)
    }
}
