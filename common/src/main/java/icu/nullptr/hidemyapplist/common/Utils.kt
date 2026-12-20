package icu.nullptr.hidemyapplist.common

import android.content.pm.ApplicationInfo
import android.content.pm.IPackageManager
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Binder
import android.os.Build
import icu.nullptr.hidemyapplist.common.CollectionUtils.removeIf
import kotlinx.serialization.json.Json
import java.util.zip.ZipFile

object Utils {

    fun generateRandomString(length: Int, allowedChars: List<Char>): String {
        return (0 until length)
            .map { allowedChars.random() }
            .joinToString("")
    }

    fun generateRandomHex(length: Int) = generateRandomString(
        length,
        ('a' .. 'f') + ('0' .. '9').toList(),
    )

    fun IPackageManager.getInstalledApplicationsCompat(flags: Long, userId: Int): List<ApplicationInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            this.getInstalledApplications(flags, userId)
        } else {
            this.getInstalledApplications(flags.toInt(), userId)
        }.list
    }

    fun IPackageManager.getPackageUidCompat(packageName: String, flags: Long, userId: Int): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            this.getPackageUid(packageName, flags, userId)
        } else {
            this.getPackageUid(packageName, flags.toInt(), userId)
        }
    }

    fun IPackageManager.getPackageInfoCompat(packageName: String, flags: Long, userId: Int): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            this.getPackageInfo(packageName, flags, userId)
        } else {
            this.getPackageInfo(packageName, flags.toInt(), userId)
        }
    }

    fun String?.startsWithMultiple(vararg targets: String): Boolean {
        return !(isNullOrEmpty() || targets.isEmpty()) && targets.any { startsWith(it) }
    }

    fun String?.endsWithMultiple(vararg targets: String): Boolean {
        return !(isNullOrEmpty() || targets.isEmpty()) && targets.any { endsWith(it) }
    }

    fun String?.containsMultiple(vararg targets: String): Boolean {
        return !(isNullOrEmpty() || targets.isEmpty()) && targets.any { contains(it) }
    }

    fun ResolveInfo?.getPackageName(): String? {
        if (this == null) return null

        return resolvePackageName
            ?: activityInfo?.packageName
            ?: serviceInfo?.packageName
            ?: providerInfo?.packageName
    }

    fun checkAPKFiles(appInfo: ApplicationInfo, onZipFile: (String, ZipFile) -> Boolean): Boolean {
        return setOf(appInfo.sourceDir, appInfo.publicSourceDir).any { filePath ->
            ZipFile(filePath).use { zipFile -> onZipFile(filePath, zipFile) }
        }
    }

    @Suppress("DestructuringDeclaration")
    fun JsonConfig.cleanRemnantsFromConfig() {
        // STEP 1: Remove empty app and settings templates
        templates.removeIf { _, template -> template.appList.isEmpty() }
        settingsTemplates.removeIf { _, template -> template.settingsList.isEmpty() }

        // STEP 2: Remove mismatching items
        // Profile bodies are kept even when empty
        for (app in scope.values) cleanAppConfigRemnants(app)
        for (profile in profiles.values) cleanAppConfigRemnants(profile)
        defaultConfig?.let { cleanAppConfigRemnants(it) }

        // STEP 3: Unlink missing profiles; profiles don't nest
        for (app in scope.values) {
            if (app.profile != null && !profiles.containsKey(app.profile)) app.profile = null
        }
        for (profile in profiles.values) profile.profile = null
        defaultConfig?.let { if (it.profile != null && !profiles.containsKey(it.profile)) it.profile = null }
    }

    private fun JsonConfig.cleanAppConfigRemnants(app: JsonConfig.AppConfig) {
        app.applyTemplates.removeIf { !templates.containsKey(it) }
        app.applyPresets.removeIf { it !in AppPresets.instance.presetNames }
        app.applySettingTemplates.removeIf { !settingsTemplates.containsKey(it) }
        app.applySettingsPresets.removeIf { it !in SettingsPresets.instance.presetNames }
    }

    fun getCallingUser() = getUserFromCallingUid(Binder.getCallingUid())

    fun getUserFromCallingUid(uid: Int) = uid / 100000

    fun PackageManager.isPackageAvailable(packageName: String) = try {
        getPackageUid(packageName, 0) >= 0
    } catch (_: Throwable) {
        false
    }

    fun ApplicationInfo.isSystemApp() = flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
            flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0

    val conflictedModules = arrayOf(
        "com.tsng.hidemyapplist",
        "com.google.android.hmal",
    )

    val encoder = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
}
