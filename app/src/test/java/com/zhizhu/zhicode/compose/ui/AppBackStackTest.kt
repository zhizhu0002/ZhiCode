package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class AppBackStackTest {

    @Test
    fun reopenedOobePushesAndPopsOverExistingStack() {
        val inSettings = WorkspaceUiState(settingsOpen = true, oobeOpen = false)
        val reopened = inSettings.copy(oobeOpen = true)

        val baseStack = buildAppBackStack(inSettings, oobeRequired = false)
        val oobeStack = buildAppBackStack(reopened, oobeRequired = false)
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub), baseStack)
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub, AppKey.Oobe), oobeStack)

        val nav = baseStack.toMutableList()
        reconcileBackStack(nav, oobeStack)
        assertEquals(oobeStack, nav)

        reconcileBackStack(nav, baseStack)
        assertEquals(baseStack, nav)
    }
}
