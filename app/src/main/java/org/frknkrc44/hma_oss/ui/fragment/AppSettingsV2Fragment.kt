package org.frknkrc44.hma_oss.ui.fragment

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.clearFragmentResultListener
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.setFragmentResultListener
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.navArgs
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceDataStore
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import dev.androidbroadcast.vbpd.viewBinding
import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.common.CollectionUtils.sync
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.OSUtils
import icu.nullptr.hidemyapplist.common.SettingsPresets
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import icu.nullptr.hidemyapplist.data.AppConstants
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.service.ServiceClient
import icu.nullptr.hidemyapplist.ui.fragment.EdgeToEdgePreferenceFragment
import icu.nullptr.hidemyapplist.ui.fragment.ScopeFragmentArgs
import icu.nullptr.hidemyapplist.ui.util.ThemeUtils.asDrawable
import icu.nullptr.hidemyapplist.ui.util.applyPageWindowInsets
import icu.nullptr.hidemyapplist.ui.util.enabledString
import icu.nullptr.hidemyapplist.ui.util.navController
import icu.nullptr.hidemyapplist.ui.util.navigate
import icu.nullptr.hidemyapplist.ui.util.registerOnBackCallback
import icu.nullptr.hidemyapplist.ui.util.setupToolbar
import icu.nullptr.hidemyapplist.ui.util.showToast
import icu.nullptr.hidemyapplist.ui.util.withAnimations
import icu.nullptr.hidemyapplist.ui.viewmodel.AppSettingsViewModel
import icu.nullptr.hidemyapplist.util.PackageHelper
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.databinding.FragmentSettingsBinding
import org.frknkrc44.hma_oss.databinding.LayoutListEmptyBinding
import org.frknkrc44.hma_oss.ui.util.JsonConfigUtils.targetSettingListToBundle
import org.frknkrc44.hma_oss.ui.util.JsonConfigUtils.toTargetSettingList
import org.frknkrc44.hma_oss.ui.util.PresetUtils
import org.frknkrc44.hma_oss.ui.util.VisibilityReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppSettingsV2Fragment : Fragment(R.layout.fragment_settings) {
    companion object {
        private const val TAG = "AppSettingsV2Fragment"
    }

    private var argsOverride: AppSettingsV2FragmentArgs? = null

    private val binding by viewBinding(FragmentSettingsBinding::bind)
    private val viewModel by viewModels<AppSettingsViewModel> {
        var args = if (argsOverride != null) {
            argsOverride!!
        } else {
            val safeArgs by navArgs<AppSettingsV2FragmentArgs>()

            safeArgs
        }

        val cfg: JsonConfig.AppConfig? = if (args.mode != AppConstants.APP_CONFIG_MODE_SINGLE) {
            if (args.inputConfig != null) JsonConfig.AppConfig.parse(args.inputConfig)
            else null
        } else {
            ConfigManager.getAppConfig(args.packageName)
        }

        val pack = AppSettingsViewModel.Pack(
            app = args.packageName,
            enabled = cfg != null,
            mode =  args.mode,
            config = cfg ?: JsonConfig.AppConfig(),
            bulkApps = args.bulkConfigApps,
            customSubtitle = args.customSubtitle,
        )
        AppSettingsViewModel.Factory(pack)
    }

    private fun saveConfig() {
        when (viewModel.pack.mode) {
            AppConstants.APP_CONFIG_MODE_SINGLE -> {
                ConfigManager.setAppConfig(
                    viewModel.pack.app,
                    if (viewModel.pack.enabled) viewModel.pack.config else null,
                )
            }
            AppConstants.APP_CONFIG_MODE_BULK_CONFIG -> {
                setFragmentResult("bulk_app_settings", Bundle().apply {
                    putString(
                        "appConfig",
                        if (viewModel.pack.enabled) viewModel.pack.config.toString() else null,
                    )
                })
            }
            AppConstants.APP_CONFIG_MODE_DEFAULT_CONFIG -> {
                ConfigManager.defaultConfig = if (viewModel.pack.enabled) viewModel.pack.config else null
            }
            else -> throw UnsupportedOperationException("Invalid mode: ${viewModel.pack.mode}")
        }
    }

    private fun onBack() {
        if (!parentFragmentManager.popBackStackImmediate()) {
            saveConfig()
            navController.navigateUp()
        }
    }

    override fun onPause() {
        super.onPause()
        saveConfig()
    }

    val subtitle: String by lazy {
        if (viewModel.pack.mode != AppConstants.APP_CONFIG_MODE_SINGLE) {
            if (!viewModel.pack.customSubtitle.isNullOrEmpty()) {
                return@lazy viewModel.pack.customSubtitle!!
            } else if (viewModel.pack.bulkApps.isNullOrEmpty()) {
                return@lazy getString(R.string.title_bulk_config_wizard)
            } else {
                return@lazy viewModel.pack.bulkApps!!.joinToString(", ") {
                    PackageHelper.loadAppLabel(it)
                }
            }
        }

        return@lazy PackageHelper.loadAppLabel(viewModel.pack.app)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        registerOnBackCallback { onBack() }

        setupToolbar(
            toolbar = binding.toolbar,
            title = getString(R.string.title_app_settings),
            subtitle = subtitle,
            navigationIcon = R.drawable.baseline_arrow_back_24,
            navigationOnClick = { onBack() }
        )

        if (childFragmentManager.findFragmentById(R.id.settings_container) == null) {
            childFragmentManager.beginTransaction()
                .replace(R.id.settings_container, AppPreferenceFragment())
                .commit()
        }

        binding.root.applyPageWindowInsets(bottomContent = null)
    }

    class AppPreferenceDataStore(private val pack: AppSettingsViewModel.Pack) : PreferenceDataStore() {

        override fun getBoolean(key: String, defValue: Boolean): Boolean {
            return when (key) {
                "enableHide" -> pack.enabled
                "excludeSystemApps" -> pack.config.excludeSystemApps
                "hideInstallationSource" -> pack.config.hideInstallationSource
                "hideSystemInstallationSource" -> pack.config.hideSystemInstallationSource
                "excludeTargetInstallationSource" -> pack.config.excludeTargetInstallationSource
                "invertActivityLaunchProtection" -> pack.config.invertActivityLaunchProtection
                "excludeVoldIsolation" -> pack.config.excludeVoldIsolation
                else -> throw IllegalArgumentException("Invalid key: $key")
            }
        }

        override fun putBoolean(key: String, value: Boolean) {
            when (key) {
                "enableHide" -> pack.enabled = value
                "excludeSystemApps" -> pack.config.excludeSystemApps = value
                "hideInstallationSource" -> pack.config.hideInstallationSource = value
                "hideSystemInstallationSource" -> pack.config.hideSystemInstallationSource = value
                "excludeTargetInstallationSource" -> pack.config.excludeTargetInstallationSource = value
                "invertActivityLaunchProtection" -> pack.config.invertActivityLaunchProtection = value
                "excludeVoldIsolation" -> pack.config.excludeVoldIsolation = value
                else -> throw IllegalArgumentException("Invalid key: $key")
            }
        }

        override fun getString(key: String, defValue: String?): String {
            return when (key) {
                "useWhiteList" -> if (pack.config.useWhitelist) "1" else "0"
                else -> throw IllegalArgumentException("Invalid key: $key")
            }
        }

        override fun putString(key: String, value: String?) {
            when (key) {
                "useWhiteList" -> pack.config.useWhitelist = value == "1"
                else -> throw IllegalArgumentException("Invalid key: $key")
            }
        }
    }

    abstract class BaseAppSettingsPreferenceFragment : EdgeToEdgePreferenceFragment() {
        internal val parent get() = requireParentFragment() as AppSettingsV2Fragment
        internal val pack get() = parent.viewModel.pack

        fun showForceStopWarning() {
            if (pack.mode == AppConstants.APP_CONFIG_MODE_SINGLE) {
                showToast(R.string.app_force_stop_warning, Snackbar.LENGTH_LONG)
            }
        }
    }

    class AppPreferenceFragment : BaseAppSettingsPreferenceFragment() {
        private fun showVisibilityReport() {
            val dialogContext = context ?: return
            val appContext = dialogContext.applicationContext
            val packageName = pack.app
            val enabled = pack.enabled
            val appConfig = runCatching {
                JsonConfig.AppConfig.parse(pack.config.toString())
            }.getOrElse { pack.config }
            val rawConfig = runCatching {
                ConfigManager.getRawConfig(true)
            }.getOrNull()

            val loading = MaterialAlertDialogBuilder(dialogContext)
                .setTitle(R.string.visibility_report_title)
                .setMessage(R.string.visibility_report_computing)
                .setCancelable(false)
                .create()
            loading.show()

            viewLifecycleOwner.lifecycleScope.launch {
                val report = try {
                    withContext(Dispatchers.IO) {
                        VisibilityReport.build(
                            context = appContext,
                            packageName = packageName,
                            enabled = enabled,
                            appConfig = appConfig,
                            config = rawConfig ?: JsonConfig(),
                        )
                    }
                } catch (throwable: Throwable) {
                    if (throwable is kotlinx.coroutines.CancellationException) {
                        return@launch
                    }
                    dialogContext.getString(
                        R.string.visibility_report_error,
                        throwable.message ?: throwable.javaClass.simpleName,
                    )
                } finally {
                    runCatching { loading.dismiss() }
                }

                if (!isAdded || view == null) return@launch
                MaterialAlertDialogBuilder(dialogContext)
                    .setTitle(R.string.visibility_report_title)
                    .setMessage(report)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }

        private fun startMainActivity(userId: Int, forceStop: Boolean) {
            val packageName = pack.app

            if (forceStop) ServiceClient.forceStop(packageName, userId)

            try {
                ServiceClient.startMainActivityAsUser(packageName, userId)
            } catch (e: Throwable) {
                showToast(R.string.app_launch_failed)
                ServiceClient.log(Log.ERROR, TAG, e.stackTraceToString())
            }
        }

        @SuppressLint("DiscouragedApi")
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            preferenceManager.preferenceDataStore = AppPreferenceDataStore(pack)
            setPreferencesFromResource(R.xml.app_settings_v2, rootKey)
            findPreference<Preference>("appInfo")?.let {
                if (pack.mode != AppConstants.APP_CONFIG_MODE_SINGLE) {
                    it.icon = R.drawable.outline_storage_24.asDrawable(requireContext())
                    it.title = parent.subtitle
                    if (!pack.bulkApps.isNullOrEmpty()) {
                        it.isSingleLineTitle = true
                        it.summary = getString(R.string.title_bulk_config_wizard)
                    }
                    it.widgetLayoutResource = 0
                } else {
                    it.icon = PackageHelper.loadAppIcon(pack.app)
                    it.title = PackageHelper.loadAppLabel(pack.app)
                    it.summary = pack.app
                    it.setOnPreferenceClickListener { pref ->
                        MaterialAlertDialogBuilder(pref.context).apply {
                            setTitle(it.title)
                            setItems(
                                R.array.app_action_texts,
                            ) { _, which ->
                                parent.saveConfig()
                                val userIds = PackageHelper.loadUserIds(pack.app)
                                val forceStop = which == 0

                                if (userIds.size == 1) {
                                    startMainActivity(userIds.first(), forceStop)
                                } else if (userIds.size > 1) {
                                    MaterialAlertDialogBuilder(pref.context).apply {
                                        setItems(
                                            userIds.map { id -> id.toString() }.toTypedArray(),
                                        ) { _, userId ->
                                            startMainActivity(userId, forceStop)
                                        }
                                    }.show()
                                }
                            }
                        }.show()

                        true
                    }
                }
            }
            findPreference<Preference>("visibilityReport")?.apply {
                isVisible = pack.mode == AppConstants.APP_CONFIG_MODE_SINGLE
                if (isVisible) {
                    setOnPreferenceClickListener {
                        showVisibilityReport()
                        true
                    }
                }
            }
            findPreference<Preference>("spoofing")?.setOnPreferenceClickListener { _ ->
                parentFragmentManager.beginTransaction()
                    .withAnimations()
                    .replace(
                        R.id.settings_container,
                        AppSpoofingPreferenceFragment(
                            preferenceManager.preferenceDataStore!!
                        )
                    )
                    .addToBackStack(null)
                    .commit()

                true
            }
            findPreference<Preference>("templateConfig")?.setOnPreferenceClickListener { _ ->
                parentFragmentManager.beginTransaction()
                    .withAnimations()
                    .replace(
                        R.id.settings_container,
                        TemplateConfigPreferenceFragment(
                            preferenceManager.preferenceDataStore!!
                        )
                    )
                    .addToBackStack(null)
                    .commit()

                true
            }
            findPreference<Preference>("categoryVoldAppDataIsolation")?.let { category ->
                category.isVisible = !OSUtils.isSamsung()

                if (category.isVisible) {
                    findPreference<SwitchPreferenceCompat>("excludeVoldIsolation")?.let {
                        it.isEnabled = ConfigManager.altVoldAppDataIsolation
                    }
                }
            }
            findPreference<SwitchPreferenceCompat>("invertActivityLaunchProtection")?.let {
                it.summary = getString(R.string.app_invert_activity_launch_protection_desc) + "\n\n" +
                        getString(
                            R.string.app_global_activity_launch_protection_state,
                            (!ConfigManager.disableActivityLaunchProtection).enabledString(resources)
                        )
            }
            findPreference<Preference>("restrictZygotePermissions")?.setOnPreferenceClickListener {
                val gidPairs = Constants.GID_PAIRS

                val checked = gidPairs.values.map {
                    it in pack.config.restrictedZygotePermissions
                }.toBooleanArray()

                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.app_restrict_zygote_permissions)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        pack.config.restrictedZygotePermissions = gidPairs.values.mapIndexedNotNullTo(mutableSetOf()) { i, value ->
                            if (checked[i]) value else null
                        }.toList()
                        showForceStopWarning()
                    }.setMultiChoiceItems(gidPairs.keys.toTypedArray(), checked) { _, i, value ->
                        checked[i] = value
                    }.show()

                true
            }
        }
    }

    class AppSpoofingPreferenceFragment(private val preferenceDataStore: PreferenceDataStore) : BaseAppSettingsPreferenceFragment() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            preferenceManager.preferenceDataStore = preferenceDataStore
            setPreferencesFromResource(R.xml.app_settings_spoofing_v2, rootKey)

            findPreference<SwitchPreferenceCompat>("hideInstallationSource")?.setOnPreferenceChangeListener { _, _ ->
                showForceStopWarning()
                true
            }
            findPreference<SwitchPreferenceCompat>("hideSystemInstallationSource")?.setOnPreferenceChangeListener { _, _ ->
                showForceStopWarning()
                true
            }
            findPreference<SwitchPreferenceCompat>("excludeTargetInstallationSource")?.setOnPreferenceChangeListener { _, _ ->
                showForceStopWarning()
                true
            }
        }
    }

    class TemplateConfigPreferenceFragment(private val preferenceDataStore: PreferenceDataStore) : BaseAppSettingsPreferenceFragment() {
        private fun updateApplyTemplates(useWhitelist: Boolean = pack.config.useWhitelist) {
            findPreference<Preference>("applyTemplates")?.apply {
                title = getString(
                    R.string.app_template_using, pack.config.applyTemplates.size)
                setIcon(
                    if (useWhitelist) {
                        R.drawable.assignment_ind_24
                    } else {
                        R.drawable.assignment_ind_filled_24
                    }
                )
            }
        }

        private fun updateApplyPresets() {
            findPreference<Preference>("applyPresets")?.title =
                getString(R.string.app_preset_using, pack.config.applyPresets.size)
        }

        private fun updateApplySettingsPresets() {
            findPreference<Preference>("applySettingsPresets")?.title =
                getString(R.string.app_settings_preset_using, pack.config.applySettingsPresets.size)
        }

        private fun updateApplySettingsTemplates() {
            findPreference<Preference>("applySettingsTemplates")?.title =
                getString(R.string.app_settings_template_using, pack.config.applySettingTemplates.size)
        }

        private fun updateExtraSettings() {
            findPreference<Preference>("extraSettings")?.title =
                getString(R.string.app_extra_settings_count, pack.config.extraSettings.size)
        }

        private fun updateExtraAppList(useWhiteList: Boolean) {
            findPreference<Preference>("extraAppList")?.title =
                if (useWhiteList) getString(R.string.app_extra_apps_visible_count, pack.config.extraAppList.size)
                else getString(R.string.app_extra_apps_invisible_count, pack.config.extraAppList.size)
        }

        private fun updateExtraOppositeAppList(useWhiteList: Boolean) {
            findPreference<Preference>("extraOppositeAppList")?.title =
                if (!useWhiteList) getString(R.string.app_extra_apps_visible_count, pack.config.extraOppositeAppList.size)
                else getString(R.string.app_extra_apps_invisible_count, pack.config.extraOppositeAppList.size)
        }

        @SuppressLint("DiscouragedApi")
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            preferenceManager.preferenceDataStore = preferenceDataStore
            setPreferencesFromResource(R.xml.app_settings_template_config_v2, rootKey)

            findPreference<ListPreference>("useWhiteList")?.apply {
                val excludeSystemApps = findPreference<SwitchPreferenceCompat>("excludeSystemApps")

                entries = arrayOf(
                    getString(R.string.blacklist),
                    getString(R.string.whitelist),
                )
                entryValues = arrayOf("0", "1")

                excludeSystemApps?.isEnabled = value == "1"

                setOnPreferenceChangeListener { _, newValue ->
                    val useWhitelist = newValue == "1"

                    pack.config.applyTemplates.clear()

                    // swap extra app lists when the work mode was changed
                    val extraAppList = pack.config.extraAppList.toList()
                    pack.config.extraAppList.sync(pack.config.extraOppositeAppList)
                    pack.config.extraOppositeAppList.sync(extraAppList)

                    updateApplyTemplates(useWhitelist)
                    updateExtraAppList(useWhitelist)
                    updateExtraOppositeAppList(useWhitelist)

                    excludeSystemApps?.isEnabled = useWhitelist
                    true
                }
            }
            findPreference<Preference>("applyTemplates")?.setOnPreferenceClickListener {
                val templates = ConfigManager.getTemplateList().mapNotNull {
                    if (it.isWhiteList == pack.config.useWhitelist) it.name else null
                }.toTypedArray()
                val checked = templates.map {
                    pack.config.applyTemplates.contains(it)
                }.toBooleanArray()

                val dialog = MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.app_choose_template)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        pack.config.applyTemplates = templates.mapIndexedNotNullTo(mutableSetOf()) { i, name ->
                            if (checked[i]) name else null
                        }
                        updateApplyTemplates()
                    }

                if (templates.isNotEmpty()) {
                    dialog.setMultiChoiceItems(templates, checked) { _, i, value ->
                        checked[i] = value
                    }
                } else {
                    val emptyView = LayoutListEmptyBinding.inflate(layoutInflater)
                    emptyView.root.isVisible = true
                    emptyView.listEmptyIcon.setImageResource(R.drawable.sentiment_very_dissatisfied_24px)
                    emptyView.listEmptyText.text = getString(R.string.title_template_manage)
                    dialog.setView(emptyView.root)
                }

                dialog.show()

                true
            }
            findPreference<Preference>("applyPresets")?.setOnPreferenceClickListener {
                val presetNames = AppPresets.instance.presetNames
                val presetTranslations = presetNames.map { name ->
                    try {
                        val id = PresetUtils.presetMap[name] ?: 0

                        return@map if (id != 0) { getString(id) } else { name }
                    } catch (_: Throwable) {}

                    name
                }

                val presets = presetNames.zip(presetTranslations).toMap().toSortedMap()
                val checked = presets.keys.map {
                    pack.config.applyPresets.contains(it)
                }.toBooleanArray()
                val presetValues = presets.values.toTypedArray()
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.app_choose_preset)
                    .setMultiChoiceItems(presetValues, checked) { _, i, value -> checked[i] = value }
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        pack.config.applyPresets = presetValues.mapIndexedNotNullTo(mutableSetOf()) { i, name ->
                            if (checked[i]) presets.filterValues { v -> v == name }.keys.first() else null
                        }
                        updateApplyPresets()
                    }
                    .show()
                true
            }
            findPreference<Preference>("applySettingsTemplates")?.apply {
                setOnPreferenceClickListener {
                    val templates = ConfigManager.getSettingTemplateList().mapNotNull { it.name }.toTypedArray()
                    val checked = templates.map {
                        pack.config.applySettingTemplates.contains(it)
                    }.toBooleanArray()

                    val dialog = MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.app_choose_template)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            pack.config.applySettingTemplates = templates.mapIndexedNotNullTo(mutableSetOf()) { i, name ->
                                if (checked[i]) name else null
                            }
                            updateApplySettingsTemplates()
                        }

                    if (templates.isNotEmpty()) {
                        dialog.setMultiChoiceItems(templates, checked) { _, i, value -> checked[i] = value }
                    } else {
                        val emptyView = LayoutListEmptyBinding.inflate(layoutInflater)
                        emptyView.root.isVisible = true
                        emptyView.listEmptyIcon.setImageResource(R.drawable.sentiment_very_dissatisfied_24px)
                        emptyView.listEmptyText.text = getString(R.string.title_template_manage)
                        dialog.setView(emptyView.root)
                    }

                    dialog.show()
                    true
                }
            }
            findPreference<Preference>("applySettingsPresets")?.setOnPreferenceClickListener {
                val presetNames = SettingsPresets.instance.presetNames
                val presetTranslations = presetNames.map { name ->
                    try {
                        val id = PresetUtils.settingsPresetMap[name] ?: 0

                        return@map if (id != 0) { getString(id) } else { name }
                    } catch (_: Throwable) {}

                    name
                }

                val presets = presetNames.zip(presetTranslations).toMap().toSortedMap()
                val checked = presets.keys.map {
                    pack.config.applySettingsPresets.contains(it)
                }.toBooleanArray()
                val presetValues = presets.values.toTypedArray()
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.app_choose_preset)
                    .setMultiChoiceItems(presetValues, checked) { _, i, value -> checked[i] = value }
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        pack.config.applySettingsPresets = presetValues.mapIndexedNotNullTo(mutableSetOf()) { i, name ->
                            if (checked[i]) presets.filterValues { v -> v == name }.keys.first() else null
                        }
                        updateApplySettingsPresets()
                    }
                    .show()
                true
            }
            findPreference<Preference>("extraSettings")?.setOnPreferenceClickListener {
                parent.setFragmentResultListener("setting_select") { _, bundle ->
                    val targetSettings = bundle.toTargetSettingList()
                    pack.config.extraSettings.settingsList.sync(
                        targetSettings as ArrayList<ReplacementItem>)
                    updateExtraSettings()
                    parent.clearFragmentResultListener("setting_select")
                }
                val args = SettingsTemplateInnerFragmentArgs(
                    pack.config.extraSettings.settingsList.targetSettingListToBundle())
                navigate(R.id.nav_settings_template_inner_manage, args.toBundle())
                true
            }
            findPreference<Preference>("extraAppList")?.setOnPreferenceClickListener {
                parent.setFragmentResultListener("app_select") { _, bundle ->
                    pack.config.extraAppList = bundle.getStringArrayList("checked")!!.toMutableSet()
                    updateExtraAppList(pack.config.useWhitelist)
                    parent.clearFragmentResultListener("app_select")
                }

                val args = ScopeFragmentArgs(
                    filterOnlyEnabled = false,
                    checked = pack.config.extraAppList.toTypedArray(),
                    hideMyself = false,
                )
                navigate(R.id.nav_scope, args.toBundle())
                true
            }
            findPreference<Preference>("extraOppositeAppList")?.setOnPreferenceClickListener {
                parent.setFragmentResultListener("app_opposite_select") { _, bundle ->
                    pack.config.extraOppositeAppList = bundle.getStringArrayList("checked")!!.toMutableSet()
                    updateExtraOppositeAppList(pack.config.useWhitelist)
                    parent.clearFragmentResultListener("app_opposite_select")
                }

                val args = ScopeFragmentArgs(
                    filterOnlyEnabled = false,
                    isOpposite = true,
                    checked = pack.config.extraOppositeAppList.toTypedArray(),
                    hideMyself = false,
                )
                navigate(R.id.nav_scope, args.toBundle())
                true
            }
            updateApplyTemplates()
            updateApplyPresets()
            updateApplySettingsTemplates()
            updateApplySettingsPresets()
            updateExtraSettings()
            updateExtraAppList(pack.config.useWhitelist)
            updateExtraOppositeAppList(pack.config.useWhitelist)
        }
    }
}
