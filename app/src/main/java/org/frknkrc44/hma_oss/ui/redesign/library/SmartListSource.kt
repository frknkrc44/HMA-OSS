package org.frknkrc44.hma_oss.ui.redesign.library

import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.service.ServiceClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.data.StatusRepository
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import java.util.concurrent.atomic.AtomicReference

enum class DetectionAvailability { Connecting, Up, Down }

/** Smart list (app preset) detection by the module service; faked in tests. */
interface SmartListSource {
    /** All smart list names, in the service's order. */
    val names: Collection<String>

    /** Whether the service can answer [members]; loads are retried when it becomes [DetectionAvailability.Up]. */
    val availability: Flow<DetectionAvailability>

    /**
     * Detected packages of smart list [name], including those in "Never include" (the service
     * ignores them when filtering). Null when the service is not running. Blocking IPC.
     */
    fun members(name: String): List<String>?

    /** Re-scans installed apps from scratch, like the legacy refresh action. Blocking IPC. */
    fun refreshDetection()
}

object ServiceSmartListSource : SmartListSource {
    override val names: Collection<String> get() = AppPresets.instance.presetNames.toList()

    override val availability: Flow<DetectionAvailability> = StatusRepository.instance.status
        .map {
            when (it) {
                ServiceStatus.Loading -> DetectionAvailability.Connecting
                ServiceStatus.NotRunning -> DetectionAvailability.Down
                else -> DetectionAvailability.Up
            }
        }
        .distinctUntilChanged()

    override fun members(name: String): List<String>? {
        if (ServiceClient.serviceVersion <= 0) return null
        return ServiceClient.getPackagesForPreset(name)?.toList().orEmpty()
    }

    override fun refreshDetection() = ServiceClient.reloadPresetsFromScratch()
}

/**
 * Carries the Undo snackbar of a list created on one screen to the list detail opened right
 * after it (the creating screen's snackbar host goes away with the navigation).
 */
internal object LibraryHandoff {
    class Pending(val listName: String, val result: EditResult<*>, val message: List<UiText>)

    private val pending = AtomicReference<Pending?>(null)

    fun offer(pending: Pending) = this.pending.set(pending)

    /** The pending feedback for [listName], removing it; null when there is none. */
    fun take(listName: String): Pending? {
        while (true) {
            val current = pending.get() ?: return null
            if (current.listName != listName) return null
            if (pending.compareAndSet(current, null)) return current
        }
    }
}
