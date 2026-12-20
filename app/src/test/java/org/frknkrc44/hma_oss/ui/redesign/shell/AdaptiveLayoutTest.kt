package org.frknkrc44.hma_oss.ui.redesign.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun `list and detail sit side by side from 840 dp`() {
        assertEquals(PaneMode.Single, AdaptiveLayout.paneMode(411))
        assertEquals(PaneMode.Single, AdaptiveLayout.paneMode(839))
        assertEquals(PaneMode.ListDetail, AdaptiveLayout.paneMode(840))
        assertEquals(PaneMode.ListDetail, AdaptiveLayout.paneMode(1280))
    }

    @Test
    fun `short windows are compact, unknown heights are not`() {
        assertTrue(AdaptiveLayout.isCompactHeight(360))
        assertTrue(AdaptiveLayout.isCompactHeight(479))
        assertFalse(AdaptiveLayout.isCompactHeight(480))
        assertFalse(AdaptiveLayout.isCompactHeight(0))
    }

    @Test
    fun `list pane takes 40 percent within its bounds`() {
        assertEquals(320f, AdaptiveLayout.listPaneWidthDp(760f), 0.01f)
        assertEquals(400f, AdaptiveLayout.listPaneWidthDp(1000f), 0.01f)
        assertEquals(412f, AdaptiveLayout.listPaneWidthDp(1840f), 0.01f)
    }

    @Test
    fun `selected item opens full screen only once the window is known to be narrow`() {
        assertEquals("pkg", AdaptiveLayout.pendingFullScreen(600, "pkg"))
        assertNull(AdaptiveLayout.pendingFullScreen(840, "pkg"))
        assertNull(AdaptiveLayout.pendingFullScreen<String>(600, null))
        // Width not measured yet
        assertNull(AdaptiveLayout.pendingFullScreen(0, "pkg"))
    }
}
