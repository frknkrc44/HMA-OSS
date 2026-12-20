package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/** A mutually exclusive option in a [ReviewSheet], e.g. merge or replace. */
data class ReviewChoice<T>(val key: T, val title: String, val description: String? = null)

/**
 * Bottom sheet summarizing a bulk or destructive change before applying it: title, summary,
 * optional merge/replace choice, a free-form [content] slot (e.g. affected apps) and actions.
 * The sheet animates out before [onConfirm] / [onDismissRequest] are invoked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ReviewSheet(
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    choices: List<ReviewChoice<T>> = emptyList(),
    selectedChoice: T? = null,
    onChoiceSelected: (T) -> Unit = {},
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    fun hideThen(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
    ) {
        ReviewSheetContent(
            title = title,
            summary = summary,
            choices = choices,
            selectedChoice = selectedChoice,
            onChoiceSelected = onChoiceSelected,
            confirmLabel = confirmLabel,
            dismissLabel = dismissLabel,
            destructive = destructive,
            onConfirm = { hideThen(onConfirm) },
            onDismiss = { hideThen(onDismissRequest) },
            content = content,
        )
    }
}

@Composable
internal fun <T> ReviewSheetContent(
    title: String,
    summary: String?,
    choices: List<ReviewChoice<T>>,
    selectedChoice: T?,
    onChoiceSelected: (T) -> Unit,
    confirmLabel: String,
    dismissLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        if (summary != null) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (choices.isNotEmpty()) {
            Column(Modifier.selectableGroup()) {
                choices.forEach { choice ->
                    val selected = choice.key == selectedChoice
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = HmaDimens.RowMinHeightOneLine)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onChoiceSelected(choice.key) },
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(choice.title, style = MaterialTheme.typography.bodyLarge)
                            if (choice.description != null) {
                                Text(
                                    choice.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        content()
        SheetActions(
            confirmLabel = confirmLabel,
            dismissLabel = dismissLabel,
            destructive = destructive,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun SheetActions(
    confirmLabel: String,
    dismissLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismiss) { Text(dismissLabel) }
        Button(
            onClick = onConfirm,
            colors = if (destructive) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
        ) {
            Text(confirmLabel)
        }
    }
}

@HmaPreviews
@Composable
private fun ReviewSheetPreview() {
    HmaTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            var choice by remember { mutableStateOf("merge") }
            ReviewSheetContent(
                title = "Apply profile to 3 apps",
                summary = "Banking profile will be applied to the selected apps.",
                choices = listOf(
                    ReviewChoice("merge", "Merge", "Keep each app's existing lists and add the profile's."),
                    ReviewChoice("replace", "Replace", "Discard each app's current setup."),
                ),
                selectedChoice = choice,
                onChoiceSelected = { choice = it },
                confirmLabel = "Apply",
                dismissLabel = "Cancel",
                destructive = choice == "replace",
                onConfirm = {},
                onDismiss = {},
                content = {},
            )
        }
    }
}
