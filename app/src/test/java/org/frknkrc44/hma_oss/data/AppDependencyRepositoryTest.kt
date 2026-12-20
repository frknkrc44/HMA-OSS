package org.frknkrc44.hma_oss.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.frknkrc44.hma_oss.data.AppDependencyRules.BILLING_PERMISSION
import org.frknkrc44.hma_oss.data.AppDependencyRules.GMS_PACKAGE
import org.frknkrc44.hma_oss.data.AppDependencyRules.GMS_VERSION_META_DATA
import org.frknkrc44.hma_oss.data.AppDependencyRules.GSF_PACKAGE
import org.frknkrc44.hma_oss.data.AppDependencyRules.PLAY_STORE_PACKAGE
import org.frknkrc44.hma_oss.data.DependencyReason.GooglePlayServices
import org.frknkrc44.hma_oss.data.DependencyReason.SharedLibrary
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppDependencyRepositoryTest {

    private class FakeSource : PackageSource {
        var installed = setOf(GMS_PACKAGE, GSF_PACKAGE, PLAY_STORE_PACKAGE, "maps", "shop", "browser", "plain")
        val manifests = mutableMapOf(
            "maps" to AppManifestSignals(metaDataKeys = setOf(GMS_VERSION_META_DATA)),
            "shop" to AppManifestSignals(requestedPermissions = setOf(BILLING_PERMISSION)),
            "browser" to AppManifestSignals(sharedLibraryFiles = setOf("/data/app/trichrome/base.apk")),
            "plain" to AppManifestSignals(),
            GMS_PACKAGE to AppManifestSignals(metaDataKeys = setOf(GMS_VERSION_META_DATA)),
        )
        var libraries = listOf(
            SharedLibraryRecord(
                name = "trichrome",
                declaringPackage = "trichrome.lib",
                isBuiltin = false,
                dependentPackages = emptySet(),
                codePaths = setOf("/data/app/trichrome/base.apk"),
            ),
            SharedLibraryRecord("vendor.ext", "ext.provider", false, setOf("plain")),
            SharedLibraryRecord("org.apache.http.legacy", "android", true, setOf("maps")),
        )
        var failManifestFor = emptySet<String>()
        var failLibraries = false
        var failInstalled = false
        val manifestCalls = mutableMapOf<String, Int>()
        var installedCalls = 0

        override suspend fun installedPackages(): Set<String> {
            installedCalls++
            if (failInstalled) throw SecurityException("denied")
            return installed
        }

        override fun manifest(packageName: String): AppManifestSignals? {
            manifestCalls.merge(packageName, 1, Int::plus)
            if (packageName in failManifestFor) throw SecurityException("denied")
            return manifests[packageName]
        }

        override fun sharedLibraries(): List<SharedLibraryRecord> {
            if (failLibraries) throw SecurityException("denied")
            return libraries
        }
    }

    private val source = FakeSource()

    private fun repository(dispatcher: kotlinx.coroutines.CoroutineDispatcher) = AppDependencyRepository(source, dispatcher)

    @Test
    fun `detects manifest signals and library providers`() = runTest {
        val repo = repository(UnconfinedTestDispatcher(testScheduler))

        assertEquals(
            listOf(Dependency(GMS_PACKAGE, setOf(GooglePlayServices)), Dependency(GSF_PACKAGE, setOf(GooglePlayServices))),
            repo.dependenciesOf("maps"),
        )
        assertEquals(listOf(Dependency("trichrome.lib", setOf(SharedLibrary("trichrome")))), repo.dependenciesOf("browser"))
        assertEquals(listOf(Dependency("ext.provider", setOf(SharedLibrary("vendor.ext")))), repo.dependenciesOf("plain"))
        assertEquals(listOf(Dependency(GSF_PACKAGE, setOf(GooglePlayServices))), repo.dependenciesOf(GMS_PACKAGE))
    }

    @Test
    fun `results are cached until invalidated`() = runTest {
        val repo = repository(UnconfinedTestDispatcher(testScheduler))

        repo.dependenciesOf("shop")
        repo.dependenciesOf("shop")
        repo.allDependencies()
        repo.usedBy(PLAY_STORE_PACKAGE)
        assertEquals(1, source.manifestCalls["shop"])
        assertEquals(1, source.installedCalls)

        source.manifests["shop"] = AppManifestSignals()
        repo.invalidate()
        assertEquals(emptyList<Dependency>(), repo.dependenciesOf("shop"))
        assertEquals(2, source.manifestCalls["shop"])
        assertEquals(2, source.installedCalls)
    }

    @Test
    fun `reverse index lists apps using a framework package`() = runTest {
        val repo = repository(UnconfinedTestDispatcher(testScheduler))

        assertEquals(setOf("maps"), repo.usedBy(GMS_PACKAGE))
        assertEquals(setOf("maps", GMS_PACKAGE), repo.usedBy(GSF_PACKAGE))
        assertEquals(setOf("shop"), repo.usedBy(PLAY_STORE_PACKAGE))
        assertEquals(setOf("browser"), repo.usedBy("trichrome.lib"))
        assertEquals(emptySet<String>(), repo.usedBy("android"))
        assertEquals(emptySet<String>(), repo.usedBy("unknown"))

        source.installed = source.installed - "shop"
        repo.invalidate()
        assertEquals(emptySet<String>(), repo.usedBy(PLAY_STORE_PACKAGE))
    }

    @Test
    fun `flow emits all apps and re-emits after invalidation`() = runTest {
        val repo = repository(UnconfinedTestDispatcher(testScheduler))

        val first = repo.allDependencies.first()
        assertEquals(source.installed + "trichrome.lib" + "ext.provider", first.keys)
        assertEquals(emptyList<Dependency>(), first.getValue(PLAY_STORE_PACKAGE))
        assertEquals(PLAY_STORE_PACKAGE, first.getValue("shop").single().packageName)

        source.manifests.remove("shop")
        repo.invalidate()
        assertEquals(emptyList<Dependency>(), repo.allDependencies.first().getValue("shop"))
    }

    @Test
    fun `errors and unknown packages yield no dependencies`() = runTest {
        source.failManifestFor = setOf("maps")
        source.failLibraries = true
        val repo = repository(UnconfinedTestDispatcher(testScheduler))

        assertEquals(emptyList<Dependency>(), repo.dependenciesOf("maps"))
        assertEquals(emptyList<Dependency>(), repo.dependenciesOf("browser"))
        assertEquals(emptyList<Dependency>(), repo.dependenciesOf("not.installed"))
        assertEquals(PLAY_STORE_PACKAGE, repo.dependenciesOf("shop").single().packageName)

        source.failInstalled = true
        repo.invalidate()
        assertEquals(emptyList<Dependency>(), repo.dependenciesOf("shop"))
        assertEquals(emptyMap<String, List<Dependency>>(), repo.allDependencies())
    }
}
