package org.frknkrc44.hma_oss.data

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.SharedLibraryInfo
import android.content.pm.VersionedPackage
import android.os.Build
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Dependency-relevant declarations of one app's manifest. */
data class AppManifestSignals(
    val metaDataKeys: Set<String> = emptySet(),
    val requestedPermissions: Set<String> = emptySet(),
    /** Resolved code paths of the shared/static libraries the app loads (`ApplicationInfo.sharedLibraryFiles`). */
    val sharedLibraryFiles: Set<String> = emptySet(),
)

/** A library known to the package manager (`PackageManager.getSharedLibraries`). */
data class SharedLibraryRecord(
    val name: String,
    /** Package that declares the library; null when unknown. */
    val declaringPackage: String?,
    /** Built into the platform (e.g. jars in `/system/framework`) rather than provided by an installed package. */
    val isBuiltin: Boolean,
    /** Packages that use the library, as far as the caller may see them. */
    val dependentPackages: Set<String>,
    /** APK paths of [declaringPackage], matched against [AppManifestSignals.sharedLibraryFiles]. */
    val codePaths: Set<String> = emptySet(),
)

/** Package manager access for [AppDependencyRepository]; called on a background dispatcher and may throw. */
interface PackageSource {
    /** Packages installed in any user profile. */
    suspend fun installedPackages(): Set<String>

    /** Signals of [packageName], or null when it cannot be read. */
    fun manifest(packageName: String): AppManifestSignals?

    fun sharedLibraries(): List<SharedLibraryRecord>
}

/**
 * Which installed packages each app needs to work, detected from public manifest data in the
 * manager process (see [AppDependencyRules]). Results are cached until [invalidate]; the
 * production [instance] invalidates whenever the set of installed packages in
 * [PackageHelper.appList] changes.
 *
 * Never throws: unreadable packages, missing permissions and package manager errors yield no
 * dependencies.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppDependencyRepository(
    private val source: PackageSource,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private class LibraryIndex(
        val installed: Set<String>,
        /** dependent package → (provider package → library names) */
        val byDependent: Map<String, Map<String, Set<String>>>,
        /** library APK path → (provider package, library name) */
        val byPath: Map<String, List<Pair<String, String>>>,
    )

    /** Replaced on [invalidate], so late writes from stale computations are dropped with it. */
    private class Cache(val generation: Long) {
        val mutex = Mutex()
        var index: LibraryIndex? = null
        var all: Map<String, List<Dependency>>? = null
        var usedBy: Map<String, Set<String>>? = null
        val perPackage = ConcurrentHashMap<String, List<Dependency>>()
    }

    @Volatile
    private var cache = Cache(0)
    private val generation = MutableStateFlow(0L)

    /** Dependencies of every installed app (apps without any are included with an empty list). */
    val allDependencies: Flow<Map<String, List<Dependency>>> =
        generation.mapLatest { allDependencies() }.flowOn(dispatcher)

    /** Drops every cached result; [allDependencies] recomputes and emits again. */
    fun invalidate() {
        synchronized(this) {
            cache = Cache(cache.generation + 1)
            generation.value = cache.generation
        }
    }

    suspend fun dependenciesOf(packageName: String): List<Dependency> = withContext(dispatcher) {
        val current = cache
        current.all?.let { return@withContext it[packageName].orEmpty() }
        current.perPackage[packageName]?.let { return@withContext it }
        compute(packageName, index(current)).also { current.perPackage[packageName] = it }
    }

    /** Installed apps that need [frameworkPackage]; built once over all apps and cached. */
    suspend fun usedBy(frameworkPackage: String): Set<String> = withContext(dispatcher) {
        val current = cache
        current.usedBy?.let { return@withContext it[frameworkPackage].orEmpty() }
        val all = all(current)
        current.mutex.withLock {
            current.usedBy ?: buildMap<String, MutableSet<String>> {
                for ((app, dependencies) in all) {
                    for (dependency in dependencies) getOrPut(dependency.packageName) { sortedSetOf() } += app
                }
            }.also { current.usedBy = it }
        }[frameworkPackage].orEmpty()
    }

    suspend fun allDependencies(): Map<String, List<Dependency>> = withContext(dispatcher) { all(cache) }

    private suspend fun all(current: Cache): Map<String, List<Dependency>> {
        current.all?.let { return it }
        val index = index(current)
        return current.mutex.withLock {
            current.all ?: index.installed.sorted().associateWith { pkg ->
                current.perPackage[pkg] ?: compute(pkg, index)
            }.also { current.all = it }
        }
    }

    private suspend fun index(current: Cache): LibraryIndex {
        current.index?.let { return it }
        return current.mutex.withLock { current.index ?: buildIndex().also { current.index = it } }
    }

    private suspend fun buildIndex(): LibraryIndex {
        val installed = try {
            source.installedPackages()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptySet()
        }
        val libraries = safely { source.sharedLibraries() }.orEmpty()
            .filter { !it.isBuiltin && it.declaringPackage != null }

        val byDependent = HashMap<String, MutableMap<String, MutableSet<String>>>()
        val byPath = HashMap<String, MutableList<Pair<String, String>>>()
        for (library in libraries) {
            val provider = library.declaringPackage!!
            for (dependent in library.dependentPackages) {
                byDependent.getOrPut(dependent) { HashMap() }.getOrPut(provider) { HashSet() } += library.name
            }
            for (path in library.codePaths) byPath.getOrPut(path) { ArrayList() } += provider to library.name
        }
        // Static library packages (e.g. Trichrome) are often missing from installed-package lists.
        return LibraryIndex(installed + libraries.mapNotNull { it.declaringPackage }, byDependent, byPath)
    }

    private fun compute(packageName: String, index: LibraryIndex): List<Dependency> {
        val manifest = safely { source.manifest(packageName) } ?: return emptyList()
        val providers = HashMap<String, MutableSet<String>>()
        index.byDependent[packageName]?.forEach { (provider, names) -> providers.getOrPut(provider) { HashSet() } += names }
        for (path in manifest.sharedLibraryFiles) {
            index.byPath[path]?.forEach { (provider, name) -> providers.getOrPut(provider) { HashSet() } += name }
        }
        return AppDependencyRules.dependenciesOf(
            packageName = packageName,
            metaDataKeys = manifest.metaDataKeys,
            requestedPermissions = manifest.requestedPermissions,
            libraryProviders = providers,
            installed = index.installed,
        )
    }

    private inline fun <T> safely(block: () -> T): T? = try {
        block()
    } catch (_: Throwable) {
        null
    }

    companion object {
        val instance: AppDependencyRepository by lazy {
            AppDependencyRepository(AndroidPackageSource(hmaApp.packageManager)).also { repository ->
                hmaApp.globalScope.launch {
                    PackageHelper.appList.map { it.toSet() }.distinctUntilChanged().collect { repository.invalidate() }
                }
            }
        }
    }
}

