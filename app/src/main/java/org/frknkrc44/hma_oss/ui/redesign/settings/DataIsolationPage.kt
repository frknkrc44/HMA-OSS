package org.frknkrc44.hma_oss.ui.redesign.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

/** The legacy "dataIsolation" sub-screen with the same conditions and warnings. */
@Composable
fun DataIsolationPage(state: DataIsolationState, viewModel: SettingsViewModel, padding: PaddingValues) {
    val readOnly = LocalReadOnly.current
    var showVoldWarning by rememberSaveable { mutableStateOf(false) }
    val needReboot = stringResource(R.string.settings_need_reboot)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        SectionHeader(stringResource(R.string.settings_overwrite))
        SettingRow(
            title = stringResource(R.string.settings_app_data_isolation),
            summary = needReboot + "\n\n" +
                stringResource(R.string.settings_default_value, enabledText(state.appDataIsolationDefault)),
            icon = painterResource(R.drawable.outline_storage_24),
            // Already enforced by the system property
            enabled = !readOnly && !state.appDataIsolationDefault,
            trailing = SettingRowTrailing.Switch(state.appDataIsolation, viewModel::setAppDataIsolation),
        )
        SettingRow(
            title = stringResource(R.string.settings_vold_app_data_isolation),
            summary = needReboot + "\n\n" +
                stringResource(R.string.settings_default_value, enabledText(state.voldAppDataIsolationDefault)),
            icon = painterResource(R.drawable.outline_sd_storage_24),
            enabled = !readOnly && !state.voldAppDataIsolationDefault,
            trailing = SettingRowTrailing.Switch(state.voldAppDataIsolation) { enable ->
                if (enable) showVoldWarning = true else viewModel.setVoldAppDataIsolation(false)
            },
        )
        SettingRow(
            title = stringResource(R.string.settings_overwrite_summary),
            icon = painterResource(R.drawable.outline_info_24),
        )

        if (state.showVoldCategory) {
            SectionHeader(stringResource(R.string.settings_vold_app_data_isolation))
            SettingRow(
                title = stringResource(R.string.app_exclude_system_apps),
                summary = needReboot,
                enabled = !readOnly && state.voldAppDataIsolation,
                trailing = SettingRowTrailing.Switch(state.skipSystemAppDataIsolation, viewModel::setSkipSystemAppDataIsolation),
            )
        }

        SectionHeader(stringResource(R.string.settings_module))
        SettingRow(
            title = stringResource(R.string.settings_force_mount_data),
            summary = stringResource(R.string.settings_force_mount_data_summary),
            icon = painterResource(R.drawable.outline_storage_24),
            enabled = !readOnly,
            trailing = SettingRowTrailing.Switch(state.forceMountData, viewModel::setForceMountData),
        )
    }

    if (showVoldWarning) {
        TimedWarningDialog(
            title = stringResource(R.string.settings_warning),
            text = stringResource(R.string.settings_vold_warning),
            onConfirm = {
                showVoldWarning = false
                viewModel.setVoldAppDataIsolation(true)
            },
            onDismiss = { showVoldWarning = false },
        )
    }
}
