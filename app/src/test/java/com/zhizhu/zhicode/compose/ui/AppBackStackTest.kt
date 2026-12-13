package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.ChoiceIntent
import com.zhizhu.zhicode.compose.model.ChoicePickerState
import com.zhizhu.zhicode.compose.model.PermissionRequest
import com.zhizhu.zhicode.compose.model.PiMarketState
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.WorkspaceTab
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.model.revealAgentConversation
import com.zhizhu.zhicode.compose.runtime.OobeStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBackStackTest {
    @Test
    fun subagentSettingsOpensUnderTheHubAndReturnsToIt() {
        val settings = WorkspaceUiState(settingsOpen = true, oobeOpen = false)
        val stack = buildAppBackStack(settings.copy(subagentSettingsOpen = true), oobeRequired = false).toMutableList()
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub, SettingsKey.Subagents), stack)
        reconcileBackStack(stack, buildAppBackStack(settings, oobeRequired = false))
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub), stack)
    }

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
    fun innerOobeStepsHandleBackWithoutReturningToSettings() {
        val reopened = WorkspaceUiState(settingsOpen = true, oobeOpen = true)
        val runtime = reopened.copy(oobeStep = OobeStep.RUNTIME)
        val top = buildAppBackStack(runtime, oobeRequired = false).last()

        assertTrue(handlesOobeStepBack(runtime, top))
        assertTrue(handlesOobeStepBack(runtime.copy(runtimeInstalling = true), top))
        assertTrue(handlesOobeStepBack(runtime.copy(oobeStep = OobeStep.APPEARANCE), top))
        assertTrue(handlesOobeStepBack(runtime.copy(oobeStep = OobeStep.MODEL), top))
        assertFalse(handlesOobeStepBack(reopened, top))
        assertFalse(handlesOobeStepBack(runtime.copy(oobeOpen = false), top))
        assertFalse(handlesOobeStepBack(runtime, SettingsKey.Api))
        val apiConfig = ApiConfigState(profiles = emptyList(), activeId = "")
        assertFalse(handlesOobeStepBack(runtime.copy(apiConfig = apiConfig), top))
    }

    @Test
    fun reopenedOobeBackPopsBeforeTheViewModelClosesThePage() {
        val reopened = WorkspaceUiState(settingsOpen = true, oobeOpen = true)
        val destination = buildAppBackStack(reopened.copy(oobeOpen = false), oobeRequired = false)
        val stack = buildAppBackStack(reopened, oobeRequired = false).toMutableList()
        var dismissals = 0

        repeat(2) {
            commitReopenedOobeBack(stack) {
                assertEquals(destination, stack)
                dismissals++
            }
        }

        reconcileBackStack(stack, destination)
        assertEquals(destination, stack)
        assertEquals(1, dismissals)
    }

    @Test
    fun landscapeSettingsWaitsForTheLeavingOobeEntry() {
        val settings = WorkspaceUiState(settingsOpen = true, oobeOpen = false)
        assertFalse(shouldAnchorLandscapeSettings(settings.copy(oobeOpen = true), splitSettings = true, oobeEntryVisible = false))
        assertFalse(shouldAnchorLandscapeSettings(settings, splitSettings = true, oobeEntryVisible = true))
        assertTrue(shouldAnchorLandscapeSettings(settings, splitSettings = true, oobeEntryVisible = false))
        assertFalse(shouldAnchorLandscapeSettings(settings, splitSettings = false, oobeEntryVisible = false))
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

    @Test
    fun piMarketStacksAbovePluginsSoItIsNotMasked() {
        val withPlugins = WorkspaceUiState(
            settingsOpen = true,
            oobeOpen = false,
            piPlugins = PiPluginsState(),
        )
        val withMarket = withPlugins.copy(piMarket = PiMarketState())
        assertEquals(
            listOf(AppKey.Workspace, SettingsKey.Hub, SettingsKey.PiMarket),
            buildAppBackStack(withMarket, oobeRequired = false),
        )
        // 关掉市场要能回到插件页，而不是一起退出设置。
        val stack = buildAppBackStack(withMarket, oobeRequired = false).toMutableList()
        reconcileBackStack(stack, buildAppBackStack(withPlugins, oobeRequired = false))
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub, SettingsKey.PiPlugins), stack)
    }

    @Test
    fun agentActivityOpensTheChatBehindSubpagesAndKeepsPendingInputs() {
        val question = ChoicePickerState(title = "继续吗？", intent = ChoiceIntent.QUESTION, options = emptyList())
        val permission = PermissionRequest("permission", "工具", "", "")
        val settings = WorkspaceUiState(
            tab = WorkspaceTab.TERMINAL,
            settingsOpen = true,
            composerText = "正在写的草稿",
            composerBusy = true,
            choicePicker = question,
            permissionRequest = permission,
        )
        val pages = listOf(
            settings.copy(themePageOpen = true),
            settings.copy(piPlugins = PiPluginsState()),
            settings.copy(aboutOpen = true, licensesOpen = true),
            settings.copy(uiDebugOpen = true),
        )

        for (page in pages) {
            val conversation = page.revealAgentConversation()
            assertEquals(listOf(AppKey.Workspace), buildAppBackStack(conversation, oobeRequired = false))
            assertEquals(WorkspaceTab.CHAT, conversation.tab)
            assertEquals(settings.composerText, conversation.composerText)
            assertEquals(settings.composerBusy, conversation.composerBusy)
            assertEquals(question, conversation.choicePicker)
            assertEquals(permission, conversation.permissionRequest)
        }
    }

    @Test
    fun subagentSessionSitsOnTheChatAndClosesWithIt() {
        val chat = WorkspaceUiState(oobeOpen = false, subagentOpenRun = "pi_1")
        assertEquals(listOf(AppKey.Workspace, AppKey.SubagentSession), buildAppBackStack(chat, oobeRequired = false))
        val conversation = chat.revealAgentConversation()
        assertEquals(listOf(AppKey.Workspace), buildAppBackStack(conversation, oobeRequired = false))
        assertNull(conversation.subagentOpenRun)
    }
}
