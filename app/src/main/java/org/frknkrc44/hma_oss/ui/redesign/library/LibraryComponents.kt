package org.frknkrc44.hma_oss.ui.redesign.library

import android.content.res.Resources
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.EditSnackbarOutcome
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

/** Resolves and joins message parts with " · ". */
fun List<UiText>.resolveJoined(resources: Resources): String =
    joinToString(resources.getString(R.string.library_separator)) { it.resolve(resources) }

@Composable
fun List<UiText>.joinedText(): String = resolveJoined(LocalResources.current)

@Composable
fun listTypeIcon(isWhitelist: Boolean): Painter =
    painterResource(HmaIcons.listType(isWhitelist))

@Composable
fun smartListIcon(): Painter = painterResource(HmaIcons.SmartList)

/** Shows [LibraryEvent]s: edits with Undo, errors, messages, and opening created lists. */
@Composable
fun LibraryEventsEffect(events: Flow<LibraryEvent>, feedback: EditFeedback, navigator: HmaNavigator?) {
    val resources = LocalResources.current
    LaunchedEffect(events, feedback, navigator) {
        events.collect { event ->
            when (event) {
                // Launched so later events are not held back while an Undo snackbar is visible
                is LibraryEvent.Edit -> launch {
                    when (feedback.show(event.result, event.message.resolveJoined(resources))) {
                        EditSnackbarOutcome.Undone -> {
                            event.onUndone?.invoke()
                            if (event.navigateUpIfUndone) navigator?.navigateUp()
                        }
                        EditSnackbarOutcome.Kept -> if (event.navigateUpIfKept) navigator?.navigateUp()
                        else -> Unit
                    }
                }
                is LibraryEvent.Error -> launch { feedback.showError(event.error) }
                is LibraryEvent.Message -> launch {
                    feedback.snackbarHostState.showSnackbar(event.message.resolve(resources))
                }
                is LibraryEvent.OpenList -> navigator?.navigate(
                    R.id.nav_list_detail,
                    ListDetailFragmentArgs(name = event.name, isWhitelist = event.isWhitelist).toBundle(),
                )
            }
        }
    }
}

/** Overflow ("More options") menu of a top bar. */
@Composable
fun LibraryOverflowMenu(content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                painter = painterResource(R.drawable.more_vert_24px),
                contentDescription = stringResource(R.string.library_more_options),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            content { open = false }
        }
    }
}

@Composable
fun LibraryMenuItem(label: String, icon: Int, onClick: () -> Unit, close: () -> Unit, enabled: Boolean = true) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        enabled = enabled,
        onClick = {
            close()
            onClick()
        },
    )
}

/** Non-cancellable progress while the service works, like the legacy refresh dialog. */
@Composable
fun LibraryProgressDialog(text: String) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.width(24.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        },
    )
}

/**
 * Text field for a list name with live validation.
 *
 * @param validate returns the error for a candidate name (blank errors are hidden until typed)
 */
@Composable
fun ListNameField(
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.library_name)) },
        isError = error != null,
        supportingText = error?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Asks for a list name (rename, duplicate). Confirm is enabled only for a valid name. */
@Composable
fun ListNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    validate: (String) -> ConfigError?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val error = validate(name)
    val errorText = LibraryLogic.nameFieldError(error, touched)?.resolve(LocalResources.current)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val confirm = { if (error == null) onConfirm(name.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                ListNameField(
                    value = name,
                    onValueChange = {
                        name = it
                        touched = true
                    },
                    error = errorText,
                    onDone = confirm,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .focusRequester(focusRequester),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = confirm, enabled = error == null) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) }
        },
    )
}
