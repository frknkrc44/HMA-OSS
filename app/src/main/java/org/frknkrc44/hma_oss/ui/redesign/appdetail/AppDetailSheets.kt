package org.frknkrc44.hma_oss.ui.redesign.appdetail

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.compose.util.smartListDisplayName
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.frknkrc44.hma_oss.ui.redesign.shell.asString

// region Names and icons

@Composable
private fun rememberAppLabel(packageName: String): String {
    if (LocalInspectionMode.current) return packageName
    val label by produceState(packageName, packageName) {
        value = withContext(Dispatchers.IO) { PackageHelper.loadAppLabel(packageName) }
    }
    return label
}

// endregion

// region Sheet scaffolding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(hideThen: (() -> Unit) -> Unit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
internal fun SheetTitle(title: String, subtitle: String? = null) {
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

@Composable
internal fun SheetButtons(
    dismissLabel: String,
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
        TextButton(onClick = onDismiss) { Text(dismissLabel) }
        if (confirmLabel != null) {
            Button(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel) }
        }
    }
}

/** Checkbox row; [reason] explains why it is disabled. Disabled rows can still be unchecked. */
@Composable
internal fun CheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    reason: String? = null,
    iconRes: Int? = null,
) {
    val selectable = reason == null || checked
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null || reason != null) HmaDimens.RowMinHeightTwoLines else HmaDimens.RowMinHeightOneLine)
            .toggleable(value = checked, enabled = selectable, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val alpha = if (reason != null) 0.6f else 1f
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(HmaDimens.IconSize)
                    .alpha(alpha),
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .alpha(alpha),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (reason != null) {
                Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Checkbox(checked = checked, onCheckedChange = null, enabled = selectable)
    }
}

// endregion

// region Sheets

