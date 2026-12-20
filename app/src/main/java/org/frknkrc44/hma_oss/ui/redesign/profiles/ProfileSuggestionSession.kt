package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * "Create profile" suggestions the user dismissed with "Not now"; kept for the app process
 * (one session), keyed by the group of apps so a changed group is suggested again.
 */
internal object ProfileSuggestionSession {
    var dismissed by mutableStateOf<Set<Set<String>>>(emptySet())
        private set

    fun dismiss(group: Set<String>) {
        dismissed = dismissed + setOf(group)
    }
}
