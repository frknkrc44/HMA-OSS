package org.frknkrc44.hma_oss.ui.redesign.shell

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.IdRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavOptions
import androidx.navigation.findNavController
import icu.nullptr.hidemyapplist.ui.util.AccessibilityUtils
import org.frknkrc44.hma_oss.R

/**
 * Navigation for Compose screens hosted in the Fragment navigation graph.
 *
 * Use [navigate] for detail screens (same animations as the legacy `Fragment.navigate`) and
 * [navigateToTopLevel] to switch tabs exactly like the navigation bar does.
 */
class HmaNavigator(
    val navController: NavController,
    private val context: Context,
    private val intercept: ((destinationId: Int, args: Bundle?) -> Boolean)? = null,
    private val onNavigateUp: (() -> Unit)? = null,
) {

    private val animationsEnabled get() = AccessibilityUtils.isAnimationEnabled(context.contentResolver)

    fun navigate(@IdRes resId: Int, args: Bundle? = null) {
        if (intercept?.invoke(resId, args) == true) return
        val options = if (animationsEnabled) detailNavOptions else null
        navController.navigate(resId, args, options)
    }

    /** Switches to a top-level destination, keeping each tab's back stack. */
    fun navigateToTopLevel(@IdRes resId: Int) {
        val options = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setPopUpTo(navController.graph.findStartDestination().id, inclusive = false, saveState = true)
            .build()
        navController.navigate(resId, null, options)
    }

    /** Leaves the current screen; inside a detail pane this closes the pane. */
    fun navigateUp(): Boolean {
        val close = onNavigateUp ?: return navController.navigateUp()
        close()
        return true
    }

    /**
     * A navigator that first offers [navigate] calls to [intercept] (true = handled), e.g. to show
     * a destination in a detail pane instead of full screen.
     */
    fun intercepting(intercept: (destinationId: Int, args: Bundle?) -> Boolean): HmaNavigator =
        HmaNavigator(navController, context, intercept, onNavigateUp)

    /** Opens [uri] in a browser; returns false if no app can handle it. */
    fun openUri(uri: Uri): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private companion object {
        val detailNavOptions: NavOptions = NavOptions.Builder()
            .setEnterAnim(R.anim.activity_open_enter)
            .setExitAnim(R.anim.activity_open_exit)
            .setPopEnterAnim(R.anim.activity_close_enter)
            .setPopExitAnim(R.anim.activity_close_exit)
            .build()
    }
}

/**
 * The [HmaNavigator] of the enclosing NavHostFragment, or null outside of one (previews, tests).
 * Inside a detail pane ([LocalDetailPaneHost]) it closes the pane on `navigateUp()` and lets the
 * pane intercept destinations.
 */
@Composable
fun rememberHmaNavigator(): HmaNavigator? {
    val view = LocalView.current
    val context = LocalContext.current
    val pane = LocalDetailPaneHost.current
    return remember(view, context, pane) {
        runCatching { view.findNavController() }.getOrNull()?.let { controller ->
            if (pane == null) {
                HmaNavigator(controller, context)
            } else {
                HmaNavigator(controller, context, pane.intercept, pane.onClose)
            }
        }
    }
}
