package org.frknkrc44.hma_oss.ui.redesign.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import icu.nullptr.hidemyapplist.service.PrefManager
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyPackages

/**
 * Copy of these options whose hint also warns on risky rows ([RiskyPackages]); an existing hint is
 * kept and joined with [riskyHint] by [join].
 */
fun AppPickerOptions.withRiskyHint(
    riskyHint: String,
    join: (String, String) -> String,
    isRisky: (String) -> Boolean,
): AppPickerOptions {
    val base = hint
    return AppPickerOptions(
        excludePackages = excludePackages,
        hint = { row, selected ->
            val own = base(row, selected)
            when {
                !isRisky(row.packageName) -> own
                own == null -> riskyHint
                else -> join(own, riskyHint)
            }
        },
        disabledReason = disabledReason,
        confirmLabel = confirmLabel,
        includeManagerApp = includeManagerApp,
    )
}

/** [withRiskyHint] for pickers that restrict or change the setup of the selected apps. */
@Composable
fun AppPickerOptions.withRiskyHint(): AppPickerOptions {
    val resources = LocalResources.current
    val bypass = PrefManager.bypassRiskyPackageWarning
    return remember(this, resources, bypass) {
        if (bypass) {
            this
        } else {
            withRiskyHint(
                riskyHint = resources.getString(R.string.app_picker_risky_hint),
                join = { first, second -> resources.getString(R.string.app_picker_hint_pair, first, second) },
                isRisky = { RiskyPackages.isRisky(it, bypass = false) },
            )
        }
    }
}