/**
 * Reads packages through the manager's own [PackageManager] (public APIs only; the module
 * service only returns flag-less `PackageInfo`).
 *
 * Multi-user: the package manager only answers for the manager's user. Apps installed only in
 * another profile are read from their APK ([PackageManager.getPackageArchiveInfo] on the
 * `sourceDir` reported by the module for the first profile that has the app), which yields
 * meta-data and permissions but no resolved libraries; library users are also only known for
 * the manager's user.
 *
 * Seeing static libraries in [PackageManager.getSharedLibraries] needs one of
 * INSTALL_PACKAGES / DELETE_PACKAGES / REQUEST_DELETE_PACKAGES (declared by the manager) or
 * ACCESS_SHARED_LIBRARIES; listing their users relies on QUERY_ALL_PACKAGES (declared).
 */
class AndroidPackageSource(private val pm: PackageManager) : PackageSource {
    private val flags = PackageManager.GET_META_DATA or PackageManager.GET_PERMISSIONS or
        PackageManager.GET_SHARED_LIBRARY_FILES

    override suspend fun installedPackages(): Set<String> {
        val packages = PackageHelper.appList.first().toHashSet()
        try {
            installedPackageInfos().mapTo(packages) { it.packageName }
        } catch (_: Throwable) {
        }
        return packages
    }

    override fun manifest(packageName: String): AppManifestSignals? {
        val info = try {
            packageInfo(packageName, flags)
        } catch (_: PackageManager.NameNotFoundException) {
            archiveInfoFromOtherProfile(packageName)
        } ?: return null
        val appInfo = info.applicationInfo
        return AppManifestSignals(
            metaDataKeys = appInfo?.metaData?.keySet()?.toSet().orEmpty(),
            requestedPermissions = info.requestedPermissions?.toSet().orEmpty(),
            sharedLibraryFiles = appInfo?.sharedLibraryFiles?.toSet().orEmpty(),
        )
    }

    override fun sharedLibraries(): List<SharedLibraryRecord> {
        val codePathCache = HashMap<VersionedPackage, Set<String>>()
        return pm.getSharedLibraries(0).map { library ->
            val declaring: VersionedPackage? = library.declaringPackage
            val builtin = library.type == SharedLibraryInfo.TYPE_BUILTIN
            SharedLibraryRecord(
                name = library.name,
                declaringPackage = declaring?.packageName,
                isBuiltin = builtin,
                dependentPackages = library.dependentPackages.mapTo(HashSet()) { it.packageName },
                codePaths = if (builtin || declaring == null) emptySet() else {
                    codePathCache.getOrPut(declaring) { codePathsOf(declaring) }
                },
            )
        }
    }

    private fun codePathsOf(declaring: VersionedPackage): Set<String> = try {
        val appInfo = pm.getPackageInfo(declaring, 0).applicationInfo
        buildSet {
            appInfo?.sourceDir?.let(::add)
            appInfo?.splitSourceDirs?.let(::addAll)
        }
    } catch (_: Throwable) {
        emptySet()
    }

    private fun archiveInfoFromOtherProfile(packageName: String): PackageInfo? = try {
        PackageHelper.loadPackageInfo(packageName).applicationInfo?.sourceDir
            ?.let { pm.getPackageArchiveInfo(it, flags) }
    } catch (_: Throwable) {
        null
    }

    private fun packageInfo(packageName: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, flags)
        }

    private fun installedPackageInfos(): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }
}
