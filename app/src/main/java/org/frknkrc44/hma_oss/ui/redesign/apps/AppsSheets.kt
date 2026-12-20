package org.frknkrc44.hma_oss.ui.redesign.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.CopyPreview
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.ProfileRow
import org.frknkrc44.hma_oss.ui.compose.components.ReviewChoice
import org.frknkrc44.hma_oss.ui.compose.components.ReviewSheet
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes


/** Modal sheet that animates out before running an action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppsSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(hideThen: (() -> Unit) -> Unit) -> Unit,
) {
    val sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val hideThen: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding()) {
            content(hideThen)
        }
    }
}

@Composable
private fun SheetHeader(title: String, subtitle: String?) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Add lists…": pick any number of user lists for the selected apps. */
@Composable
internal fun AddListsSheet(
    lists: List<ListChoice>,
    selectionCount: Int,
    onConfirm: (Set<String>) -> Unit,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    AppsSheet(onDismiss) { hideThen ->
        SheetHeader(
            title = stringResource(R.string.apps_add_lists_title),
            subtitle = if (lists.isEmpty()) null else pluralStringResource(R.plurals.apps_add_lists_subtitle, selectionCount, selectionCount),
        )
        if (lists.isEmpty()) {
            EmptyState(
                icon = painterResource(HmaIcons.Lists),
                title = stringResource(R.string.apps_no_lists_title),
                body = stringResource(R.string.apps_no_lists_body),
                actionLabel = stringResource(R.string.apps_open_library),
                onAction = { hideThen(onOpenLibrary) },
                // Scrolls on short windows (landscape phones)
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            )
            return@AppsSheet
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(lists, key = { it.name }) { list ->
                val checked = list.name in chosen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = HmaDimens.RowMinHeightTwoLines)
                        .toggleable(
                            value = checked,
                            role = Role.Checkbox,
                            onValueChange = { chosen = if (it) chosen + list.name else chosen - list.name },
                        )
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(
                            HmaIcons.listType(list.isWhitelist),
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(HmaDimens.IconSize),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(list.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            pluralStringResource(
                                if (list.isWhitelist) R.plurals.apps_list_allow else R.plurals.apps_list_hide,
                                list.memberCount,
                                list.memberCount,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(checked = checked, onCheckedChange = null)
                }
            }
        }
        if (lists.map { it.isWhitelist }.distinct().size > 1) {
            Text(
                text = stringResource(R.string.apps_add_lists_mode_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        SheetButtons(
            confirmLabel = stringResource(R.string.apps_add_lists_confirm, chosen.size),
            confirmEnabled = chosen.isNotEmpty(),
            onConfirm = { hideThen { onConfirm(chosen.toSet()) } },
            onDismiss = { hideThen(onDismiss) },
        )
    }
}

@Composable
private fun SheetButtons(
    onDismiss: () -> Unit,
    confirmLabel: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.apps_cancel)) }
        if (confirmLabel != null) {
            Button(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel) }
        }
    }
}

/** "Apply profile…": pick one profile; the review sheet follows. */
@Composable
internal fun ApplyProfileSheet(
    profiles: List<ProfileChoice>,
    onPick: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    val summaryText = remember(resources) { ResourceRowSummaryText(resources) }
    AppsSheet(onDismiss) { hideThen ->
        SheetHeader(
            title = stringResource(R.string.apps_apply_profile_title),
            subtitle = if (profiles.isEmpty()) null else stringResource(R.string.apps_apply_profile_subtitle),
        )
        if (profiles.isEmpty()) {
            EmptyState(
                icon = painterResource(HmaIcons.Profile),
                title = stringResource(R.string.apps_no_profiles_title),
                body = stringResource(R.string.apps_no_profiles_body),
                actionLabel = stringResource(R.string.apps_create_profile_in_library),
                onAction = { hideThen(onOpenLibrary) },
                // Scrolls on short windows (landscape phones)
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            )
            return@AppsSheet
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(profiles, key = { it.name }) { profile ->
                ProfileRow(
                    name = profile.name,
                    summary = summaryText.join(
                        summaryText.mode(profile.useWhitelist),
                        pluralStringResource(R.plurals.apps_profile_lists, profile.listCount, profile.listCount),
                    ),
                    onClick = { onPick(profile.name) },
                )
            }
        }
        SheetButtons(onDismiss = { hideThen(onDismiss) })
    }
}

