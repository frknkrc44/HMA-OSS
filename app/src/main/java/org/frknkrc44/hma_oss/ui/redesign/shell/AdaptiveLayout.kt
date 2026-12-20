package org.frknkrc44.hma_oss.ui.redesign.shell

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors

/** How a list screen (Apps, Library) arranges its list and the selected item's detail. */
enum class PaneMode {
    /** List only; opening an item navigates to its full-screen destination. */
    Single,

    /** List and detail side by side. */
    ListDetail,
}

/** Window-size rules of the redesigned UI (see INFORMATION_ARCHITECTURE.md §6). */
object AdaptiveLayout {
    /** Window width from which Apps and Library show list and detail side by side. */
    const val LIST_DETAIL_MIN_WIDTH_DP = 840

    /** Content of single-pane screens is centered and limited to this width. */
    const val MAX_CONTENT_WIDTH_DP = 840

    /** Below this window height (landscape phones) top-level screens use a small top app bar. */
    const val COMPACT_HEIGHT_MAX_DP = 480

    const val LIST_PANE_MIN_WIDTH_DP = 320
    const val LIST_PANE_MAX_WIDTH_DP = 412

    fun paneMode(windowWidthDp: Int): PaneMode =
        if (windowWidthDp >= LIST_DETAIL_MIN_WIDTH_DP) PaneMode.ListDetail else PaneMode.Single

    fun isCompactHeight(windowHeightDp: Int): Boolean = windowHeightDp in 1 until COMPACT_HEIGHT_MAX_DP

    /** Width of the list pane: 40 % of [availableWidthDp], within 320–412 dp. */
    fun listPaneWidthDp(availableWidthDp: Float): Float =
        (availableWidthDp * 0.4f).coerceIn(LIST_PANE_MIN_WIDTH_DP.toFloat(), LIST_PANE_MAX_WIDTH_DP.toFloat())

    /**
     * The item to open full screen because the window is too narrow for two panes while
     * [selected] (the item of the detail pane) is still set, e.g. after a rotation or fold.
     * Null while the width is unknown (0, before the first layout) so nothing is opened by mistake.
     */
    fun <T : Any> pendingFullScreen(windowWidthDp: Int, selected: T?): T? =
        if (windowWidthDp > 0 && paneMode(windowWidthDp) == PaneMode.Single) selected else null
}

/** Width of the app window in dp; 0 before the first layout. Follows rotation, folding and resizing. */
@Composable
fun currentWindowWidthDp(): Int = LocalWindowInfo.current.containerDpSize.width.value.toInt()

/** [AdaptiveLayout.paneMode] for the current window. */
@Composable
fun currentPaneMode(): PaneMode = AdaptiveLayout.paneMode(currentWindowWidthDp())

/** Whether the window is short (landscape phone); see [AdaptiveLayout.isCompactHeight]. */
@Composable
fun isCompactHeight(): Boolean = AdaptiveLayout.isCompactHeight(LocalWindowInfo.current.containerDpSize.height.value.toInt())

/**
 * Set around a detail screen embedded in the right pane of a list-detail layout.
 *
 * [HmaNavigator]s remembered inside the pane close it on `navigateUp()` (back arrow, "deleted"
 * flows) and offer destinations to [intercept] first, so the layout can show them in the pane
 * instead of full screen. [HmaScreen] shows a close button instead of the back arrow and no
 * read-only banner (the list pane already shows it).
 */
@Stable
class DetailPaneHost(
    val onClose: () -> Unit,
    val intercept: (destinationId: Int, args: Bundle?) -> Boolean = { _, _ -> false },
)

val LocalDetailPaneHost = staticCompositionLocalOf<DetailPaneHost?> { null }

/**
 * Two panes side by side: [list] with a width from [AdaptiveLayout.listPaneWidthDp] and
 * [detail] taking the rest, separated by a divider. Each pane only receives the window insets
 * of its own edge.
 */
@Composable
fun ListDetailLayout(
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val listWidth = AdaptiveLayout.listPaneWidthDp(maxWidth.value).dp
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .width(listWidth)
                    .fillMaxHeight()
                    .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
            ) { list() }
            VerticalDivider()
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
            ) { detail() }
        }
    }
}

/**
 * Detail pane content with its own [ViewModelStoreOwner] per [key]: ViewModels created inside
 * (with `viewModel(factory = …)`) belong to the shown item and are cleared when another item is
 * shown or the pane leaves the composition, so browsing many items doesn't accumulate them.
 */
@Composable
fun DetailPane(
    key: Any,
    host: DetailPaneHost,
    content: @Composable () -> Unit,
) {
    val owner = remember(key) { PaneViewModelStoreOwner() }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(
        LocalViewModelStoreOwner provides owner,
        LocalDetailPaneHost provides host,
    ) {
        content()
    }
}

private class PaneViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}


/** Content of a detail pane while nothing is selected, e.g. "Select an app". */
@Composable
fun DetailPanePlaceholder(icon: Painter, title: String, body: String?, modifier: Modifier = Modifier) {
    val background = if (MaterialTheme.hmaColors.isWallpaperMode) Color.Transparent else MaterialTheme.colorScheme.background
    Box(
        modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(icon = icon, title = title, body = body, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}
