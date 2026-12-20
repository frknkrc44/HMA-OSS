package org.frknkrc44.hma_oss.ui.redesign.overview

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import icu.nullptr.hidemyapplist.common.FilterHolder
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.data.UpdateInfo
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.frknkrc44.hma_oss.ui.redesign.activity.StatsParser
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfilesLogic
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

/** The single action offered by the status card. */
enum class StatusAction(@param:StringRes val label: Int) {
    /** Opens the wiki explaining how to enable the module. */
    HowToActivate(R.string.overview_action_how_to_activate),

    /** Opens the Fix issues screen (`nav_fix_issue`). */
    FixIssues(R.string.overview_action_fix_issues),

    /** Switches to the Activity tab. */
    ViewLogs(R.string.overview_action_view_logs),

    /** Opens the latest release page so app and module can be updated together. */
    UpdateModule(R.string.overview_action_update_module),
    GetLatestRelease(R.string.overview_action_get_release),
}

sealed interface StatusCardSpec {
    /** Waiting for the service (up to 10 s, see `StatusRepository.refresh`). */
    data object Loading : StatusCardSpec

    /** @param body lines shown under the title */
    data class Shown(
        val variant: StatusBannerVariant,
        @param:DrawableRes val icon: Int,
        val title: UiText,
        val body: List<UiText>,
        val action: StatusAction?,
    ) : StatusCardSpec
}

/** An installed HMA/HMAL build that makes the module run without hooks. */
data class ConflictingModule(val packageName: String, val label: String)

/** App with the most filtered queries since boot. */
data class MostActiveApp(val packageName: String, val label: String, val count: Int)

/** Items of the "Needs attention" section, in display order. */
sealed interface AttentionCard {
    val key: String

    data class Conflict(val module: ConflictingModule) : AttentionCard {
        override val key get() = "conflict:${module.packageName}"
    }

    data class UpdateAvailable(val versionName: String, val currentVersionName: String) : AttentionCard {
        override val key get() = "update"
    }

    data class UninstalledApps(val packageNames: List<String>) : AttentionCard {
        override val key get() = "uninstalled"
    }

    data class ProfileOutOfSync(val profileName: String, val appCount: Int) : AttentionCard {
        override val key get() = "out_of_sync:$profileName"
    }

    /** Opt-in "create a profile" suggestion, rendered with the Library's suggestion card. */
    data class IdenticalSetups(val group: Set<String>) : AttentionCard {
        override val key get() = "identical"
    }
}

/** Everything the Overview shows; the screen derives cards with [OverviewLogic]. */
data class OverviewUiState(
    val status: ServiceStatus = ServiceStatus.Loading,
    val config: JsonConfig = JsonConfig(),
    val mostActive: MostActiveApp? = null,
    /** Restricted packages that are not installed; empty while the installed list is unknown. */
    val uninstalled: List<String> = emptyList(),
    val conflicting: List<ConflictingModule> = emptyList(),
    /** A newer release, only when update checks are allowed (see [OverviewLogic.newerUpdate]). */
    val update: UpdateInfo? = null,
)

object OverviewLogic {