/** Review before "Apply profile…": what gets replaced or newly restricted. */
@Composable
internal fun ProfileReviewSheet(
    profileName: String,
    preview: ProfilePreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sentences = buildList {
        if (preview.replaced.isNotEmpty()) {
            add(pluralStringResource(R.plurals.apps_apply_profile_replaced, preview.replaced.size, preview.replaced.size))
        }
        if (preview.newApps.isNotEmpty()) {
            add(pluralStringResource(R.plurals.apps_apply_profile_new, preview.newApps.size, preview.newApps.size))
        }
        if (preview.alreadyLinked.isNotEmpty()) {
            add(
                pluralStringResource(
                    R.plurals.apps_apply_profile_linked,
                    preview.alreadyLinked.size,
                    preview.alreadyLinked.size,
                ),
            )
        }
    }
    ReviewSheet<Unit>(
        title = stringResource(R.string.apps_apply_profile_review_title, profileName),
        summary = sentences.joinToString("\n"),
        confirmLabel = stringResource(R.string.apps_apply_confirm),
        dismissLabel = stringResource(R.string.apps_cancel),
        onConfirm = onConfirm,
        onDismissRequest = onDismiss,
    )
}

/** "Copy setup from…": searchable list of restricted apps to copy from. */
@Composable
internal fun CopySourceSheet(
    sources: List<AppRowUi>,
    icon: @Composable (String) -> Any?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    val summaryText = remember(resources) { ResourceRowSummaryText(resources) }
    var query by rememberSaveable { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    val visible = remember(sources, query, locale) {
        AppsLogic.visibleRows(sources, AppsQuery(text = query, types = AppTypes(user = true, system = true)), locale)
    }
    AppsSheet(onDismiss) { hideThen ->
        SheetHeader(
            title = stringResource(R.string.apps_copy_source_title),
            subtitle = stringResource(R.string.apps_copy_source_subtitle),
        )
        if (sources.isEmpty()) {
            Text(
                text = stringResource(R.string.apps_copy_source_empty),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.apps_search_label)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_picker_search_24), null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
            )
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(visible, key = { it.packageName }) { row ->
                    AppRow(
                        label = row.label,
                        packageName = row.packageName,
                        icon = icon(row.packageName),
                        summary = remember(row, summaryText) { buildRowSummary(row, summaryText) },
                        onClick = { onPick(row.packageName) },
                    )
                }
            }
        }
        SheetButtons(onDismiss = { hideThen(onDismiss) })
    }
}

/** Review before copying: counts, and merge (default) or replace for restricted targets. */
@Composable
internal fun CopyReviewSheet(
    sourceLabel: String,
    preview: CopyPreview,
    onConfirm: (CopyMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(CopyMode.MERGE) }
    val existing = preview.alreadyRestricted.size
    val sentences = buildList {
        if (preview.newApps.isNotEmpty()) {
            add(pluralStringResource(R.plurals.apps_copy_new, preview.newApps.size, preview.newApps.size))
        }
        if (existing > 0) add(pluralStringResource(R.plurals.apps_copy_existing, existing, existing))
    }
    ReviewSheet(
        title = stringResource(R.string.apps_copy_review_title, sourceLabel),
        summary = sentences.joinToString("\n"),
        choices = if (existing > 0) {
            listOf(
                ReviewChoice(
                    CopyMode.MERGE,
                    stringResource(R.string.apps_copy_merge),
                    stringResource(R.string.apps_copy_merge_description, sourceLabel),
                ),
                ReviewChoice(
                    CopyMode.REPLACE,
                    stringResource(R.string.apps_copy_replace),
                    stringResource(R.string.apps_copy_replace_description, sourceLabel),
                ),
            )
        } else {
            emptyList()
        },
        selectedChoice = mode,
        onChoiceSelected = { mode = it },
        destructive = existing > 0 && mode == CopyMode.REPLACE,
        confirmLabel = stringResource(R.string.apps_copy_confirm),
        dismissLabel = stringResource(R.string.apps_cancel),
        onConfirm = { onConfirm(if (existing > 0) mode else CopyMode.MERGE) },
        onDismissRequest = onDismiss,
    ) {
        val linked = preview.linkedTargets.size
        if (linked > 0) {
            Text(
                text = pluralStringResource(R.plurals.apps_copy_linked, linked, linked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
