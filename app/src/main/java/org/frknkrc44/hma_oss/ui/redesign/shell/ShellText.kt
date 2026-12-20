package org.frknkrc44.hma_oss.ui.redesign.shell

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigObjectKind
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant

/** A string resource reference resolved at display time; keeps mapping logic testable. */
sealed interface UiText {
    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText

    data class Plural(@param:PluralsRes val id: Int, val count: Int, val args: List<Any> = emptyList()) : UiText

    fun resolve(resources: Resources): String = when (this) {
        is Res -> resources.getString(id, *args.toTypedArray())
        is Plural -> resources.getQuantityString(id, count, *args.toTypedArray())
    }
}

@Composable
@ReadOnlyComposable
fun UiText.asString(): String = resolve(LocalResources.current)

/** Human-readable explanation of a failed edit. */
fun ConfigError.toUiText(): UiText = when (this) {
    ConfigError.ReadOnly -> UiText.Res(R.string.shell_error_read_only)
    ConfigError.BlankName -> UiText.Res(R.string.shell_error_blank_name)
    is ConfigError.DuplicateName -> UiText.Res(R.string.shell_error_duplicate_name, listOf(name))
    is ConfigError.NotFound -> UiText.Res(
        when (kind) {
            ConfigObjectKind.LIST -> R.string.shell_error_not_found_list
            ConfigObjectKind.SMART_LIST -> R.string.shell_error_not_found_smart_list
            ConfigObjectKind.SETTINGS_TEMPLATE -> R.string.shell_error_not_found_override_set
            ConfigObjectKind.SETTINGS_PRESET -> R.string.shell_error_not_found_builtin_override_set
            ConfigObjectKind.PROFILE -> R.string.shell_error_not_found_profile
        },
        listOf(name),
    )
    is ConfigError.EmptyMembers -> UiText.Res(R.string.shell_error_empty_members, listOf(name))
    is ConfigError.NotRestricted -> UiText.Res(R.string.shell_error_not_restricted, listOf(packageName))
    is ConfigError.ConflictingExtraLists -> UiText.Plural(
        R.plurals.shell_error_conflicting_extra_lists,
        packageNames.size,
        listOf(packageNames.size),
    )
    ConfigError.NothingToUndo -> UiText.Res(R.string.shell_error_nothing_to_undo)
}

fun ConfigError.message(resources: Resources): String = toUiText().resolve(resources)

@Composable
@ReadOnlyComposable
fun ConfigError.message(): String = toUiText().asString()

/** Action offered by the read-only banner. */
enum class ReadOnlyAction {
    /** Opens the wiki page explaining how to enable the module. */
    HowToActivate,

    /** Opens the Fix issues screen (`nav_fix_issue`). */
    FixIssues,

    /** Opens the wiki main page. */
    LearnMore,

    /** Opens Settings (`nav_settings_v2`), which stays writable after a crash. */
    OpenSettings,
}

data class ReadOnlyBannerSpec(
    val variant: StatusBannerVariant,
    val title: UiText,
    val body: UiText,
    val action: ReadOnlyAction?,
) {
    @get:StringRes
    val actionLabel: Int?
        get() = when (action) {
            ReadOnlyAction.HowToActivate -> R.string.shell_action_how_to_activate
            ReadOnlyAction.FixIssues -> R.string.shell_action_fix_issues
            ReadOnlyAction.LearnMore -> R.string.shell_action_learn_more
            ReadOnlyAction.OpenSettings -> R.string.shell_action_open_settings
            null -> null
        }
}

/** Why editing is disabled, or null when the status allows edits. */
fun ServiceStatus.readOnlyBanner(): ReadOnlyBannerSpec? = when (this) {
    ServiceStatus.Loading -> ReadOnlyBannerSpec(
        variant = StatusBannerVariant.Info,
        title = UiText.Res(R.string.shell_readonly_loading_title),
        body = UiText.Res(R.string.shell_readonly_loading_body),
        action = null,
    )
    ServiceStatus.NotRunning -> ReadOnlyBannerSpec(
        variant = StatusBannerVariant.Error,
        title = UiText.Res(R.string.shell_readonly_not_running_title),
        body = UiText.Res(R.string.shell_readonly_not_running_body),
        action = ReadOnlyAction.HowToActivate,
    )
    is ServiceStatus.HooksFailed -> if (crashed) {
        // Settings stays writable after a crash (e.g. to turn off a failing hook), so point there.
        ReadOnlyBannerSpec(
            variant = StatusBannerVariant.Error,
            title = UiText.Res(R.string.shell_readonly_crashed_title),
            body = UiText.Res(R.string.shell_readonly_crashed_body),
            action = ReadOnlyAction.OpenSettings,
        )
    } else {
        // Same as the legacy home card: Fix issues is only offered when the module did not crash.
        ReadOnlyBannerSpec(
            variant = StatusBannerVariant.Warning,
            title = UiText.Res(R.string.shell_readonly_limited_title),
            body = UiText.Res(R.string.shell_readonly_limited_body),
            action = ReadOnlyAction.FixIssues,
        )
    }
    is ServiceStatus.ConfigVersionMismatch -> ReadOnlyBannerSpec(
        variant = StatusBannerVariant.Warning,
        title = UiText.Res(R.string.shell_readonly_config_mismatch_title),
        body = UiText.Res(
            R.string.shell_readonly_config_mismatch_body,
            listOf(serviceConfigVersion, appConfigVersion),
        ),
        action = null,
    )
    is ServiceStatus.VersionNameMismatch, is ServiceStatus.Active -> null
}
