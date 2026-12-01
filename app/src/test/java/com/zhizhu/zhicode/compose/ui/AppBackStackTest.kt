package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class AppBackStackTest {

    @Test
    fun uiDebugKeepsItsActualBackDestination() {
        val settings = WorkspaceUiState(settingsOpen = true, oobeOpen = false)
        val fromSettings = buildAppBackStack(settings.copy(uiDebugOpen = true), oobeRequired = false)
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub, AppKey.UiDebug), fromSettings)
        assertEquals(buildAppBackStack(settings, oobeRequired = false), fromSettings.dropLast(1))

        val fromWorkspace = buildAppBackStack(settings.copy(settingsOpen = false, uiDebugOpen = true), oobeRequired = false)
        assertEquals(listOf(AppKey.Workspace, AppKey.UiDebug), fromWorkspace)
    }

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

    @Test
    fun piPluginsOpensUnderSettingsHub() {
        val withPlugins = WorkspaceUiState(
            settingsOpen = true,
            oobeOpen = false,
            piPlugins = PiPluginsState(),
        )
        assertEquals(
            listOf(AppKey.Workspace, SettingsKey.Hub, SettingsKey.PiPlugins),
            buildAppBackStack(withPlugins, oobeRequired = false),
        )
    }
}