    /** Status card for [status]: icon and text carry the state, one action at most. */
    fun statusCard(status: ServiceStatus): StatusCardSpec = when (status) {
        ServiceStatus.Loading -> StatusCardSpec.Loading
        ServiceStatus.NotRunning -> StatusCardSpec.Shown(
            variant = StatusBannerVariant.Error,
            icon = R.drawable.sentiment_very_dissatisfied_24px,
            title = UiText.Res(R.string.overview_status_not_running_title),
            body = listOf(UiText.Res(R.string.overview_status_not_running_body)),
            action = StatusAction.HowToActivate,
        )
        is ServiceStatus.HooksFailed -> if (status.crashed) {
            StatusCardSpec.Shown(
                variant = StatusBannerVariant.Error,
                icon = R.drawable.sick_24px,
                title = UiText.Res(R.string.overview_status_crashed_title),
                body = listOf(UiText.Res(R.string.overview_status_crashed_body)),
                action = StatusAction.ViewLogs,
            )
        } else {
            StatusCardSpec.Shown(
                variant = StatusBannerVariant.Warning,
                icon = R.drawable.sick_24px,
                title = UiText.Res(R.string.overview_status_limited_title),
                body = listOf(UiText.Res(R.string.overview_status_limited_body)),
                action = StatusAction.FixIssues,
            )
        }
        is ServiceStatus.ConfigVersionMismatch -> StatusCardSpec.Shown(
            variant = StatusBannerVariant.Warning,
            icon = R.drawable.sentiment_worried_24px,
            title = UiText.Res(R.string.overview_status_config_mismatch_title),
            body = listOf(
                UiText.Res(
                    R.string.overview_status_config_mismatch_body,
                    listOf(status.serviceConfigVersion, status.appConfigVersion),
                ),
            ),
            action = StatusAction.GetLatestRelease,
        )
        is ServiceStatus.VersionNameMismatch -> StatusCardSpec.Shown(
            variant = StatusBannerVariant.Warning,
            icon = R.drawable.sentiment_worried_24px,
            title = UiText.Res(R.string.overview_status_version_mismatch_title),
            body = listOf(
                UiText.Res(
                    R.string.overview_status_version_mismatch_body,
                    listOf(status.serviceVersionName ?: "?", status.appVersionName),
                ),
                protecting(status.restrictedCount),
            ),
            action = StatusAction.UpdateModule,
        )
        is ServiceStatus.Active -> StatusCardSpec.Shown(
            variant = if (status.hooksLoading) StatusBannerVariant.Info else StatusBannerVariant.Success,
            icon = if (status.hooksLoading) R.drawable.sentiment_stressed_24px else R.drawable.sentiment_calm_24px,
            title = UiText.Res(
                if (status.hooksLoading) R.string.overview_status_starting_title else R.string.overview_status_active_title,
            ),
            body = buildList {
                if (status.hooksLoading) add(UiText.Res(R.string.overview_status_starting_body))
                add(protecting(status.restrictedCount))
                add(
                    UiText.Res(
                        R.string.overview_status_versions,
                        listOf(status.serviceVersionName ?: "?", status.serviceVersion),
                    ),
                )
            },
            action = null,
        )
    }

    private fun protecting(count: Int) = UiText.Plural(R.plurals.overview_status_protecting, count, listOf(count))

    /** Queries filtered since boot, or null when the service can't report them. */
    fun filterCount(status: ServiceStatus): Int? = when (status) {
        is ServiceStatus.Active -> status.filterCount
        is ServiceStatus.VersionNameMismatch -> status.filterCount
        else -> null
    }

    /** Counts are meaningful once the service config was read. */
    fun showsCounts(status: ServiceStatus): Boolean =
        status != ServiceStatus.Loading && status != ServiceStatus.NotRunning

    /** Restricting works: the service is up and accepts writes. */
    fun isFirstRun(status: ServiceStatus, config: JsonConfig): Boolean = !status.isReadOnly && config.scope.isEmpty()

    /** Top entry of the per-app statistics, or null when nothing was filtered. */
    fun mostActive(holder: FilterHolder): Pair<String, Int>? =
        StatsParser.sorted(holder).firstOrNull()?.takeIf { it.total > 0 }?.let { it.packageName to it.total }

    /** [info] when it is a different release than [appVersionName] (same check as the legacy dialog). */
    fun newerUpdate(info: UpdateInfo?, appVersionName: String): UpdateInfo? =
        info?.takeIf { it.versionName != appVersionName }

    /** Out-of-sync linked apps per profile, by profile name. */
    fun outOfSyncProfiles(config: JsonConfig): Map<String, Int> {
        val counts = sortedMapOf<String, Int>(String.CASE_INSENSITIVE_ORDER)
        config.scope.forEach { (pkg, app) ->
            val profile = app.profile ?: return@forEach
            if (ConfigRepository.outOfSync(config, pkg)) counts[profile] = (counts[profile] ?: 0) + 1
        }
        return counts
    }

    /**
     * Cards of the "Needs attention" section.
     *
     * @param dismissedSuggestions groups dismissed with "Not now" this session
     */
    fun attentionCards(
        state: OverviewUiState,
        appVersionName: String,
        dismissedSuggestions: Set<Set<String>>,
    ): List<AttentionCard> = buildList {
        state.conflicting.forEach { add(AttentionCard.Conflict(it)) }
        newerUpdate(state.update, appVersionName)?.let { add(AttentionCard.UpdateAvailable(it.versionName, appVersionName)) }
        if (state.status == ServiceStatus.Loading) return@buildList
        // Without a writable service the installed list is unreliable and clean-up would fail anyway
        if (!state.status.isReadOnly && state.uninstalled.isNotEmpty()) {
            add(AttentionCard.UninstalledApps(state.uninstalled))
        }
        outOfSyncProfiles(state.config).forEach { (name, count) -> add(AttentionCard.ProfileOutOfSync(name, count)) }
        ProfilesLogic.suggestions(state.config, dismissedSuggestions).firstOrNull()
            ?.let { add(AttentionCard.IdenticalSetups(it)) }
    }
}
