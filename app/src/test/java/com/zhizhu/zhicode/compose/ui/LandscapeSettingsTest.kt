package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.ApiProfileDraft
import com.zhizhu.zhicode.compose.model.MemoryEditor
import com.zhizhu.zhicode.compose.model.MemoryScope
import com.zhizhu.zhicode.compose.model.MemoryState
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.ui.settings.canSwitchSettingsCategory
import com.zhizhu.zhicode.compose.ui.settings.settingsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandscapeSettingsTest {
    private val hub = WorkspaceUiState(settingsOpen = true, oobeOpen = false)
    private val providers = ApiConfigState(profiles = emptyList(), activeId = "")

    @Test
    fun categorySwitchingRequiresTheVisibleTopLevelRoute() {
        // 主页是合法分类，从它出发才能切到别的分类。
        assertTrue(canSwitchSettingsCategory(hub, SettingsKey.Hub))
        val api = hub.copy(apiConfig = providers)
        assertTrue(canSwitchSettingsCategory(api, SettingsKey.Api))
        assertFalse(canSwitchSettingsCategory(api, SettingsKey.Hub))
        val prompts = api.copy(promptsOpen = true)
        assertFalse(canSwitchSettingsCategory(prompts, SettingsKey.Prompts))
        assertEquals(listOf(AppKey.Workspace, SettingsKey.Hub, SettingsKey.Api, SettingsKey.Prompts),
            buildAppBackStack(prompts, oobeRequired = false))
    }

    @Test
    fun activeEditorsAndStandaloneNavigationCannotBeReplaced() {
        val editor = MemoryEditor(MemoryScope.PROJECT, "AGENTS.md", "changed", true, "previous")
        assertFalse(canSwitchSettingsCategory(hub.copy(memory = MemoryState(emptyList(), editing = editor)), SettingsKey.Memory))
        assertFalse(canSwitchSettingsCategory(hub.copy(apiConfig = providers.copy(form = ApiProfileDraft(id = null))), SettingsKey.Api))
        assertFalse(canSwitchSettingsCategory(hub.copy(apiConfig = providers.copy(standalone = true)), SettingsKey.Api))
        assertFalse(canSwitchSettingsCategory(hub.copy(apiConfig = providers.copy(loading = true)), SettingsKey.Api))
        assertFalse(canSwitchSettingsCategory(hub.copy(inFlight = setOf("saving")), SettingsKey.Hub))
        assertFalse(canSwitchSettingsCategory(hub.copy(oobeOpen = true, apiConfig = providers), SettingsKey.Api))
        assertFalse(canSwitchSettingsCategory(hub.copy(settingsOpen = false, apiConfig = providers), SettingsKey.Api))
    }

    @Test
    fun aboutChildrenKeepTheirCategoryAndBackDestination() {
        val about = hub.copy(aboutOpen = true)
        val licenses = about.copy(licensesOpen = true)
        assertEquals(AppKey.About, settingsCategory(AppKey.Licenses))
        assertNull(settingsCategory(AppKey.Oobe))
        assertTrue(canSwitchSettingsCategory(about, AppKey.About))
        assertFalse(canSwitchSettingsCategory(licenses, AppKey.Licenses))
        assertEquals(buildAppBackStack(about, false), buildAppBackStack(licenses, false).dropLast(1))
    }
}
