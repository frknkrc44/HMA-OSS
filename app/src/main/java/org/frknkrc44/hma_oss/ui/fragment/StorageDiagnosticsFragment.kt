package org.frknkrc44.hma_oss.ui.fragment

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import dev.androidbroadcast.vbpd.viewBinding
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.ui.util.applyPageWindowInsets
import icu.nullptr.hidemyapplist.ui.util.navController
import icu.nullptr.hidemyapplist.ui.util.setupToolbar
import icu.nullptr.hidemyapplist.ui.util.showToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.databinding.FragmentStorageDiagnosticsBinding
import java.util.concurrent.TimeUnit

/**
 * Read-only diagnostics for the FUSE/storage side of Android data isolation.
 *
 * HMA-OSS only filters package lists seen by apps; /sdcard/Android/data is mounted
 * by the FUSE layer, so this screen exposes the relevant system properties and
 * helper apps, and exports a rule for FuseHide. Nothing here requires root.
 */
class StorageDiagnosticsFragment : Fragment(R.layout.fragment_storage_diagnostics) {

    private val binding by viewBinding(FragmentStorageDiagnosticsBinding::bind)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.root.applyPageWindowInsets(binding.scroll)

        with(binding.toolbar) {
            setupToolbar(
                toolbar = this,
                title = getString(R.string.title_storage_diagnostics),
            )
            setNavigationIcon(R.drawable.baseline_arrow_back_24)
            setNavigationOnClickListener { navController.popBackStack() }
        }

        if (binding.targetPackage.text.isNullOrEmpty()) {
            binding.targetPackage.setText(R.string.diag_default_target_package)
        }

        binding.copyRule.setOnClickListener { copyFuseHideRule() }

        val appContext = requireContext().applicationContext

        binding.openFusehide.setOnClickListener { openFuseHide() }

        // ConfigManager is populated from the service when it is running; keep the
        // call best-effort so the screen also works when the service is off.
        runCatching { hmaApp.loadConfiguration() }

