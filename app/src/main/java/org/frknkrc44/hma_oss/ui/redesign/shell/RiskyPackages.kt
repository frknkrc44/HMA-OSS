package org.frknkrc44.hma_oss.ui.redesign.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.service.PrefManager
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet

/**
 * Packages that can break Google services on the device when restricted (Google Play services,
 * Google Services Framework, Play Store). The legacy UI asked before configuring them unless
 * `PrefManager.bypassRiskyPackageWarning` is set; [RiskyConfirmState] does the same for every
 * operation that restricts or changes the setup of several apps.
 */
object RiskyPackages {
    val defaultRisky: List<String> get() = Constants.riskyPackages.asList()

    fun isRisky(packageName: String, bypass: Boolean, risky: Collection<String> = defaultRisky): Boolean =
        !bypass && packageName in risky

    /** Risky packages of [packages] in input order, without duplicates; empty when [bypass] is set. */
    fun affected(
        packages: Iterable<String>,
        bypass: Boolean,
        risky: Collection<String> = defaultRisky,
    ): List<String> = if (bypass) emptyList() else packages.filter { it in risky }.distinct()

    /** [affected] with the user's bypass preference. */
    fun affected(packages: Iterable<String>): List<String> =
        affected(packages, PrefManager.bypassRiskyPackageWarning)
}

/**
 * Asks before an operation restricts or changes the setup of risky packages. Call [guard] with the
 * packages the operation would restrict or modify; `proceed` receives the packages to leave out
 * (empty to apply to all of them) and is not called when the user cancels. Pass `hasOtherChanges`
 * when the operation does more than change those packages (e.g. it also removes apps), so leaving
 * the risky ones out is still offered when they are the only packages passed.
 */
@Stable
class RiskyConfirmState(
    private val bypass: () -> Boolean = { PrefManager.bypassRiskyPackageWarning },
    private val risky: Collection<String> = RiskyPackages.defaultRisky,
) {
    /**
     * @param risky affected risky packages, shown in the sheet
     * @param canSkip whether leaving out [risky] still leaves something to apply
     */
    class Request internal constructor(
        val risky: List<String>,
        val canSkip: Boolean,
        internal val proceed: (Set<String>) -> Unit,
    )

    var pending: Request? by mutableStateOf(null)
        private set

    fun guard(
        packages: Collection<String>,
        hasOtherChanges: Boolean = false,
        proceed: (excluded: Set<String>) -> Unit,
    ) {
        val affected = RiskyPackages.affected(packages, bypass(), risky)
        if (affected.isEmpty()) {
            proceed(emptySet())
        } else {
            val canSkip = hasOtherChanges || packages.any { it !in affected }
            pending = Request(affected, canSkip, proceed)
        }
    }

    /** Applies to every package, risky ones included. */
    fun includeAll() {
        take()?.proceed?.invoke(emptySet())
    }

    /** Applies to every package except the risky ones. */
    fun skipRisky() {
        val request = take() ?: return
        if (request.canSkip) request.proceed(request.risky.toSet())
    }

    fun cancel() {
        take()
    }

    private fun take(): Request? = pending.also { pending = null }
}

@Composable
fun rememberRiskyConfirmState(): RiskyConfirmState = remember { RiskyConfirmState() }

/**
 * Shows the legacy risky-package warning while [state] has a pending request: the safer default
 * leaves the risky apps out, "Include anyway" applies to all of them. Place it once per screen.
 */
@Composable
fun RiskyConfirmSheet(state: RiskyConfirmState) {
    val request = state.pending ?: return
    val rows by remember { AppsRepository.instance.rows }.collectAsStateWithLifecycle(initialValue = null)
    val labels = remember(rows, request) {
        val byPackage = rows?.associate { it.packageName to it.label }.orEmpty()
        request.risky.map { byPackage[it] ?: it }
    }
    val separator = stringResource(R.string.app_picker_list_separator)
    val consequence = stringResource(
        R.string.app_picker_paragraphs,
        stringResource(R.string.app_warning_risky_package_desc),
        stringResource(R.string.app_picker_risky_affected, labels.joinToString(separator)),
    )
    val include = stringResource(R.string.app_picker_risky_include)
    if (request.canSkip) {
        ConfirmSheet(
            title = stringResource(R.string.app_warning_risky_package_title),
            consequence = consequence,
            confirmLabel = pluralStringResource(R.plurals.app_picker_risky_skip, labels.size),
            dismissLabel = stringResource(R.string.app_picker_risky_cancel),
            destructive = false,
            icon = painterResource(R.drawable.ic_warning_24),
            secondaryLabel = include,
            onSecondary = state::includeAll,
            onConfirm = state::skipRisky,
            onDismissRequest = state::cancel,
        )
    } else {
        ConfirmSheet(
            title = stringResource(R.string.app_warning_risky_package_title),
            consequence = consequence,
            confirmLabel = include,
            dismissLabel = stringResource(R.string.app_picker_risky_cancel),
            icon = painterResource(R.drawable.ic_warning_24),
            onConfirm = state::includeAll,
            onDismissRequest = state::cancel,
        )
    }
}
