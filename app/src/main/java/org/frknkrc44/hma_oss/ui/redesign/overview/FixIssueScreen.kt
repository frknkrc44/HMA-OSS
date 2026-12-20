package org.frknkrc44.hma_oss.ui.redesign.overview

import android.content.Intent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen

@Composable
fun FixIssueScreen(viewModel: FixIssueViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.uninstallRequests.collect { packageName ->
            context.startActivity(Intent(Intent.ACTION_DELETE).apply { data = "package:$packageName".toUri() })
        }
    }

    HmaScreen(
        title = stringResource(R.string.overview_action_fix_issues),
        onBack = onBack,
        // This screen is the fix for the "limited" banner, so the banner would only point back here
        showReadOnlyBanner = false,
    ) { padding ->
        FixIssueContent(state = state, onModuleClick = viewModel::requestMigration, contentPadding = padding)
    }

    when (val current = dialog) {
        is FixIssueDialog.MigrateConfirm -> MigrateConfirmDialog(
            onMigrate = { viewModel.migrate(current.module, migrateData = true) },
            onUninstallOnly = { viewModel.migrate(current.module, migrateData = false) },
            onDismiss = viewModel::dismissDialog,
        )
        is FixIssueDialog.MigrateResult -> MessageDialog(
            title = stringResource(R.string.home_migrate_data),
            message = stringResource(
                if (current.success) R.string.home_migrate_data_completed else R.string.home_migrate_data_failed,
            ),
            onDismiss = viewModel::dismissDialog,
        )
        null -> Unit
    }
}

@Composable
fun FixIssueContent(
    state: FixIssueUiState,
    onModuleClick: (ConflictingModule) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val modules = state.modules
    if (modules != null && modules.isEmpty()) {
        EmptyState(
            icon = painterResource(R.drawable.ic_check_circle_24),
            title = stringResource(R.string.overview_fix_issues_empty_title),
            body = stringResource(R.string.overview_fix_issues_empty_body),
            modifier = modifier
                .fillMaxSize()
                .padding(contentPadding),
        )
        return
    }
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "intro") {
            Text(
                text = stringResource(R.string.overview_fix_issues_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
            )
        }
        if (modules == null) {
            item(key = "loading") {
                SkeletonRow(loadingDescription = stringResource(R.string.overview_fix_issues_loading))
            }
        } else {
            items(modules, key = { it.packageName }) { module ->
                AppRow(
                    label = module.label,
                    packageName = module.packageName,
                    icon = rememberAppIcon(module.packageName),
                    summary = stringResource(R.string.overview_fix_issues_row_summary),
                    trailing = AppRowTrailing.Chevron,
                    onClickLabel = stringResource(R.string.home_migrate_data),
                    onClick = { onModuleClick(module) },
                )
            }
        }
    }
}

@HmaPreviews
@Composable
private fun FixIssueContentPreview() {
    HmaTheme {
        Surface {
            FixIssueContent(
                state = FixIssueUiState(listOf(ConflictingModule("com.tsng.hidemyapplist", "Hide My Applist"))),
                onModuleClick = {},
                contentPadding = PaddingValues(),
            )
        }
    }
}

@HmaPreviews
@Composable
private fun FixIssueEmptyPreview() {
    HmaTheme {
        Surface {
            FixIssueContent(state = FixIssueUiState(emptyList()), onModuleClick = {}, contentPadding = PaddingValues())
        }
    }
}
