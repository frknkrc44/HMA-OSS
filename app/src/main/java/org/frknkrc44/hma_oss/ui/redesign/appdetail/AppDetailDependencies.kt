package org.frknkrc44.hma_oss.ui.redesign.appdetail

import android.content.res.Resources
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.DependencyReason
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.StatusBanner
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

/** Rows shown before "Show all". */
private const val NEEDS_COLLAPSED_COUNT = 3

/** Text of one [DependencyReason]. */
fun DependencyReason.text(resources: Resources): String = when (this) {
    DependencyReason.GooglePlayServices -> resources.getString(R.string.app_detail_needs_reason_play_services)
    DependencyReason.PushMessaging -> resources.getString(R.string.app_detail_needs_reason_push)
    DependencyReason.PlayStoreBilling -> resources.getString(R.string.app_detail_needs_reason_billing)
    DependencyReason.PlayLicensing -> resources.getString(R.string.app_detail_needs_reason_licensing)
    is DependencyReason.SharedLibrary -> resources.getString(R.string.app_detail_needs_reason_library, libraryName)
}

/** All reasons of a dependency in one line: "Google Play services, Push messaging". */
fun reasonsText(reasons: Collection<DependencyReason>, resources: Resources): String =
    reasons.map { it.text(resources) }.distinct()
        .reduceOrNull { a, b -> resources.getString(R.string.app_detail_needs_reason_join, a, b) }
        .orEmpty()

/**
 * "Needs" section of an app: the packages it needs (with whether its setup hides them), a
 * warning with a one-tap fix when it hides some, and "Used by" for apps other apps need.
 * Shows nothing when there is neither.
 */
@Composable
internal fun DependenciesSection(
    state: AppDetailUiState,
    onOpenApp: (String) -> Unit,
    onAlwaysShow: () -> Unit,
    onOpenUsedBy: () -> Unit,
) {
    if (state.target !is DetailTarget.App) return
    val deps = state.dependencies
    val usedBy = deps.usedBy.orEmpty()
    if (deps.needs.isEmpty() && usedBy.isEmpty()) return
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current

    HorizontalDivider(Modifier.padding(top = 8.dp))
    if (deps.needs.isNotEmpty()) {
        SectionHeader(stringResource(R.string.app_detail_needs))
        val hidden = deps.hiddenNeeds
        if (state.enabled && hidden.isNotEmpty()) {
            Box(Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp)) {
                StatusBanner(
                    title = pluralStringResource(R.plurals.app_detail_needs_warning_title, hidden.size, hidden.size),
                    body = stringResource(R.string.app_detail_needs_warning_body),
                    variant = StatusBannerVariant.Warning,
                    actionLabel = if (readOnly) null else stringResource(R.string.app_detail_needs_always_show),
                    onAction = onAlwaysShow,
                )
            }
        }
        Text(
            text = stringResource(R.string.app_detail_needs_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
        )
        var expanded by rememberSaveable { mutableStateOf(false) }
        val shown = if (expanded) deps.needs else deps.needs.take(NEEDS_COLLAPSED_COUNT)
        shown.forEach { row ->
            DependencyRow(
                row = row,
                reasons = reasonsText(row.reasons, resources),
                restricted = state.enabled,
                onClick = { onOpenApp(row.packageName) },
            )
        }
        if (deps.needs.size > NEEDS_COLLAPSED_COUNT) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(
                    if (expanded) {
                        stringResource(R.string.app_detail_needs_show_less)
                    } else {
                        pluralStringResource(R.plurals.app_detail_needs_show_all, deps.needs.size, deps.needs.size)
                    },
                )
            }
        }
    }
    if (usedBy.isNotEmpty()) {
        SettingRow(
            title = pluralStringResource(R.plurals.app_detail_used_by, usedBy.size, usedBy.size),
            summary = stringResource(R.string.app_detail_used_by_summary),
            icon = painterResource(R.drawable.baseline_apps_24),
            trailing = SettingRowTrailing.Chevron,
            onClick = onOpenUsedBy,
        )
    }
}

/** One package the app needs: icon, label, reasons and whether the app can see it. */
@Composable
private fun DependencyRow(row: DependencyRowUi, reasons: String, restricted: Boolean, onClick: () -> Unit) {
    val hidden = restricted && row.hidden
    val stateText = stringResource(if (hidden) R.string.app_detail_needs_hidden else R.string.app_detail_needs_visible)
    val stateColor = if (hidden) MaterialTheme.hmaColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.RowMinHeightTwoLines)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.app_detail_needs_open, row.label),
                onClick = onClick,
            )
            .semantics { stateDescription = stateText }
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(row.packageName)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (reasons.isNotEmpty()) {
                Text(
                    text = reasons,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hidden) {
                Icon(
                    painterResource(R.drawable.ic_warning_24),
                    contentDescription = null,
                    tint = stateColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = stateText,
                style = MaterialTheme.typography.labelMedium,
                color = stateColor,
                modifier = Modifier.widthIn(max = 144.dp),
            )
        }
    }
}

@Composable
private fun AppIcon(packageName: String) {
    val icon = rememberAppIcon(packageName)
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(HmaDimens.AppIconSize))
    } else {
        Spacer(Modifier.size(HmaDimens.AppIconSize))
    }
}

/** Apps that need [appLabel]; tapping one opens it. */
@Composable
internal fun UsedByDialog(appLabel: String, rows: List<UsedByRowUi>, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_detail_used_by_title, appLabel)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(rows, key = { it.packageName }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = HmaDimens.RowMinHeightOneLine)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.app_detail_needs_open, row.label),
                                onClick = { onOpen(row.packageName) },
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(row.packageName)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.label, style = MaterialTheme.typography.bodyLarge)
                            if (row.label != row.packageName) {
                                Text(
                                    row.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.MiddleEllipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.app_detail_used_by_close)) }
        },
    )
}
