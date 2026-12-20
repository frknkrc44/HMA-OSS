package org.frknkrc44.hma_oss.ui.redesign.settings

import android.text.TextUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.data.AppConstants
import icu.nullptr.hidemyapplist.util.ConfigUtils.getLocale
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.collectServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.showError
import java.util.Locale
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

/** Screens shown inside the Settings destination (kept out of the navigation graph). */
enum class SettingsPage { Main, DataIsolation, About }

private enum class SettingsDialog {
    Language, DarkTheme, ThemeColor, DisableHooks, LoggingLevel, MaxLogSize,
    ClearUninstalled, ResetDefault, ForceCleanEnv,
}

/** Activity-level effects of the legacy screen, provided by the hosting Fragment. */
class SettingsHostActions(
    val onBack: () -> Unit,
    /** Recreates MainActivity; [restart] finishes and restarts it instead. */
    val recreate: (restart: Boolean) -> Unit,
    val applyLocale: (tag: String) -> Unit,
    val applyNightMode: (mode: Int) -> Unit,
    val applyWallpaperAlpha: (alpha: Int) -> Unit,
)

@Composable
fun SettingsRoute(viewModel: SettingsViewModel, host: SettingsHostActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            when (message) {
                is SettingsMessage.Text -> snackbarHostState.showSnackbar(resources.getString(message.resId))
                is SettingsMessage.Error -> snackbarHostState.showError(message.error, resources)
            }
        }
    }
    var page by rememberSaveable { mutableStateOf(SettingsPage.Main) }
    BackHandler(enabled = page != SettingsPage.Main) { page = SettingsPage.Main }
    val serviceStatus = collectServiceStatus()

    val title = when (page) {
        SettingsPage.Main -> stringResource(R.string.shell_title_settings)
        SettingsPage.DataIsolation -> stringResource(R.string.settings_data_isolation)
        SettingsPage.About -> stringResource(R.string.title_about)
    }
    HmaScreen(
        title = title,
        onBack = { if (page != SettingsPage.Main) page = SettingsPage.Main else host.onBack() },
        snackbarHostState = snackbarHostState,
        serviceStatus = serviceStatus,
        // After a hook crash the service options stay writable (recovery: disable the hook)
        showReadOnlyBanner = page != SettingsPage.About && !serviceStatus.acceptsServiceOptions,
    ) { padding ->
        CompositionLocalProvider(LocalReadOnly provides !serviceStatus.acceptsServiceOptions) {
            when (page) {
                SettingsPage.Main -> SettingsMainPage(
                    state = state,
                    serviceStatus = serviceStatus,
                    viewModel = viewModel,
                    host = host,
                    padding = padding,
                    onOpenPage = { page = it },
                )
                SettingsPage.DataIsolation -> DataIsolationPage(state.dataIsolation, viewModel, padding)
                SettingsPage.About -> AboutPage(state.enableInternet, padding)
            }
        }
    }
    if (busy) ProgressDialog(stringResource(R.string.settings_v2_working))
}

