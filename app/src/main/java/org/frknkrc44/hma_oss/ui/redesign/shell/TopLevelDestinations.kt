package org.frknkrc44.hma_oss.ui.redesign.shell

import androidx.annotation.IdRes
import org.frknkrc44.hma_oss.R

/** Which navigation view MainActivity shows. */
enum class NavigationChrome { None, BottomBar, Rail }

/** The four top-level destinations reached from the navigation bar or rail. */
object TopLevelDestinations {
    /** In menu order; equal to the item ids of `menu_main_nav.xml`. */
    val ids: List<Int> = listOf(
        R.id.nav_overview,
        R.id.nav_apps,
        R.id.nav_library,
        R.id.nav_activity,
    )

    /** Width from which the navigation rail replaces the bottom bar. */
    const val RAIL_MIN_WIDTH_DP = 600

    fun isTopLevel(@IdRes destinationId: Int?): Boolean = destinationId != null && destinationId in ids

    /** The bar or rail is only shown on top-level destinations; every other screen is full height. */
    fun chromeFor(@IdRes destinationId: Int?, screenWidthDp: Int): NavigationChrome = when {
        !isTopLevel(destinationId) -> NavigationChrome.None
        screenWidthDp >= RAIL_MIN_WIDTH_DP -> NavigationChrome.Rail
        else -> NavigationChrome.BottomBar
    }
}
