package org.frknkrc44.hma_oss.ui.redesign.profiles

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.ui.redesign.library.resolveJoined
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.EditSnackbarOutcome
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.undoLastEdit

/**
 * Reverts an edit made of [steps] repository writes (each write is one undo entry).
 * Stops at the first failure; zero steps is a no-op success.
 */
suspend fun undoSteps(steps: Int, undo: suspend () -> EditResult<Unit> = ::undoLastEdit): EditResult<Unit> {
    var result: EditResult<Unit> = if (steps > 0) EditResult.Failure(ConfigError.NothingToUndo) else EditResult.Success(Unit)
    repeat(steps) {
        result = undo()
        if (result is EditResult.Failure) return result
    }
    return result
}

/** "Label: part · part" lines of a profile summary. */
fun SummaryLine.resolve(resources: Resources): String {
    val parts = parts.resolveJoined(resources)
    return label?.let { resources.getString(R.string.profiles_line_format, resources.getString(it), parts) } ?: parts
}

/** Shows [ProfileEvent]s: edits with Undo, errors, and opening duplicated profiles. */
@Composable
fun ProfileEventsEffect(events: Flow<ProfileEvent>, feedback: EditFeedback, navigator: HmaNavigator?) {
    val resources = LocalResources.current
    LaunchedEffect(events, feedback, navigator) {
        events.collect { event ->
            when (event) {
                // Launched so later events are not held back while an Undo snackbar is visible
                is ProfileEvent.Edit -> launch {
                    val outcome = feedback.show(event.result, event.message.resolveJoined(resources)) {
                        undoSteps(event.undoSteps)
                    }
                    when (outcome) {
                        EditSnackbarOutcome.Undone -> {
                            event.onUndone?.invoke()
                            if (event.navigateUpIfUndone) navigator?.navigateUp()
                        }
                        EditSnackbarOutcome.Kept -> if (event.navigateUpIfKept) navigator?.navigateUp()
                        else -> Unit
                    }
                }
                is ProfileEvent.Error -> launch { feedback.showError(event.error) }
                is ProfileEvent.OpenProfile -> navigator?.navigate(
                    R.id.nav_profile_detail,
                    ProfileDetailFragmentArgs(name = event.name).toBundle(),
                )
            }
        }
    }
}