        viewLifecycleOwner.lifecycleScope.launch {
            val state = withContext(Dispatchers.IO) {
                DiagnosticsState(
                    properties = readSystemProperties(SYSTEM_PROPERTY_KEYS),
                    fuseHide = readPackageState(appContext, FUSEHIDE_PACKAGE),
                    fuseFixer = readPackageState(appContext, FUSEFIXER_PACKAGE),
                    altVoldAppDataIsolation = runCatching {
                        ConfigManager.altVoldAppDataIsolation
                    }.getOrNull(),
                    forceMountData = runCatching {
                        ConfigManager.forceMountData
                    }.getOrNull(),
                )
            }

            render(state)
        }
    }

    private fun render(state: DiagnosticsState) {
        val unavailable = getString(R.string.diag_value_unavailable)

        binding.propsText.text = SYSTEM_PROPERTY_KEYS.joinToString("\n") { key ->
            getString(
                R.string.diag_row,
                key,
                state.properties[key]?.takeIf { it.isNotEmpty() } ?: unavailable,
            )
        }

        binding.configText.text = listOf(
            getString(
                R.string.diag_row,
                getString(R.string.diag_config_alt_vold),
                booleanText(state.altVoldAppDataIsolation),
            ),
            getString(
                R.string.diag_row,
                getString(R.string.diag_config_force_mount),
                booleanText(state.forceMountData),
            ),
        ).joinToString("\n")

        binding.fusehideStatus.text = packageStateText(
            getString(R.string.diag_app_fusehide),
            state.fuseHide,
        )
        binding.fusefixerStatus.text = packageStateText(
            getString(R.string.diag_app_fusefixer),
            state.fuseFixer,
        )
        binding.openFusehide.isVisible = state.fuseHide.installed
    }

    private fun booleanText(value: Boolean?): String = when (value) {
        null -> getString(R.string.diag_value_unavailable)
        true -> getString(R.string.enabled)
        false -> getString(R.string.disabled)
    }

    private fun packageStateText(appName: String, state: PackageState): String {
        val status = when {
            !state.installed -> getString(R.string.diag_app_not_installed)
            state.version.isNullOrEmpty() -> getString(R.string.diag_app_installed_no_version)
            else -> getString(R.string.diag_app_installed, state.version)
        }

        return getString(R.string.diag_row, appName, status)
    }

    private fun copyFuseHideRule() {
        val packageName = binding.targetPackage.text?.toString()?.trim().orEmpty()
        if (packageName.isEmpty()) {
            showToast(R.string.diag_package_required)
            return
        }

        val rule = "[$packageName]\nAndroid/data"
        val clipboard = requireContext()
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

        if (clipboard == null) {
            showToast(R.string.diag_copy_failed)
            return
        }

        runCatching {
            clipboard.setPrimaryClip(
                ClipData.newPlainText(getString(R.string.title_storage_diagnostics), rule)
            )
        }.onFailure {
            showToast(R.string.diag_copy_failed)
        }.onSuccess {
            // Android 13 and later show their own clipboard confirmation.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                showToast(R.string.diag_rule_copied)
            }
        }
    }

    private fun openFuseHide() {
        // getLaunchIntentForPackage returns null when FuseHide has no launcher entry;
        // fall back to the app details page so the user can still open it manually.
        val launchIntent = runCatching {
            requireContext().packageManager.getLaunchIntentForPackage(FUSEHIDE_PACKAGE)
        }.getOrNull()

        val intent = launchIntent ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:$FUSEHIDE_PACKAGE".toUri()
        }

        runCatching { startActivity(intent) }
            .onFailure { showToast(R.string.diag_open_fusehide_failed) }
    }

    private fun readSystemProperties(keys: List<String>): Map<String, String?> {
        val dumped = runCatching { dumpSystemProperties() }.getOrNull()

        return keys.associateWith { key ->
            dumped?.get(key)?.takeIf { it.isNotEmpty() } ?: readSystemProperty(key)
        }
    }

    /**
     * Reads all properties in one go through getprop, which works without root.
     * Returns an empty map if the binary cannot be executed.
     */
    private fun dumpSystemProperties(): Map<String, String> {
        var lastError: Throwable? = null

        for (binary in GETPROP_BINARIES) {
            try {
                val process = ProcessBuilder(binary).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                if (!process.waitFor(1, TimeUnit.SECONDS)) {
                    process.destroy()
                }

                val linePattern = Regex("""^\[(.*?)]: \[(.*)]$""")

                return output.lines().mapNotNull { line ->
                    val match = linePattern.matchEntire(line) ?: return@mapNotNull null
                    match.groupValues[1] to match.groupValues[2]
                }.toMap()
            } catch (t: Throwable) {
                lastError = t
            }
        }

        throw lastError ?: IllegalStateException("No getprop binary available")
    }

    /**
     * Fallback for environments where spawning getprop is not permitted. Hidden
     * API access may be denied, so every failure simply yields null.
     */
    private fun readSystemProperty(key: String): String? = runCatching {
        val systemProperties = Class.forName("android.os.SystemProperties")
        val getter = systemProperties.getMethod(
            "get",
            String::class.java,
            String::class.java,
        )
        (getter.invoke(null, key, "") as? String)?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun readPackageState(context: Context, packageName: String): PackageState {
        return try {
            val info = context.packageManager.getPackageInfo(packageName, 0)
            PackageState(installed = true, version = info.versionName)
        } catch (_: Throwable) {
            PackageState(installed = false, version = null)
        }
    }

    private data class PackageState(
        val installed: Boolean,
        val version: String?,
    )

    private data class DiagnosticsState(
        val properties: Map<String, String?>,
        val fuseHide: PackageState,
        val fuseFixer: PackageState,
        val altVoldAppDataIsolation: Boolean?,
        val forceMountData: Boolean?,
    )

    private companion object {
        const val FUSEHIDE_PACKAGE = "io.github.xiaotong6666.fusehide"
        const val FUSEFIXER_PACKAGE = "io.github.a13e300.fusefixer"

        val SYSTEM_PROPERTY_KEYS = listOf(
            "ro.fuse.bpf.is_running",
            "persist.sys.vold_app_data_isolation_enabled",
            "persist.sys.fuse",
            "external_storage.sdcardfs.enabled",
        )

        val GETPROP_BINARIES = listOf("/system/bin/getprop", "getprop")
    }
}
