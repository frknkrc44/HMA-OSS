package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/** Topics of the Library help: Hide list vs Allow list, then how smart lists and profiles relate. */
internal object LibraryHelp {
    data class Topic(@param:StringRes val title: Int, @param:StringRes val body: Int)

    val topics = listOf(
        Topic(R.string.library_type_hide, R.string.library_help_hide_body),
        Topic(R.string.library_type_allow, R.string.library_help_allow_body),
        Topic(R.string.library_section_smart_lists, R.string.library_help_smart_body),
        Topic(R.string.library_section_profiles, R.string.library_help_profiles_body),
    )
}

/** Top bar help (?) action that opens [LibraryHelpDialog]. */
@Composable
fun LibraryHelpAction() {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(
            painter = painterResource(R.drawable.baseline_help_outline_24),
            contentDescription = stringResource(R.string.library_help),
        )
    }
    if (open) LibraryHelpDialog(onDismiss = { open = false })
}

@Composable
fun LibraryHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_help_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.library_help_intro), style = MaterialTheme.typography.bodyMedium)
                LibraryHelp.topics.forEach { topic ->
                    Text(
                        text = stringResource(topic.title),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier
                            .padding(top = 16.dp, bottom = 4.dp)
                            .semantics { heading() },
                    )
                    Text(stringResource(topic.body), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_help_close)) }
        },
    )
}

@HmaPreviews
@Composable
private fun LibraryHelpDialogPreview() {
    HmaTheme { LibraryHelpDialog(onDismiss = {}) }
}
