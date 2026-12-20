package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * Confirmation sheet with a one-sentence [consequence]. Destructive confirmations use the error
 * color. The sheet animates out before [onConfirm] / [onDismissRequest] / [onSecondary] are invoked.
 *
 * With a [secondaryLabel] and [onSecondary] the sheet offers a third choice; the actions are then
 * stacked full width (confirm, secondary, dismiss) and the secondary action is drawn as an
 * outlined button in the error color.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(
    title: String,
    consequence: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = true,
    icon: Painter? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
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
        ConfirmSheetContent(
            title = title,
            consequence = consequence,
            confirmLabel = confirmLabel,
            dismissLabel = dismissLabel,
            destructive = destructive,
            icon = icon,
            onConfirm = { hideThen(onConfirm) },
            onDismiss = { hideThen(onDismissRequest) },
            secondaryLabel = secondaryLabel,
            onSecondary = onSecondary?.let { action -> { hideThen(action) } },
        )
    }
}

@Composable
internal fun ConfirmSheetContent(
    title: String,
    consequence: String,
    confirmLabel: String,
    dismissLabel: String,
    destructive: Boolean,
    icon: Painter?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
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
        if (icon != null) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(HmaDimens.IconSize),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(consequence, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (secondaryLabel != null && onSecondary != null) {
            StackedSheetActions(
                confirmLabel = confirmLabel,
                secondaryLabel = secondaryLabel,
                dismissLabel = dismissLabel,
                destructive = destructive,
                onConfirm = onConfirm,
                onSecondary = onSecondary,
                onDismiss = onDismiss,
            )
        } else {
            SheetActions(
                confirmLabel = confirmLabel,
                dismissLabel = dismissLabel,
                destructive = destructive,
                onConfirm = onConfirm,
                onDismiss = onDismiss,
            )
        }
    }
}

/** Three full-width actions: filled confirm, outlined (error-colored) secondary, text dismiss. */
@Composable
private fun StackedSheetActions(
    confirmLabel: String,
    secondaryLabel: String,
    dismissLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onSecondary: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = onConfirm,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HmaDimens.MinTouchTarget),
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
        OutlinedButton(
            onClick = onSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HmaDimens.MinTouchTarget),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text(secondaryLabel)
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HmaDimens.MinTouchTarget),
        ) {
            Text(dismissLabel)
        }
    }
}

@HmaPreviews
@Composable
private fun ConfirmSheetPreview() {
    HmaTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ConfirmSheetContent(
                title = "Remove restriction?",
                consequence = "Example Bank will see all installed apps again.",
                confirmLabel = "Remove",
                dismissLabel = "Cancel",
                destructive = true,
                icon = painterResource(R.drawable.outline_delete_24),
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}