@Composable
private fun SettingsMainPage(
    state: SettingsUiState,
    serviceStatus: ServiceStatus,
    viewModel: SettingsViewModel,
    host: SettingsHostActions,
    padding: PaddingValues,
    onOpenPage: (SettingsPage) -> Unit,
) {
    val readOnly = LocalReadOnly.current
    val navigator = rememberHmaNavigator()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    val serviceRunning = serviceStatus != ServiceStatus.Loading && serviceStatus != ServiceStatus.NotRunning

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        // Appearance
        SectionHeader(stringResource(R.string.settings_v2_section_appearance))
        val themeTexts = stringArrayResource(R.array.theme_texts)
        val themeValues = stringArrayResource(R.array.theme_values)
        SettingRow(
            title = stringResource(R.string.dark_theme),
            summary = themeTexts.getOrNull(themeValues.indexOf(state.darkTheme.toString())),
            icon = painterResource(R.drawable.outline_dark_mode_24),
            onClick = { dialog = SettingsDialog.DarkTheme },
        )
        if (state.dynamicColorAvailable) {
            SettingRow(
                title = stringResource(R.string.settings_system_theme_color),
                icon = painterResource(R.drawable.outline_palette_24),
                trailing = SettingRowTrailing.Switch(state.followSystemAccent) {
                    viewModel.setFollowSystemAccent(it)
                    host.recreate(false)
                },
            )
        }
        val colorTexts = stringArrayResource(R.array.color_texts)
        val colorValues = stringArrayResource(R.array.color_values)
        SettingRow(
            title = stringResource(R.string.settings_theme_color),
            summary = colorTexts.getOrNull(colorValues.indexOf(state.themeColor)),
            icon = painterResource(R.drawable.outline_format_color_fill_24),
            // Depends on "followSystemAccent" only where dynamic colors exist
            enabled = !state.dynamicColorAvailable || !state.followSystemAccent,
            onClick = { dialog = SettingsDialog.ThemeColor },
        )
        SettingRow(
            title = stringResource(R.string.settings_pure_black_dark_theme),
            summary = stringResource(R.string.settings_pure_black_dark_theme_summary),
            icon = painterResource(R.drawable.outline_invert_colors_24),
            enabled = !state.systemWallpaper,
            trailing = SettingRowTrailing.Switch(state.blackDarkTheme) {
                viewModel.setBlackDarkTheme(it)
                host.recreate(false)
            },
        )
        SettingRow(
            title = stringResource(R.string.settings_system_wallpaper),
            icon = painterResource(R.drawable.baseline_wallpaper_24),
            enabled = !state.blackDarkTheme,
            trailing = SettingRowTrailing.Switch(state.systemWallpaper) {
                viewModel.setSystemWallpaper(it)
                host.recreate(it)
            },
        )
        WallpaperAlphaRow(
            alpha = state.systemWallpaperAlpha,
            enabled = state.systemWallpaper,
            onAlphaChange = {
                viewModel.setSystemWallpaperAlpha(it)
                host.applyWallpaperAlpha(it)
            },
        )
        SettingRow(
            title = stringResource(R.string.settings_hide_icon),
            summary = stringResource(R.string.settings_hide_icon_summary),
            icon = painterResource(R.drawable.outline_hide_image_24),
            trailing = SettingRowTrailing.Switch(state.hideIcon, viewModel::setHideIcon),
        )
        LauncherIconRow(
            selectedClass = state.launcherIconClass,
            enabled = !state.hideIcon,
            onSelect = viewModel::setLauncherIcon,
        )

        // Language
        SectionHeader(stringResource(R.string.settings_language))
        SettingRow(
            title = stringResource(R.string.settings_language),
            summary = languageSummary(state.language),
            icon = painterResource(R.drawable.outline_language_24),
            onClick = { dialog = SettingsDialog.Language },
        )
        SettingRow(
            title = stringResource(R.string.settings_translate),
            summary = stringResource(R.string.settings_translate_summary, stringResource(R.string.app_name)),
            icon = painterResource(R.drawable.outline_translate_24),
            onClick = { navigator?.openUri(Constants.TRANSLATE_URL.toUri()) },
        )

        // Module & protection
        SectionHeader(stringResource(R.string.settings_v2_section_protection))
        SettingRow(
            title = stringResource(R.string.settings_disable_activity_launch_protection),
            summary = stringResource(R.string.settings_disable_activity_launch_protection_summary),
            icon = painterResource(R.drawable.outline_android_24),
            enabled = !readOnly,
            trailing = SettingRowTrailing.Switch(state.disableActivityLaunchProtection, viewModel::setDisableActivityLaunchProtection),
        )
        SettingRow(
            title = stringResource(R.string.settings_data_isolation),
            summary = dataIsolationSummary(state.dataIsolation),
            icon = painterResource(R.drawable.outline_storage_24),
            trailing = SettingRowTrailing.Chevron,
            enabled = state.dataIsolation.supported,
            onClick = { onOpenPage(SettingsPage.DataIsolation) },
        )
        Text(
            text = stringResource(R.string.settings_v2_advanced_troubleshooting),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = HmaDimens.ScreenPadding, end = HmaDimens.ScreenPadding, top = 8.dp),
        )
        SettingRow(
            title = stringResource(R.string.settings_disable_hooks),
            summary = if (state.disabledHooks.isEmpty()) {
                stringResource(R.string.settings_disable_hooks_summary)
            } else {
                pluralStringResource(R.plurals.settings_v2_disabled_functions_count, state.disabledHooks.size, state.disabledHooks.size)
            },
            icon = painterResource(R.drawable.syringe_24px),
            enabled = !readOnly,
            onClick = { dialog = SettingsDialog.DisableHooks },
        )

        // Logging
        SectionHeader(stringResource(R.string.settings_logging))
        val loggingTexts = stringArrayResource(R.array.logging_level_texts)
        val loggingValues = stringArrayResource(R.array.logging_level_values)
        SettingRow(
            title = stringResource(R.string.settings_logging_level),
            summary = loggingTexts.getOrNull(loggingValues.indexOf(state.loggingLevel)),
            icon = painterResource(R.drawable.inbox_text_24),
            enabled = !readOnly,
            onClick = { dialog = SettingsDialog.LoggingLevel },
        )
        val sizeTexts = stringArrayResource(R.array.max_log_size_entries)
        val sizeValues = stringArrayResource(R.array.max_log_size_values)
        SettingRow(
            title = stringResource(R.string.settings_max_log_size),
            summary = sizeTexts.getOrNull(sizeValues.indexOf(state.maxLogSize.toString())) ?: "${state.maxLogSize}K",
            icon = painterResource(R.drawable.outline_sd_storage_24),
            enabled = !readOnly,
            onClick = { dialog = SettingsDialog.MaxLogSize },
        )

        // Backup & restore
        SectionHeader(stringResource(R.string.shell_title_backup_restore))
        SettingRow(
            title = stringResource(R.string.shell_title_backup_restore),
            summary = stringResource(R.string.settings_v2_backup_restore_summary),
            icon = painterResource(R.drawable.outline_settings_backup_restore_24),
            trailing = SettingRowTrailing.Chevron,
            onClick = { navigator?.navigate(R.id.nav_backup_restore_v2) },
        )

        // Maintenance
        SectionHeader(stringResource(R.string.settings_v2_section_maintenance))
        SettingRow(
            title = stringResource(R.string.settings_v2_reload_config),
            summary = if (serviceRunning) {
                stringResource(R.string.settings_v2_reload_config_summary)
            } else {
                stringResource(R.string.settings_v2_requires_service)
            },
            icon = painterResource(R.drawable.baseline_refresh_24),
            enabled = serviceRunning,
            onClick = viewModel::reloadConfigFromFile,
        )
        SettingRow(
            title = stringResource(R.string.settings_clear_uninstalled_app_configs),
            summary = stringResource(R.string.settings_clear_uninstalled_app_configs_summary),
            icon = painterResource(R.drawable.outline_delete_24),
            enabled = !readOnly,
            onClick = { dialog = SettingsDialog.ClearUninstalled },
        )
        SettingRow(
            title = stringResource(R.string.settings_reset_default),
            summary = stringResource(R.string.settings_reset_default_summary),
            icon = painterResource(R.drawable.reset_settings_24px),
            enabled = !readOnly,
            onClick = { dialog = SettingsDialog.ResetDefault },
        )
        SettingRow(
            title = stringResource(R.string.settings_force_clean_env),
            summary = stringResource(R.string.settings_force_clean_env_summary),
            icon = painterResource(R.drawable.outline_cleaning_services_24),
            onClick = { dialog = SettingsDialog.ForceCleanEnv },
        )
        SettingRow(
            title = stringResource(R.string.settings_bypass_risky_package_warning),
            summary = stringResource(R.string.settings_bypass_risky_package_warning_summary),
            icon = painterResource(R.drawable.outline_bug_report_24),
            trailing = SettingRowTrailing.Switch(state.bypassRiskyPackageWarning, viewModel::setBypassRiskyPackageWarning),
        )

        // Updates
        SectionHeader(stringResource(R.string.settings_v2_section_updates))
        SettingRow(
            title = stringResource(R.string.settings_enable_internet),
            summary = stringResource(R.string.settings_enable_internet_summary),
            icon = painterResource(R.drawable.plug_connect_24px),
            trailing = SettingRowTrailing.Switch(state.enableInternet, viewModel::setEnableInternet),
        )
        SettingRow(
            title = stringResource(R.string.settings_disable_update),
            icon = painterResource(R.drawable.outline_update_disabled_24),
            enabled = state.enableInternet,
            trailing = SettingRowTrailing.Switch(state.disableUpdate, viewModel::setDisableUpdate),
        )

        // About
        SectionHeader(stringResource(R.string.title_about))
        SettingRow(
            title = stringResource(R.string.title_about),
            summary = stringResource(R.string.settings_v2_about_summary, CommonBuildConfig.APP_VERSION_NAME),
            icon = painterResource(R.drawable.outline_info_24),
            trailing = SettingRowTrailing.Chevron,
            onClick = { onOpenPage(SettingsPage.About) },
        )
    }

    SettingsDialogs(
        dialog = dialog,
        state = state,
        viewModel = viewModel,
        host = host,
        onDismiss = { dialog = null },
    )
}

