package org.frknkrc44.hma_oss.data

/** Why an app needs another installed package to work. */
sealed interface DependencyReason {
    /** The app embeds Google Play services client libraries (`com.google.android.gms.version` meta-data). */
    data object GooglePlayServices : DependencyReason

    /** The app receives push messages through Firebase Cloud Messaging / C2DM. */
    data object PushMessaging : DependencyReason

    /** The app sells in-app purchases or subscriptions through Google Play Billing. */
    data object PlayStoreBilling : DependencyReason

    /** The app checks its license through the Google Play Licensing service. */
    data object PlayLicensing : DependencyReason

    /** The app loads the shared or static library [libraryName] that another package provides. */
    data class SharedLibrary(val libraryName: String) : DependencyReason
}

/** An installed package that the app needs, with every reason found for it. */
data class Dependency(
    val packageName: String,
    val reasons: Set<DependencyReason>,
)

/**
 * Manifest-based dependency detection. Signals are only declarations, so an app may need a
 * package without declaring it (dynamic code, reflection, intents) or declare one it never uses.
 */
object AppDependencyRules {
    const val GMS_PACKAGE = "com.google.android.gms"
    const val GSF_PACKAGE = "com.google.android.gsf"
    const val PLAY_STORE_PACKAGE = "com.android.vending"

    const val GMS_VERSION_META_DATA = "com.google.android.gms.version"
    const val C2DM_RECEIVE_PERMISSION = "com.google.android.c2dm.permission.RECEIVE"
    const val BILLING_PERMISSION = "com.android.vending.BILLING"
    const val CHECK_LICENSE_PERMISSION = "com.android.vending.CHECK_LICENSE"

    /** Library declaring packages that are part of the platform rather than an installed app. */
    val platformPackages = setOf("android")

    /**
     * @param libraryProviders package that provides a library the app uses → names of those libraries
     * @param installed packages installed for the user; dependencies on other packages are dropped
     * @return dependencies in a stable order (Play services, services framework, Play Store, then
     *   library providers by package name); never contains [packageName] itself
     */
    fun dependenciesOf(
        packageName: String,
        metaDataKeys: Set<String>,
        requestedPermissions: Set<String>,
        libraryProviders: Map<String, Set<String>>,
        installed: Set<String>,
    ): List<Dependency> {
        val found = LinkedHashMap<String, MutableSet<DependencyReason>>()
        fun add(target: String, reason: DependencyReason) {
            if (target == packageName || target in platformPackages || target !in installed) return
            found.getOrPut(target) { LinkedHashSet() } += reason
        }

        if (GMS_VERSION_META_DATA in metaDataKeys) {
            add(GMS_PACKAGE, DependencyReason.GooglePlayServices)
            add(GSF_PACKAGE, DependencyReason.GooglePlayServices)
        }
        if (C2DM_RECEIVE_PERMISSION in requestedPermissions) {
            add(GMS_PACKAGE, DependencyReason.PushMessaging)
            add(GSF_PACKAGE, DependencyReason.PushMessaging)
        }
        if (BILLING_PERMISSION in requestedPermissions) {
            add(PLAY_STORE_PACKAGE, DependencyReason.PlayStoreBilling)
        }
        if (CHECK_LICENSE_PERMISSION in requestedPermissions) {
            add(PLAY_STORE_PACKAGE, DependencyReason.PlayLicensing)
        }
        for ((provider, libraries) in libraryProviders.toSortedMap()) {
            for (library in libraries.sorted()) add(provider, DependencyReason.SharedLibrary(library))
        }

        return found.map { (target, reasons) -> Dependency(target, reasons) }
    }
}
