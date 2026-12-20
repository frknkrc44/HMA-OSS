package org.frknkrc44.hma_oss.ui.redesign.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.util.WikiUtils
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.data.StatusRepository
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors

/**
 * True while the service cannot accept config writes (see [StatusRepository.isReadOnly]).
 * Provided by [HmaScreen]; screens disable editing controls when it is true. Writes are also
 * rejected by `ConfigRepository` with `ConfigError.ReadOnly`.
 */
val LocalReadOnly = compositionLocalOf { false }

private val PreviewStatus = ServiceStatus.Active(
    serviceVersion = 1,
    serviceVersionName = null,
    filterCount = 0,
    restrictedCount = 0,
    hooksLoading = false,
)

/** Live [StatusRepository] status; a fixed "active" status in previews. */
@Composable
fun collectServiceStatus(): ServiceStatus {
    if (LocalInspectionMode.current) return PreviewStatus
    val status by StatusRepository.instance.status.collectAsStateWithLifecycle()
    return status
}

/**
 * Standard scaffold for redesigned screens.
 *
 * - Top-level screens (`onBack == null`): medium top app bar that collapses on scroll and a
 *   Settings action. MainActivity's navigation bar/rail already takes the navigation-bar inset.
 * - Detail screens (`onBack != null`): small top app bar with a back arrow.
 * - While [serviceStatus] is read-only a banner explains why above the content (disable with
 *   [showReadOnlyBanner], e.g. on Overview which shows its own status) and [LocalReadOnly] is true.
 *
 * [content] receives start/end/bottom padding for window insets (and snackbars/FAB are placed
 * above them); apply it as `contentPadding` of scrolling lists so they draw edge-to-edge.
 * The top bar and banner are already accounted for.
 *
 * Adaptive behavior (INFORMATION_ARCHITECTURE.md §6):
 * - On wide windows the banner and [content] are centered and at most [maxContentWidth] wide;
 *   the horizontal inset padding is then applied outside that column, so [content] gets 0
 *   start/end padding whenever the column doesn't touch a window edge.
 * - On short windows (landscape phones) top-level screens use the small top app bar.
 * - Inside a detail pane ([LocalDetailPaneHost]) [onBack] is shown as a close button and the
 *   read-only banner is left to the list pane.
 *
 * @param topBar replaces the default top app bar, e.g. with a `SelectionTopBar`.
 * @param maxContentWidth [Dp.Unspecified] lets the content use the full width (e.g. a screen
 * that lays out its own panes).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HmaScreen(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    showSettingsAction: Boolean = onBack == null,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    floatingActionButton: @Composable () -> Unit = {},
    showReadOnlyBanner: Boolean = true,
    serviceStatus: ServiceStatus = collectServiceStatus(),
    topBar: (@Composable () -> Unit)? = null,
    maxContentWidth: Dp = AdaptiveLayout.MAX_CONTENT_WIDTH_DP.dp,
    content: @Composable (PaddingValues) -> Unit,
) {
    val navigator = rememberHmaNavigator()
    val inPane = LocalDetailPaneHost.current != null
    val isTopLevel = onBack == null
    val largeTopBar = isTopLevel && !isCompactHeight()
    val scrollBehavior = if (largeTopBar) {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    } else {
        TopAppBarDefaults.pinnedScrollBehavior()
    }
    val wallpaperMode = MaterialTheme.hmaColors.isWallpaperMode
    val readOnly = serviceStatus.isReadOnly
    val bannerSpec = if (showReadOnlyBanner && !inPane) serviceStatus.readOnlyBanner() else null

    val allActions: @Composable RowScope.() -> Unit = {
        actions()
        if (showSettingsAction) {
            IconButton(onClick = { navigator?.navigate(R.id.nav_settings_v2) }) {
                Icon(
                    painter = painterResource(R.drawable.outline_settings_24),
                    contentDescription = stringResource(R.string.shell_action_settings),
                )
            }
        }
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = topBar ?: {
            BoxWithConstraints {
                // Keeps the title aligned with the centered content column on wide windows
                val margin = if (maxContentWidth == Dp.Unspecified) 0.dp else ((maxWidth - maxContentWidth) / 2).coerceAtLeast(0.dp)
                HmaTopAppBar(
                    title = title,
                    subtitle = subtitle,
                    onBack = onBack,
                    backIsClose = inPane,
                    largeTopBar = largeTopBar,
                    actions = allActions,
                    scrollBehavior = scrollBehavior,
                    wallpaperMode = wallpaperMode,
                    windowInsets = TopAppBarDefaults.windowInsets.union(WindowInsets(left = margin, right = margin)),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = floatingActionButton,
        containerColor = if (wallpaperMode) Color.Transparent else MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { inner ->
        val layoutDirection = LocalLayoutDirection.current
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(top = inner.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            val insetStart = inner.calculateStartPadding(layoutDirection)
            val insetEnd = inner.calculateEndPadding(layoutDirection)
            val columnWidth = if (maxContentWidth == Dp.Unspecified) maxWidth else min(maxWidth, maxContentWidth)
            // Space on each side of the centered column; insets only reach the content where it's smaller.
            val margin = (maxWidth - columnWidth) / 2
            val start = (insetStart - margin).coerceAtLeast(0.dp)
            val end = (insetEnd - margin).coerceAtLeast(0.dp)
            Column(
                Modifier
                    .fillMaxHeight()
                    .width(columnWidth),
            ) {
                if (bannerSpec != null) {
                    ReadOnlyBanner(
                        spec = bannerSpec,
                        onAction = bannerSpec.action?.let { action ->
                            { navigator?.handle(action) ?: Unit }
                        },
                        modifier = Modifier.padding(
                            start = start + HmaDimens.ScreenPadding,
                            end = end + HmaDimens.ScreenPadding,
                            top = 4.dp,
                            bottom = 4.dp,
                        ),
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    CompositionLocalProvider(LocalReadOnly provides readOnly) {
                        content(PaddingValues(start = start, end = end, bottom = inner.calculateBottomPadding()))
                    }
                }
            }
        }
    }
}

private fun HmaNavigator.handle(action: ReadOnlyAction) {
    when (action) {
        ReadOnlyAction.FixIssues -> navigate(R.id.nav_fix_issue)
        ReadOnlyAction.OpenSettings -> navigate(R.id.nav_settings_v2)
        ReadOnlyAction.HowToActivate, ReadOnlyAction.LearnMore -> openUri(WikiUtils.mainPageURL)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HmaTopAppBar(
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    backIsClose: Boolean,
    largeTopBar: Boolean,
    actions: @Composable RowScope.() -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    wallpaperMode: Boolean,
    windowInsets: WindowInsets,
) {
    val titleContent: @Composable () -> Unit = {
        Column {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val colors: TopAppBarColors = if (wallpaperMode) {
        TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    } else {
        TopAppBarDefaults.topAppBarColors()
    }

    if (largeTopBar) {
        MediumTopAppBar(
            title = titleContent,
            actions = actions,
            colors = colors,
            windowInsets = windowInsets,
            scrollBehavior = scrollBehavior,
        )
    } else {
        TopAppBar(
            title = titleContent,
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(
                                if (backIsClose) R.drawable.ic_close_24 else R.drawable.baseline_arrow_back_24,
                            ),
                            contentDescription = stringResource(
                                if (backIsClose) R.string.shell_close_pane else R.string.shell_navigate_up,
                            ),
                        )
                    }
                }
            },
            actions = actions,
            colors = colors,
            windowInsets = windowInsets,
            scrollBehavior = scrollBehavior,
        )
    }
}

@HmaPreviews
@Composable
private fun HmaScreenTopLevelReadOnlyPreview() {
    HmaTheme {
        Surface {
            HmaScreen(title = "Apps", serviceStatus = ServiceStatus.NotRunning) { padding ->
                EmptyState(
                    icon = painterResource(R.drawable.inbox_text_24),
                    title = "No restricted apps",
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@HmaPreviews
@Composable
private fun HmaScreenDetailPreview() {
    HmaTheme {
        Surface {
            HmaScreen(title = "Bank", subtitle = "com.example.bank", onBack = {}) { padding ->
                EmptyState(
                    icon = painterResource(R.drawable.inbox_text_24),
                    title = "Nothing here yet",
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}