@Composable
private fun SettingsDialogs(
    dialog: SettingsDialog?,
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHostActions,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        null -> Unit
        SettingsDialog.Language -> {
            val system = stringResource(R.string.system)
            val options = remember(system) {
                BuildConfig.SUPPORTED_LOCALES.map { tag ->
                    val label = if (tag == "SYSTEM") system else Locale.forLanguageTag(tag).let { it.getDisplayName(it) }
                    ChoiceOption(tag, label)
                }
            }
            SingleChoiceDialog(
                title = stringResource(R.string.settings_language),
                options = options,
                selected = state.language,
                onSelect = { tag ->
                    if (tag != state.language) {
                        viewModel.setLanguage(tag)
                        host.applyLocale(tag)
                        host.recreate(false)
                    }
                },
                onDismissRequest = onDismiss,
            )
        }
        SettingsDialog.DarkTheme -> SingleChoiceDialog(
            title = stringResource(R.string.dark_theme),
            options = choiceOptions(R.array.theme_values, R.array.theme_texts).map { ChoiceOption(it.value.toInt(), it.label) },
            selected = state.darkTheme,
            onSelect = { mode ->
                if (mode != state.darkTheme) {
                    viewModel.setDarkTheme(mode)
                    host.applyNightMode(mode)
                    host.recreate(false)
                }
            },
            onDismissRequest = onDismiss,
        )
        SettingsDialog.ThemeColor -> SingleChoiceDialog(
            title = stringResource(R.string.settings_theme_color),
            options = choiceOptions(R.array.color_values, R.array.color_texts),
            selected = state.themeColor,
            onSelect = { color ->
                if (color != state.themeColor) {
                    viewModel.setThemeColor(color)
                    host.recreate(false)
                }
            },
            onDismissRequest = onDismiss,
        )
        SettingsDialog.LoggingLevel -> SingleChoiceDialog(
            title = stringResource(R.string.settings_logging_level),
            options = choiceOptions(R.array.logging_level_values, R.array.logging_level_texts),
            selected = state.loggingLevel,
            onSelect = viewModel::setLoggingLevel,
            onDismissRequest = onDismiss,
        )
        SettingsDialog.MaxLogSize -> SingleChoiceDialog(
            title = stringResource(R.string.settings_max_log_size),
            options = choiceOptions(R.array.max_log_size_values, R.array.max_log_size_entries).map { ChoiceOption(it.value.toInt(), it.label) },
            selected = state.maxLogSize,
            onSelect = viewModel::setMaxLogSize,
            onDismissRequest = onDismiss,
        )
        SettingsDialog.DisableHooks -> MultiChoiceDialog(
            title = stringResource(R.string.settings_disable_hooks),
            options = state.hookEntries.map { ChoiceOption(it.value, it.label) },
            initial = state.disabledHooks,
            onConfirm = { selected -> if (selected != state.disabledHooks) viewModel.setDisabledHooks(selected) },
            onDismissRequest = onDismiss,
            emptyText = stringResource(R.string.settings_v2_no_functions),
        )
        SettingsDialog.ClearUninstalled -> ConfirmSheet(
            title = stringResource(R.string.settings_clear_uninstalled_app_configs),
            consequence = stringResource(R.string.settings_no_undone_warning),
            confirmLabel = stringResource(android.R.string.ok),
            dismissLabel = stringResource(android.R.string.cancel),
            icon = painterResource(R.drawable.outline_delete_24),
            onConfirm = {
                onDismiss()
                viewModel.clearUninstalledAppConfigs()
            },
            onDismissRequest = onDismiss,
        )
        SettingsDialog.ResetDefault -> ConfirmSheet(
            title = stringResource(R.string.settings_reset_default),
            consequence = stringResource(R.string.settings_irreversible_confirmation),
            confirmLabel = stringResource(R.string.yes),
            dismissLabel = stringResource(R.string.no),
            icon = painterResource(R.drawable.reset_settings_24px),
            onConfirm = {
                onDismiss()
                viewModel.resetToDefaults()
            },
            onDismissRequest = onDismiss,
        )
        SettingsDialog.ForceCleanEnv -> ConfirmSheet(
            title = stringResource(R.string.settings_force_clean_env),
            consequence = stringResource(R.string.settings_is_clean_env_summary),
            confirmLabel = stringResource(android.R.string.ok),
            dismissLabel = stringResource(android.R.string.cancel),
            icon = painterResource(R.drawable.outline_cleaning_services_24),
            onConfirm = {
                onDismiss()
                viewModel.forceCleanEnvironment()
            },
            onDismissRequest = onDismiss,
        )
    }
}

