package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalAccessibilityManager
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Base duration of the Undo snackbar before accessibility adjustments. */
const val UNDO_SNACKBAR_TIMEOUT_MILLIS = 6_000L

/**
 * Undo timeout adjusted to the user's accessibility "time to take action" setting.
 */
@Composable
fun rememberUndoTimeoutMillis(): Long {
    val accessibilityManager = LocalAccessibilityManager.current
    return remember(accessibilityManager) {
        accessibilityManager?.calculateRecommendedTimeoutMillis(
            originalTimeoutMillis = UNDO_SNACKBAR_TIMEOUT_MILLIS,
            containsIcons = false,
            containsText = true,
            containsControls = true,
        ) ?: UNDO_SNACKBAR_TIMEOUT_MILLIS
    }
}

/**
 * Shows "<message> · Undo" and suspends until it is dismissed or times out.
 * Material 3 snackbars are announced to accessibility services as a polite live region.
 *
 * @param timeoutMillis use [rememberUndoTimeoutMillis] to honor accessibility timeouts.
 * @return true if the user tapped Undo.
 */
suspend fun SnackbarHostState.showUndoSnackbar(
    message: String,
    undoLabel: String,
    timeoutMillis: Long = UNDO_SNACKBAR_TIMEOUT_MILLIS,
): Boolean = coroutineScope {
    val timeout = launch {
        // Wait until this snackbar is visible so a queued one does not dismiss its predecessor.
        val data = snapshotFlow { currentSnackbarData }
            .filterNotNull()
            .first { it.visuals.message == message && it.visuals.actionLabel == undoLabel }
        delay(timeoutMillis)
        if (currentSnackbarData === data) data.dismiss()
    }
    val result = showSnackbar(
        message = message,
        actionLabel = undoLabel,
        withDismissAction = false,
        duration = SnackbarDuration.Indefinite,
    )
    timeout.cancel()
    result == SnackbarResult.ActionPerformed
}
