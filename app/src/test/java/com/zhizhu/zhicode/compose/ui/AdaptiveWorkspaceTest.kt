package com.zhizhu.zhicode.compose.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveWorkspaceTest {
    @Test
    fun compactAndSettingsThresholdsUseAvailableLandscapeWidth() {
        assertFalse(AdaptiveWorkspaceGeometry(1200, landscape = false).wide)
        assertFalse(AdaptiveWorkspaceGeometry(559, landscape = true).wide)
        assertTrue(AdaptiveWorkspaceGeometry(560, landscape = true).wide)
        assertFalse(AdaptiveWorkspaceGeometry(559, landscape = true).splitSettings)
        assertTrue(AdaptiveWorkspaceGeometry(560, landscape = true).splitSettings)
        assertFalse(AdaptiveWorkspaceGeometry(640, landscape = false).splitSettings)
    }

    @Test
    fun phoneLandscapePinsRailAndSplitsSettings() {
        val phone = AdaptiveWorkspaceGeometry(640, landscape = true)
        assertTrue(phone.wide)
        assertTrue(phone.splitSettings)
        assertFalse(phone.canPinSidebar)
        assertEquals(WorkspacePanelPlacement.InPlace, phone.panelPlacement(toolSelected = true, sidebarExpanded = false))
    }

    @Test
    fun sidebarAndToolPaneLeaveRoomForChat() {
        assertFalse(AdaptiveWorkspaceGeometry(664, true).canPinSidebar)
        assertTrue(AdaptiveWorkspaceGeometry(665, true).canPinSidebar)
        for (expanded in listOf(false, true)) {
            val minimum = if (expanded) 986 else 778
            val small = AdaptiveWorkspaceGeometry(minimum - 1, true)
            val large = AdaptiveWorkspaceGeometry(minimum, true)
            assertEquals(WorkspacePanelPlacement.Closed, small.panelPlacement(false, expanded))
            assertEquals(WorkspacePanelPlacement.InPlace, small.panelPlacement(true, expanded))
            assertEquals(WorkspacePanelPlacement.SideBySide, large.panelPlacement(true, expanded))
        }
    }

    @Test
    fun composerOnlyCentersWhenBlankAndKeyboardIsClosed() {
        assertTrue(centerLandscapeComposer(true, true, 256f, false))
        assertFalse(centerLandscapeComposer(true, true, 255f, false))
        assertFalse(centerLandscapeComposer(true, true, 400f, true))
        assertFalse(centerLandscapeComposer(true, false, 400f, false))
        assertFalse(centerLandscapeComposer(false, true, 400f, false))
    }
}
