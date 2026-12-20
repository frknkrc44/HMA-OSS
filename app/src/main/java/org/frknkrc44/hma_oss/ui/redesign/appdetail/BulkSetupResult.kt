package org.frknkrc44.hma_oss.ui.redesign.appdetail

import android.os.Bundle
import androidx.core.os.bundleOf
import org.frknkrc44.hma_oss.data.CopyChange
import org.frknkrc44.hma_oss.data.EditResult

/**
 * Fragment result sent by the bulk setup editor once its draft was applied, so the Apps tab can
 * leave selection mode and show the Undo snackbar.
 *
 * @param appCount apps whose setup was written
 * @param detachedFromProfile apps unlinked from their profile by the change
 * @param changed false when nothing had to be saved
 * @param skippedApps merged apps where some lists were skipped because of their mode
 */
data class BulkSetupResult(
    val appCount: Int,
    val detachedFromProfile: Set<String>,
    val changed: Boolean,
    val skippedApps: Int = 0,
) {
    companion object {
        const val KEY = "bulk_setup"
        private const val ARG_COUNT = "count"
        private const val ARG_DETACHED = "detached"
        private const val ARG_CHANGED = "changed"
        private const val ARG_SKIPPED = "skipped"

        fun of(result: EditResult.Success<CopyChange>) = BulkSetupResult(
            appCount = (result.value.replaced + result.value.merged).size,
            detachedFromProfile = result.detachedFromProfile,
            changed = result.changed,
            skippedApps = result.value.skippedLists.size,
        )

        fun toBundle(result: EditResult.Success<CopyChange>): Bundle = of(result).let {
            bundleOf(
                ARG_COUNT to it.appCount,
                ARG_DETACHED to ArrayList(it.detachedFromProfile),
                ARG_CHANGED to it.changed,
                ARG_SKIPPED to it.skippedApps,
            )
        }

        fun fromBundle(bundle: Bundle) = BulkSetupResult(
            appCount = bundle.getInt(ARG_COUNT),
            detachedFromProfile = bundle.getStringArrayList(ARG_DETACHED)?.toSet().orEmpty(),
            changed = bundle.getBoolean(ARG_CHANGED, true),
            skippedApps = bundle.getInt(ARG_SKIPPED),
        )
    }
}