/** Choice of named items (keys) with display labels; confirms the full selection. */
@Composable
internal fun MultiSelectSheet(
    title: String,
    items: List<Pair<String, String>>,
    initial: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    emptyText: String? = null,
    confirmLabel: String = stringResource(R.string.app_detail_apply),
    dismissLabel: String = stringResource(R.string.app_detail_cancel),
    iconRes: Int? = null,
) {
    var checked by rememberSaveable { mutableStateOf(initial.toList()) }
    DetailSheet(onDismiss) { hideThen ->
        SheetTitle(title, subtitle)
        if (items.isEmpty() && emptyText != null) {
            Text(
                emptyText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(items, key = { it.first }) { (key, label) ->
                CheckRow(
                    title = label,
                    checked = key in checked,
                    iconRes = iconRes,
                    onCheckedChange = { on -> checked = if (on) checked + key else checked - key },
                )
            }
        }
        SheetButtons(
            dismissLabel = dismissLabel,
            onDismiss = { hideThen(onDismiss) },
            confirmLabel = if (items.isEmpty()) null else confirmLabel,
            onConfirm = { hideThen { onConfirm(checked.toSet()) } },
        )
    }
}

/**
 * Lists and smart lists used by the target. Lists of the other type are shown disabled with a
 * reason (they can only be unchecked).
 */
@Composable
internal fun ListsSheet(
    useWhitelist: Boolean,
    items: List<ListSheetItem>,
    smartLists: List<String>,
    appliedSmartLists: Set<String>,
    onConfirm: (lists: List<String>, smartLists: Set<String>) -> Unit,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    val applied = remember(items) { items.filter { it.checked }.map { it.name } }
    var checked by rememberSaveable { mutableStateOf(applied) }
    var smartChecked by rememberSaveable { mutableStateOf(appliedSmartLists.toList()) }
    DetailSheet(onDismiss) { hideThen ->
        SheetTitle(
            stringResource(if (useWhitelist) R.string.app_detail_lists_sheet_title_show else R.string.app_detail_lists_sheet_title_hide),
        )
        LazyColumn(Modifier.weight(1f, fill = false)) {
            item(key = "lists_header") { SectionHeader(stringResource(R.string.app_detail_your_lists)) }
            if (items.isEmpty()) {
                item(key = "lists_empty") {
                    Column(Modifier.padding(horizontal = 24.dp)) {
                        Text(stringResource(R.string.app_detail_no_lists), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { hideThen(onOpenLibrary) }) { Text(stringResource(R.string.app_detail_open_library)) }
                    }
                }
            }
            items(items, key = { "list:${it.name}" }) { item ->
                CheckRow(
                    title = item.name,
                    subtitle = pluralStringResource(
                        if (item.isWhitelist) R.plurals.app_detail_allow_list_count else R.plurals.app_detail_hide_list_count,
                        item.memberCount,
                        item.memberCount,
                    ),
                    reason = if (item.compatible) {
                        null
                    } else {
                        stringResource(if (item.isWhitelist) R.string.app_detail_incompatible_allow else R.string.app_detail_incompatible_hide)
                    },
                    iconRes = HmaIcons.listType(item.isWhitelist),
                    checked = item.name in checked,
                    onCheckedChange = { on -> checked = if (on) checked + item.name else checked - item.name },
                )
            }
            if (smartLists.isNotEmpty()) {
                item(key = "smart_header") { SectionHeader(stringResource(R.string.app_detail_smart_lists)) }
                if (useWhitelist) {
                    item(key = "smart_note") {
                        Text(
                            stringResource(R.string.app_detail_smart_lists_hide_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }
                items(smartLists, key = { "smart:$it" }) { name ->
                    CheckRow(
                        title = smartListDisplayName(name, resources),
                        subtitle = stringResource(R.string.app_detail_smart_lists_summary),
                        iconRes = HmaIcons.SmartList,
                        checked = name in smartChecked,
                        onCheckedChange = { on -> smartChecked = if (on) smartChecked + name else smartChecked - name },
                    )
                }
            }
        }
        SheetButtons(
            dismissLabel = stringResource(R.string.app_detail_cancel),
            onDismiss = { hideThen(onDismiss) },
            confirmLabel = stringResource(R.string.app_detail_apply),
            onConfirm = {
                val lists = DetailLogic.sheetResult(items, checked.toSet(), applied)
                val smart = smartChecked.toSet()
                hideThen { onConfirm(lists, smart) }
            },
        )
    }
}

/** Profile chooser; [showNone] adds "No profile" (unlink). */
@Composable
internal fun ProfileChooserSheet(
    profiles: List<String>,
    current: String?,
    showNone: Boolean,
    onPick: (String?) -> Unit,
    onSaveNew: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    DetailSheet(onDismiss) { hideThen ->
        SheetTitle(
            stringResource(R.string.app_detail_choose_profile_title),
            if (profiles.isEmpty()) null else stringResource(R.string.app_detail_choose_profile_subtitle),
        )
        if (profiles.isEmpty()) {
            EmptyState(
                icon = painterResource(HmaIcons.Profile),
                title = stringResource(R.string.app_detail_no_profiles),
                actionLabel = onSaveNew?.let { stringResource(R.string.app_detail_profile_save_new) },
                onAction = onSaveNew?.let { save -> { hideThen(save) } },
                // Scrolls on short windows (landscape phones)
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            )
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            if (showNone) {
                item(key = "none") {
                    ChoiceRow(
                        title = stringResource(R.string.app_detail_no_profile),
                        subtitle = stringResource(R.string.app_detail_no_profile_summary),
                        selected = current == null,
                        onClick = { hideThen { onPick(null) } },
                    )
                }
            }
            items(profiles, key = { it }) { name ->
                ChoiceRow(
                    title = name,
                    selected = name == current,
                    iconRes = HmaIcons.Profile,
                    onClick = { hideThen { onPick(name) } },
                )
            }
        }
        SheetButtons(dismissLabel = stringResource(R.string.app_detail_cancel), onDismiss = { hideThen(onDismiss) })
    }
}

@Composable
private fun ChoiceRow(title: String, selected: Boolean, onClick: () -> Unit, subtitle: String? = null, iconRes: Int? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null) HmaDimens.RowMinHeightTwoLines else HmaDimens.RowMinHeightOneLine)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(painterResource(iconRes), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        RadioButton(selected = selected, onClick = null)
    }
}

/** Name input for "Save as new profile"; [validate] returns the inline error. */
@Composable
internal fun SaveProfileDialog(
    validate: (String) -> UiText?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var touched by rememberSaveable { mutableStateOf(false) }
    val error = validate(name)
    val submit = {
        touched = true
        if (error == null) onConfirm(name)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(HmaIcons.Profile), null) },
        title = { Text(stringResource(R.string.app_detail_save_profile_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.app_detail_save_profile_body))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        touched = true
                    },
                    label = { Text(stringResource(R.string.app_detail_profile_name)) },
                    singleLine = true,
                    isError = touched && error != null,
                    supportingText = if (touched && error != null) {
                        { Text(error.asString()) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = submit, enabled = !(touched && error != null)) { Text(stringResource(R.string.app_detail_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.app_detail_cancel)) } },
    )
}

