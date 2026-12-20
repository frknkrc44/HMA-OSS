package org.frknkrc44.hma_oss.data

import org.frknkrc44.hma_oss.data.AppDependencyRules.BILLING_PERMISSION
import org.frknkrc44.hma_oss.data.AppDependencyRules.C2DM_RECEIVE_PERMISSION
import org.frknkrc44.hma_oss.data.AppDependencyRules.CHECK_LICENSE_PERMISSION
import org.frknkrc44.hma_oss.data.AppDependencyRules.GMS_PACKAGE
import org.frknkrc44.hma_oss.data.AppDependencyRules.GMS_VERSION_META_DATA
import org.frknkrc44.hma_oss.data.AppDependencyRules.GSF_PACKAGE
import org.frknkrc44.hma_oss.data.AppDependencyRules.PLAY_STORE_PACKAGE
import org.frknkrc44.hma_oss.data.DependencyReason.GooglePlayServices
import org.frknkrc44.hma_oss.data.DependencyReason.PlayLicensing
import org.frknkrc44.hma_oss.data.DependencyReason.PlayStoreBilling
import org.frknkrc44.hma_oss.data.DependencyReason.PushMessaging
import org.frknkrc44.hma_oss.data.DependencyReason.SharedLibrary
import org.junit.Assert.assertEquals
import org.junit.Test

class AppDependencyRulesTest {
    private val everything = setOf(GMS_PACKAGE, GSF_PACKAGE, PLAY_STORE_PACKAGE, "lib.provider", "app")

    private fun deps(
        metaData: Set<String> = emptySet(),
        permissions: Set<String> = emptySet(),
        libraries: Map<String, Set<String>> = emptyMap(),
        installed: Set<String> = everything,
        packageName: String = "app",
    ) = AppDependencyRules.dependenciesOf(packageName, metaData, permissions, libraries, installed)

    @Test
    fun `no signals means no dependencies`() {
        assertEquals(emptyList<Dependency>(), deps(metaData = setOf("other.key"), permissions = setOf("android.permission.INTERNET")))
    }

    @Test
    fun `play services meta-data needs gms and gsf`() {
        assertEquals(
            listOf(Dependency(GMS_PACKAGE, setOf(GooglePlayServices)), Dependency(GSF_PACKAGE, setOf(GooglePlayServices))),
            deps(metaData = setOf(GMS_VERSION_META_DATA)),
        )
    }

    @Test
    fun `push permission needs gms and gsf`() {
        assertEquals(
            listOf(Dependency(GMS_PACKAGE, setOf(PushMessaging)), Dependency(GSF_PACKAGE, setOf(PushMessaging))),
            deps(permissions = setOf(C2DM_RECEIVE_PERMISSION)),
        )
    }

    @Test
    fun `billing and licensing need the play store with merged reasons`() {
        assertEquals(listOf(Dependency(PLAY_STORE_PACKAGE, setOf(PlayStoreBilling))), deps(permissions = setOf(BILLING_PERMISSION)))
        assertEquals(listOf(Dependency(PLAY_STORE_PACKAGE, setOf(PlayLicensing))), deps(permissions = setOf(CHECK_LICENSE_PERMISSION)))
        assertEquals(
            listOf(Dependency(PLAY_STORE_PACKAGE, setOf(PlayStoreBilling, PlayLicensing))),
            deps(permissions = setOf(BILLING_PERMISSION, CHECK_LICENSE_PERMISSION)),
        )
    }

    @Test
    fun `reasons for the same package are merged`() {
        val result = deps(
            metaData = setOf(GMS_VERSION_META_DATA),
            permissions = setOf(C2DM_RECEIVE_PERMISSION),
            libraries = mapOf(GMS_PACKAGE to setOf("com.google.android.gms.lib")),
        )
        assertEquals(
            listOf(
                Dependency(GMS_PACKAGE, setOf(GooglePlayServices, PushMessaging, SharedLibrary("com.google.android.gms.lib"))),
                Dependency(GSF_PACKAGE, setOf(GooglePlayServices, PushMessaging)),
            ),
            result,
        )
    }

    @Test
    fun `library providers become dependencies but platform does not`() {
        assertEquals(
            listOf(Dependency("lib.provider", setOf(SharedLibrary("a"), SharedLibrary("b")))),
            deps(libraries = mapOf("lib.provider" to setOf("b", "a"), "android" to setOf("org.apache.http.legacy"))),
        )
    }

    @Test
    fun `uninstalled packages are excluded`() {
        assertEquals(
            listOf(Dependency(GMS_PACKAGE, setOf(GooglePlayServices))),
            deps(
                metaData = setOf(GMS_VERSION_META_DATA),
                permissions = setOf(BILLING_PERMISSION),
                libraries = mapOf("missing.provider" to setOf("x")),
                installed = setOf(GMS_PACKAGE),
            ),
        )
    }

    @Test
    fun `an app never depends on itself`() {
        assertEquals(
            listOf(Dependency(GSF_PACKAGE, setOf(GooglePlayServices))),
            deps(
                packageName = GMS_PACKAGE,
                metaData = setOf(GMS_VERSION_META_DATA),
                libraries = mapOf(GMS_PACKAGE to setOf("own.lib")),
            ),
        )
    }
}
