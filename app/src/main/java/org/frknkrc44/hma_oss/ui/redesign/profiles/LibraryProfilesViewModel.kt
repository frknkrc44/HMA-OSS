package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback

/**
 * Writes of the Library's Profiles section. Runs in the screen's ViewModel scope so the Undo
 * snackbar survives the suggestion card leaving the list once its apps are linked.
 */
class LibraryProfilesViewModel(
    private val repository: ConfigRepository = ConfigRepository.instance,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    fun validateProfileName(name: String) = repository.validateProfileName(name)

    /**
     * Creates profile [name] from [group] (see [ProfilesLogic.createFromGroup]) and reports it with
     * one Undo that reverts both writes.
     *
     * @param message snackbar text for the stored profile name
     */
    fun createFromGroup(name: String, group: Set<String>, feedback: EditFeedback, message: (String) -> String) {
        viewModelScope.launch {
            val outcome = withContext(ioDispatcher) { ProfilesLogic.createFromGroup(repository, name, group.toList()) }
            feedback.show(outcome.result, message(outcome.result.getOrNull() ?: name.trim())) { undoSteps(outcome.undoSteps) }
        }
    }
}