/** Same multi-user chooser as the legacy app settings screen, as a dialog. */
@Composable
internal fun UserChooserDialog(userIds: List<Int>, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_detail_choose_user_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                userIds.forEach { id ->
                    Text(
                        text = stringResource(R.string.app_detail_user, id),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = HmaDimens.MinTouchTarget)
                            .clickable(role = Role.Button, onClick = { onPick(id) })
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.app_detail_cancel)) } },
    )
}

/** Full-screen preview of what the app can't see, grouped by reason. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviewDialog(title: String, preview: PreviewResult, onDismiss: () -> Unit, hiddenNeeds: Int = 0) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.app_detail_preview_title), modifier = Modifier.semantics { heading() })
                            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(R.drawable.ic_close_24), stringResource(R.string.app_detail_preview_close))
                        }
                    },
                )
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding,
            ) {
                item(key = "note") {
                    Text(
                        stringResource(R.string.app_detail_preview_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
                    )
                }
                item(key = "hidden") {
                    Text(
                        pluralStringResource(R.plurals.app_detail_preview_hidden, preview.hiddenCount, preview.hiddenCount),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 12.dp)
                            .semantics { heading() },
                    )
                }
                if (hiddenNeeds > 0) {
                    item(key = "needs") {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp)
                                .semantics(mergeDescendants = true) {},
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_warning_24),
                                contentDescription = null,
                                tint = MaterialTheme.hmaColors.warning,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                pluralStringResource(R.plurals.app_detail_needs_preview_line, hiddenNeeds, hiddenNeeds),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.hmaColors.warning,
                            )
                        }
                    }
                }
                if (preview.hidden.isEmpty()) {
                    item(key = "nothing") {
                        Text(
                            stringResource(R.string.app_detail_preview_nothing_hidden),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding),
                        )
                    }
                }
                previewGroups(preview.hidden, prefix = "h")
                if (preview.keptVisible.isNotEmpty()) {
                    item(key = "visible") {
                        Text(
                            stringResource(R.string.app_detail_preview_kept_visible),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .padding(horizontal = HmaDimens.ScreenPadding, vertical = 12.dp)
                                .semantics { heading() },
                        )
                    }
                    previewGroups(preview.keptVisible, prefix = "v")
                }
            }
        }
    }
}

private fun LazyListScope.previewGroups(groups: List<PreviewGroup>, prefix: String) {
    groups.forEachIndexed { index, group ->
        item(key = "$prefix-g$index") {
            val resources = LocalResources.current
            SectionHeader(
                stringResource(
                    R.string.app_detail_group_count,
                    groupTitle(group.kind) { smartListDisplayName(it, resources) }.asString(),
                    group.packages.size,
                ),
            )
        }
        items(group.packages, key = { "$prefix-$index-$it" }) { pkg -> PreviewAppRow(pkg) }
    }
}

/** Read-only row of the preview (not clickable). */
@Composable
private fun PreviewAppRow(packageName: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.RowMinHeightTwoLines)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = rememberAppIcon(packageName)
        if (icon != null) {
            Image(icon, contentDescription = null, modifier = Modifier.size(HmaDimens.AppIconSize))
        } else {
            Spacer(Modifier.size(HmaDimens.AppIconSize))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(rememberAppLabel(packageName), style = MaterialTheme.typography.bodyLarge)
            Text(
                packageName,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
        }
    }
}

internal fun groupTitle(kind: PreviewGroupKind, smartName: (String) -> String): UiText = when (kind) {
    PreviewGroupKind.AlsoHide -> UiText.Res(R.string.app_detail_group_also_hide)
    is PreviewGroupKind.List -> UiText.Res(R.string.app_detail_group_list, listOf(kind.name))
    is PreviewGroupKind.SmartList -> UiText.Res(R.string.app_detail_group_smart_list, listOf(smartName(kind.name)))
    PreviewGroupKind.NotAllowed -> UiText.Res(R.string.app_detail_group_not_allowed)
    PreviewGroupKind.AlwaysShow -> UiText.Res(R.string.app_detail_group_always_show)
    is PreviewGroupKind.AllowedByList -> UiText.Res(R.string.app_detail_group_allowed_by, listOf(kind.name))
    PreviewGroupKind.SystemApp -> UiText.Res(R.string.app_detail_group_system)
    PreviewGroupKind.Protected -> UiText.Res(R.string.app_detail_group_protected)
    PreviewGroupKind.GoogleServices -> UiText.Res(R.string.app_detail_group_google)
}

// endregion
