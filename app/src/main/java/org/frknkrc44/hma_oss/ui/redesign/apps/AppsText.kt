package org.frknkrc44.hma_oss.ui.redesign.apps

import android.content.res.Resources
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.util.smartListDisplayName

/** [RowSummaryText] backed by string resources. */
class ResourceRowSummaryText(private val resources: Resources) : RowSummaryText {
    override fun mode(useWhitelist: Boolean): String =
        resources.getString(if (useWhitelist) R.string.apps_summary_show_only else R.string.apps_summary_hide)

    override fun profile(name: String): String = resources.getString(R.string.apps_summary_profile, name)

    override fun profileOutOfSync(name: String): String =
        resources.getString(R.string.apps_summary_profile_out_of_sync, name)

    override fun smartListName(name: String): String =
        smartListDisplayName(name, resources)

    override fun listJoin(first: String, second: String): String =
        resources.getString(R.string.apps_summary_list_join, first, second)

    override fun more(names: String, count: Int): String = resources.getString(R.string.apps_summary_more, names, count)

    override fun appCount(count: Int): String = resources.getQuantityString(R.plurals.apps_summary_apps, count, count)

    override fun settingOverrides(count: Int): String =
        resources.getQuantityString(R.plurals.apps_summary_setting_overrides, count, count)

    override fun nothingYet(useWhitelist: Boolean): String = resources.getString(
        if (useWhitelist) R.string.apps_summary_nothing_allowed else R.string.apps_summary_nothing_hidden,
    )

    override fun join(first: String, second: String): String =
        resources.getString(R.string.apps_summary_join, first, second)
}

/** Snackbar text for a successful edit. */
fun AppsMessage.text(resources: Resources): String {
    fun withSkipped(base: String, skipped: Int) =
        if (skipped > 0) resources.getQuantityString(R.plurals.apps_msg_skipped, skipped, base, skipped) else base

    return when (this) {
        is AppsMessage.Restricted -> resources.getQuantityString(R.plurals.apps_msg_restricted, count, count)
        is AppsMessage.Unrestricted -> resources.getQuantityString(R.plurals.apps_msg_unrestricted, count, count)
        is AppsMessage.ListsAdded -> withSkipped(
            resources.getQuantityString(R.plurals.apps_msg_lists_added, appCount, appCount),
            skippedApps,
        )
        is AppsMessage.ProfileApplied ->
            resources.getQuantityString(R.plurals.apps_msg_profile_applied, count, profileName, count)
        is AppsMessage.SetupCopied -> withSkipped(
            resources.getQuantityString(R.plurals.apps_msg_copied, count, sourceLabel, count),
            skippedApps,
        )
        is AppsMessage.SetUpTogether -> withSkipped(
            resources.getQuantityString(R.plurals.apps_msg_set_up_together, count, count),
            skippedApps,
        )
    }
}

/** Text for an edit that succeeded without changing anything. */
fun AppsMessage.unchangedText(resources: Resources): String = when {
    this is AppsMessage.ListsAdded && skippedApps > 0 -> resources.getString(R.string.apps_msg_lists_none_compatible)
    else -> resources.getString(R.string.apps_msg_nothing_changed)
}
