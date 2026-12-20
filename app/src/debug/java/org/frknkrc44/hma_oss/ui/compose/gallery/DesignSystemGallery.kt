package org.frknkrc44.hma_oss.ui.compose.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.ExpandableSection
import org.frknkrc44.hma_oss.ui.compose.components.FilterChipRow
import org.frknkrc44.hma_oss.ui.compose.components.FilterOption
import org.frknkrc44.hma_oss.ui.compose.components.ListRow
import org.frknkrc44.hma_oss.ui.compose.components.ProfileRow
import org.frknkrc44.hma_oss.ui.compose.components.ReviewChoice
import org.frknkrc44.hma_oss.ui.compose.components.ReviewSheet
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SelectionTopBar
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.components.StatusBanner
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.frknkrc44.hma_oss.ui.compose.components.SummaryChip
import org.frknkrc44.hma_oss.ui.compose.components.rememberUndoTimeoutMillis
import org.frknkrc44.hma_oss.ui.compose.components.showUndoSnackbar
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * Debug-only gallery of every design-system component, with interactive state.
 * Host it from a debug build (e.g. `composeView { DesignSystemGallery() }`) or open its preview.
 * Sample text is hard-coded on purpose: this file is not shipped in release builds.
 */
@Composable
fun DesignSystemGallery(modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoTimeout = rememberUndoTimeoutMillis()

    val apps = remember { listOf("com.example.bank", "com.example.wallet", "com.example.game") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableStateOf(setOf("all")) }
    var restricted by remember { mutableStateOf(true) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var pureBlack by remember { mutableStateOf(false) }
    var showReview by remember { mutableStateOf(false) }
    var reviewChoice by remember { mutableStateOf("merge") }
    var showConfirm by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf("") }

    val androidIcon = painterResource(R.drawable.outline_android_24)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            if (selected.isNotEmpty()) {
                SelectionTopBar(
                    title = "${selected.size} selected",
                    onClose = { selected = emptySet() },
                    closeContentDescription = "Exit selection",
                    actions = {
                        IconButton(onClick = { showReview = true }) {
                            Icon(painterResource(R.drawable.ic_outline_layers_24), contentDescription = "Apply profile")
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item { SectionHeader("Status banners") }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBanner("Protection active", StatusBannerVariant.Success, body = "12 restricted apps")
                    StatusBanner("Module not hooked", StatusBannerVariant.Warning, body = "Reboot after enabling the module.", actionLabel = "Learn more", onAction = {})
                    StatusBanner("Service not running", StatusBannerVariant.Error, body = "Changes are read-only.", actionLabel = "Retry", onAction = {})
                    StatusBanner("Update available", StatusBannerVariant.Info, actionLabel = "Update", onAction = {})
                }
            }

            item { SectionHeader("Filters") }
            item {
                FilterChipRow(
                    options = listOf(
                        FilterOption("all", "All"),
                        FilterOption("restricted", "Restricted"),
                        FilterOption("unrestricted", "Not restricted"),
                        FilterOption("system", "System"),
                    ),
                    selected = filter,
                    onSelectionChange = { filter = it },
                )
            }

            item { SectionHeader("Apps (long-press to select)") }
            apps.forEach { pkg ->
                item(key = pkg) {
                    val inSelection = selected.isNotEmpty()
                    val isSelected = pkg in selected
                    AppRow(
                        label = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                        packageName = pkg,
                        icon = androidIcon,
                        summary = "Hide · Banking profile",
                        trailing = when {
                            inSelection -> AppRowTrailing.Checkbox(isSelected)
                            pkg.endsWith("game") -> AppRowTrailing.Switch(restricted, { restricted = it }, "Restrict")
                            else -> AppRowTrailing.Chevron
                        },
                        stateDescription = if (inSelection) (if (isSelected) "Selected" else "Not selected") else null,
                        onClickLabel = if (inSelection) null else "Open settings",
                        onClick = {
                            if (inSelection) selected = if (isSelected) selected - pkg else selected + pkg
                        },
                        onLongClick = { selected = selected + pkg },
                        onLongClickLabel = "Select",
                    )
                }
            }
            item { SkeletonRow(loadingDescription = "Loading") }

            item { HorizontalDivider() }
            item { SectionHeader("Library", actionLabel = "New list", onAction = {}) }
            item { ProfileRow(name = "Banking", summary = "Hide · 3 lists", usage = "Used by 4 apps", onClick = {}) }
            item { ProfileRow(name = "Strict", summary = "Allow · 1 list", warning = "Out of sync", onClick = {}) }
            item { ListRow(title = "Banking apps", subtitle = "12 apps · used by 3", icon = painterResource(R.drawable.outline_hide_image_24), onClick = {}) }
            item { ListRow(title = "Root & modding", subtitle = "Smart list · 5 apps", icon = painterResource(R.drawable.outline_shield_24), smart = true, onClick = {}) }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SummaryChip(label = "Banking apps", count = "12", onClick = {})
                    SummaryChip(label = "Root & modding", smart = true, onRemove = {}, removeLabel = "Remove Root & modding")
                }
            }

            item {
                ExpandableSection(
                    title = "Advanced",
                    summary = "Settings rows",
                    expanded = advancedExpanded,
                    onExpandedChange = { advancedExpanded = it },
                    expandedStateDescription = "Expanded",
                    collapsedStateDescription = "Collapsed",
                ) {
                    SettingRow(
                        title = "Pure black theme",
                        icon = painterResource(R.drawable.outline_dark_mode_24),
                        trailing = SettingRowTrailing.Switch(pureBlack) { pureBlack = it },
                    )
                    SettingRow(title = "Language", summary = "System default", trailing = SettingRowTrailing.Chevron, onClick = {})
                }
            }

            item { SectionHeader("Sheets & snackbar") }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showReview = true }) { Text("Review sheet") }
                    Button(onClick = { showConfirm = true }) { Text("Confirm sheet") }
                    Button(onClick = {
                        scope.launch {
                            val undone = snackbarHostState.showUndoSnackbar("Restriction removed", "Undo", undoTimeout)
                            lastResult = if (undone) "Undone" else "Kept"
                        }
                    }) { Text("Undo snackbar") }
                    if (lastResult.isNotEmpty()) Text("Last result: $lastResult")
                }
            }

            item {
                EmptyState(
                    icon = painterResource(R.drawable.inbox_text_24),
                    title = "No restricted apps",
                    body = "Restricted apps only see the apps you allow.",
                    actionLabel = "Restrict an app",
                    onAction = {},
                )
            }
        }
    }

    if (showReview) {
        ReviewSheet(
            title = "Apply profile to ${selected.size.coerceAtLeast(1)} apps",
            summary = "Banking profile will be applied.",
            choices = listOf(
                ReviewChoice("merge", "Merge", "Keep existing lists and add the profile's."),
                ReviewChoice("replace", "Replace", "Discard the current setup."),
            ),
            selectedChoice = reviewChoice,
            onChoiceSelected = { reviewChoice = it },
            destructive = reviewChoice == "replace",
            confirmLabel = "Apply",
            dismissLabel = "Cancel",
            onConfirm = { showReview = false; selected = emptySet() },
            onDismissRequest = { showReview = false },
        )
    }
    if (showConfirm) {
        ConfirmSheet(
            title = "Remove restriction?",
            consequence = "This app will see all installed apps again.",
            confirmLabel = "Remove",
            dismissLabel = "Cancel",
            icon = painterResource(R.drawable.outline_delete_24),
            onConfirm = { showConfirm = false },
            onDismissRequest = { showConfirm = false },
        )
    }
}

@HmaPreviews
@Composable
private fun DesignSystemGalleryPreview() {
    HmaTheme { DesignSystemGallery() }
}