@Composable
private fun choiceOptions(valuesRes: Int, textsRes: Int): List<ChoiceOption<String>> {
    val values = stringArrayResource(valuesRes)
    val texts = stringArrayResource(textsRes)
    return values.zip(texts) { value, text -> ChoiceOption(value, text) }
}

@Composable
private fun languageSummary(tag: String): String {
    if (tag == "SYSTEM") return stringResource(R.string.system)
    val locale = Locale.forLanguageTag(tag)
    val userLocale = getLocale()
    return if (!TextUtils.isEmpty(locale.script)) locale.getDisplayScript(userLocale) else locale.getDisplayName(userLocale)
}

@Composable
internal fun dataIsolationSummary(state: DataIsolationState): String {
    if (!state.supported) return stringResource(R.string.settings_data_isolation_unsupported)
    val overwritten = stringResource(R.string.settings_overwritten)
    return stringResource(
        R.string.settings_data_isolation_summary,
        if (state.appDataIsolation) overwritten else enabledText(state.appDataIsolationDefault),
        if (state.voldAppDataIsolation) overwritten else enabledText(state.voldAppDataIsolationDefault),
        enabledText(state.forceMountData),
    )
}

@Composable
internal fun enabledText(value: Boolean) = stringResource(if (value) R.string.enabled else R.string.disabled)

