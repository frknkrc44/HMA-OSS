package org.frknkrc44.hma_oss.ui.compose.theme

import androidx.annotation.DrawableRes
import org.frknkrc44.hma_oss.R

/**
 * One icon per user-facing concept (DESIGN_SYSTEM.md §5). Use these instead of picking a
 * drawable per screen so the same concept looks the same everywhere.
 */
object HmaIcons {
    /** A restricted app / the "Restrict this app" switch. */
    @DrawableRes val Restricted = R.drawable.outline_shield_24

    /** The action of restricting an app (quick actions, first-run card). */
    @DrawableRes val Restrict = R.drawable.add_moderator_24px

    @DrawableRes val HideList = R.drawable.outline_hide_image_24

    @DrawableRes val AllowList = R.drawable.check_box_24px

    /** Lists in general, e.g. "Add lists". */
    @DrawableRes val Lists = R.drawable.outline_assignment_24

    @DrawableRes val SmartList = R.drawable.baseline_auto_awesome_24

    @DrawableRes val Profile = R.drawable.ic_outline_layers_24

    /** An app's own setting overrides. */
    @DrawableRes val SettingOverrides = R.drawable.settings_b_add_24

    /** Shared or built-in setting overrides from the Library. */
    @DrawableRes val SharedSettingOverrides = R.drawable.settings_account_box_24

    @DrawableRes val AlsoHide = HideList

    @DrawableRes val AlwaysShow = R.drawable.baseline_apps_24

    @DrawableRes
    fun listType(isWhitelist: Boolean): Int = if (isWhitelist) AllowList else HideList
}
