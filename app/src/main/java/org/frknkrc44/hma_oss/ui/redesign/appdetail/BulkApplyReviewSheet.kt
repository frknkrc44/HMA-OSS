package org.frknkrc44.hma_oss.ui.redesign.appdetail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.CopyPreview
import org.frknkrc44.hma_oss.ui.compose.components.ReviewChoice
import org.frknkrc44.hma_oss.ui.compose.components.ReviewSheet

/**
 * Review of a bulk setup before it is written: how many apps get restricted and, when some
 * already are, whether to add to their setup (default) or replace it.
 */
@Composable
internal fun BulkApplyReviewSheet(
    preview: CopyPreview,
    onConfirm: (CopyMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(CopyMode.MERGE) }
    val fresh = preview.newApps.size
    val existing = preview.alreadyRestricted.size
    val total = fresh + existing
    val sentences = buildList {
        if (fresh > 0) add(pluralStringResource(R.plurals.app_detail_bulk_review_new, fresh, fresh))
        if (existing > 0) add(pluralStringResource(R.plurals.app_detail_bulk_review_existing, existing, existing))
        add(stringResource(R.string.app_detail_bulk_review_undo))
    }
    ReviewSheet(
        title = pluralStringResource(R.plurals.app_detail_bulk_apply, total, total),
        summary = sentences.joinToString("\n"),
        choices = if (existing > 0) {
            listOf(
                ReviewChoice(
                    CopyMode.MERGE,
                    stringResource(R.string.app_detail_bulk_merge),
                    stringResource(R.string.app_detail_bulk_merge_description),
                ),
                ReviewChoice(
                    CopyMode.REPLACE,
                    stringResource(R.string.app_detail_bulk_replace),
                    stringResource(R.string.app_detail_bulk_replace_description),
                ),
            )
        } else {
            emptyList()
        },
        selectedChoice = mode,
        onChoiceSelected = { mode = it },
        destructive = existing > 0 && mode == CopyMode.REPLACE,
        confirmLabel = stringResource(R.string.app_detail_bulk_apply_confirm),
        dismissLabel = stringResource(R.string.app_detail_cancel),
        onConfirm = { onConfirm(if (existing > 0) mode else CopyMode.MERGE) },
        onDismissRequest = onDismiss,
    ) {
        val linked = preview.linkedTargets.size
        if (linked > 0) {
            Text(
                text = pluralStringResource(R.plurals.app_detail_bulk_review_linked, linked, linked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