@Composable
private fun WallpaperAlphaRow(alpha: Int, enabled: Boolean, onAlphaChange: (Int) -> Unit) {
    val sliderState = remember(alpha) {
        SliderState(
            alpha.toFloat(),
            0,
            SettingsLogic.WALLPAPER_ALPHA_MIN.toFloat()..SettingsLogic.WALLPAPER_ALPHA_MAX.toFloat(),
        )
    }
    val contentAlpha = if (enabled) 1f else 0.38f
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = HmaDimens.ScreenPadding + HmaDimens.IconSize + 24.dp, end = HmaDimens.ScreenPadding),
    ) {
        Row(Modifier.alpha(contentAlpha), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.settings_v2_wallpaper_alpha),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.settings_v2_wallpaper_alpha_value, SettingsLogic.alphaPercent(sliderState.value.toInt())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val label = stringResource(R.string.settings_v2_wallpaper_alpha)
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                onAlphaChange(it.toInt())
            },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LauncherIconRow(selectedClass: String?, enabled: Boolean, onSelect: (String) -> Unit) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
    ) {
        Text(
            stringResource(R.string.settings_launcher_icon),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .padding(start = HmaDimens.IconSize + 24.dp)
                .alpha(contentAlpha),
        )
        if (!enabled) {
            Text(
                stringResource(R.string.settings_v2_launcher_icon_hidden),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = HmaDimens.IconSize + 24.dp)
                    .alpha(contentAlpha),
            )
        }
        val selectedText = stringResource(R.string.settings_v2_selected)
        val notSelectedText = stringResource(R.string.settings_v2_not_selected)
        FlowRow(
            Modifier
                .padding(start = HmaDimens.IconSize + 16.dp, top = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppConstants.allAppIcons.forEachIndexed { index, (iconRes, className) ->
                val selected = enabled && className == selectedClass
                val description = stringResource(R.string.settings_v2_launcher_icon_option, index + 1)
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .then(
                            if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier,
                        )
                        .selectable(
                            selected = selected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { if (className != selectedClass) onSelect(className) },
                        )
                        .semantics {
                            contentDescription = description
                            stateDescription = if (selected) selectedText else notSelectedText
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bitmap = rememberDrawableBitmap(iconRes, 48.dp)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .size(48.dp)
                                .alpha(
                                    when {
                                        selected -> 1f
                                        enabled -> 0.6f
                                        else -> 0.3f
                                    },
                                ),
                        )
                    }
                    if (selected) {
                        Icon(
                            painter = painterResource(R.drawable.check_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp).align(Alignment.BottomEnd),
                        )
                    }
                }
            }
        }
    }
}

/** Renders any drawable (including adaptive launcher icons) to a bitmap of [size]. */
@Composable
internal fun rememberDrawableBitmap(resId: Int, size: Dp): ImageBitmap? {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    return remember(resId, px, context) {
        ContextCompat.getDrawable(context, resId)?.toBitmap(px, px)?.asImageBitmap()
    }
}
