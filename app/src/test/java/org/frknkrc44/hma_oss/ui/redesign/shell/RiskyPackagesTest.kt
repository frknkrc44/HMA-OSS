package org.frknkrc44.hma_oss.ui.redesign.shell

import icu.nullptr.hidemyapplist.common.Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskyPackagesTest {

    private val gms = Constants.GMS_PACKAGE_NAME
    private val vending = Constants.VENDING_PACKAGE_NAME

    @Test
    fun `affected keeps input order, drops duplicates and respects the bypass`() {
        val packages = listOf(vending, "p.bank", gms, vending)
        assertEquals(listOf(vending, gms), RiskyPackages.affected(packages, bypass = false))
        assertEquals(emptyList<String>(), RiskyPackages.affected(packages, bypass = true))
        assertEquals(emptyList<String>(), RiskyPackages.affected(listOf("p.bank"), bypass = false))
    }

    @Test
    fun `the risky set matches the legacy warning`() {
        assertEquals(Constants.riskyPackages.toSet(), RiskyPackages.defaultRisky.toSet())
        assertTrue(RiskyPackages.isRisky(Constants.GSF_PACKAGE_NAME, bypass = false))
        assertFalse(RiskyPackages.isRisky(Constants.GSF_PACKAGE_NAME, bypass = true))
    }

    @Test
    fun `guard proceeds at once without risky packages`() {
        val state = RiskyConfirmState(bypass = { false })
        var excluded: Set<String>? = null
        state.guard(listOf("p.bank")) { excluded = it }
        assertEquals(emptySet<String>(), excluded)
        assertNull(state.pending)
    }

    @Test
    fun `guard proceeds at once when the warning is bypassed`() {
        val state = RiskyConfirmState(bypass = { true })
        var excluded: Set<String>? = null
        state.guard(listOf(gms)) { excluded = it }
        assertEquals(emptySet<String>(), excluded)
        assertNull(state.pending)
    }

    @Test
    fun `include all applies to every package`() {
        val state = RiskyConfirmState(bypass = { false })
        var excluded: Set<String>? = null
        state.guard(listOf("p.bank", gms)) { excluded = it }
        assertNull(excluded)
        assertEquals(listOf(gms), state.pending?.risky)
        assertTrue(state.pending!!.canSkip)

        state.includeAll()
        assertEquals(emptySet<String>(), excluded)
        assertNull(state.pending)
    }

    @Test
    fun `skip leaves the risky packages out`() {
        val state = RiskyConfirmState(bypass = { false })
        var excluded: Set<String>? = null
        state.guard(listOf("p.bank", gms, vending)) { excluded = it }
        state.skipRisky()
        assertEquals(setOf(gms, vending), excluded)
        assertNull(state.pending)
    }

    @Test
    fun `cancel never proceeds`() {
        val state = RiskyConfirmState(bypass = { false })
        var called = false
        state.guard(listOf(gms)) { called = true }
        state.cancel()
        assertFalse(called)
        assertNull(state.pending)
    }

    @Test
    fun `skipping is only offered when something is left to apply`() {
        val state = RiskyConfirmState(bypass = { false })
        var called = false
        state.guard(listOf(gms)) { called = true }
        assertFalse(state.pending!!.canSkip)
        state.skipRisky()
        assertFalse(called)

        state.guard(listOf(gms), hasOtherChanges = true) { called = true }
        assertTrue(state.pending!!.canSkip)
        state.skipRisky()
        assertTrue(called)
    }
}
