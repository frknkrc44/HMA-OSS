package org.frknkrc44.hma_oss.ui.redesign.shell

import android.content.res.Resources
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.ui.compose.components.UNDO_SNACKBAR_TIMEOUT_MILLIS
import org.frknkrc44.hma_oss.ui.compose.components.rememberUndoTimeoutMillis
import org.frknkrc44.hma_oss.ui.compose.components.showUndoSnackbar

enum class EditSnackbarOutcome {
    /** The edit failed; its error was shown. */
    Failed,

    /** The edit changed nothing; no snackbar was shown. */
    Unchanged,

    /** The edit was kept (the Undo snackbar timed out or was dismissed). */
    Kept,

    /** The user tapped Undo and the change was reverted. */
    Undone,

    /** The user tapped Undo but reverting failed; the error was shown. */
    UndoFailed,
}

/** Reverts the last config change on the IO dispatcher. */
suspend fun undoLastEdit(): EditResult<Unit> = withContext(Dispatchers.IO) { ConfigRepository.instance.undo() }

/**
 * Reports the outcome of a `ConfigRepository` edit:
 * - [EditResult.Failure]: the error as human text.
 * - changed [EditResult.Success]: "<[successMessage]> · Undo" (mentions apps unlinked from their
 *   profile), calling [onUndo] when tapped.
 * - unchanged success: nothing.
 *
 * Suspends until the snackbar is gone; launch it from a screen-level coroutine scope.
 */
suspend fun SnackbarHostState.showEdit(
    result: EditResult<*>,
    successMessage: String,
    resources: Resources,
    undoTimeoutMillis: Long = UNDO_SNACKBAR_TIMEOUT_MILLIS,
    onUndo: suspend () -> EditResult<Unit> = ::undoLastEdit,
): EditSnackbarOutcome {
    when (result) {
        is EditResult.Failure -> {
            showError(result.error, resources)
            return EditSnackbarOutcome.Failed
        }
        is EditResult.Success -> if (!result.changed) return EditSnackbarOutcome.Unchanged
    }
    val detached = (result as EditResult.Success<*>).detachedFromProfile.size
    val message = if (detached > 0) {
        resources.getQuantityString(R.plurals.shell_edit_detached, detached, successMessage, detached)
    } else {
        successMessage
    }

    val undoTapped = showUndoSnackbar(message, resources.getString(R.string.shell_undo), undoTimeoutMillis)
    if (!undoTapped) return EditSnackbarOutcome.Kept

    return when (val undo = onUndo()) {
        is EditResult.Failure -> {
            showError(undo.error, resources)
            EditSnackbarOutcome.UndoFailed
        }
        is EditResult.Success -> {
            showSnackbar(resources.getString(R.string.shell_change_undone), duration = SnackbarDuration.Short)
            EditSnackbarOutcome.Undone
        }
    }
}

/** Shows [error] as human text with a dismiss action. */
suspend fun SnackbarHostState.showError(error: ConfigError, resources: Resources) {
    showSnackbar(
        message = error.message(resources),
        withDismissAction = true,
        duration = SnackbarDuration.Long,
    )
}

/** [showEdit] bound to a snackbar host, the current resources and the accessibility timeout. */
class EditFeedback internal constructor(
    val snackbarHostState: SnackbarHostState,
    private val resources: Resources,
    private val undoTimeoutMillis: Long,
) {
    suspend fun show(
        result: EditResult<*>,
        successMessage: String,
        onUndo: suspend () -> EditResult<Unit> = ::undoLastEdit,
    ): EditSnackbarOutcome = snackbarHostState.showEdit(result, successMessage, resources, undoTimeoutMillis, onUndo)

    suspend fun showError(error: ConfigError) = snackbarHostState.showError(error, resources)
}

@Composable
fun rememberEditFeedback(snackbarHostState: SnackbarHostState): EditFeedback {
    val resources = LocalResources.current
    val timeout = rememberUndoTimeoutMillis()
    return remember(snackbarHostState, resources, timeout) { EditFeedback(snackbarHostState, resources, timeout) }
}
