package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.ApiProtocol
import com.zhizhu.zhicode.compose.model.EffortLevel
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsDraftActiveModelTest {

    @Test
    fun switchingProviderWhileSettingsOpenSyncsSettingsDraftSummary() {
        val opened = WorkspaceUiState(
            profileName = "Kilo",
            modelProfileId = "kilo-free",
            modelLabel = "kilo-auto/free",
        )
        val settingsOpenState = opened.copy(settingsDraft = SettingsDraft.from(opened))
        val target = ApiProfile(
            id = "p2",
            name = "WorkBuddy",
            protocol = ApiProtocol.WORKBUDDY,
            baseUrl = "https://copilot.tencent.com",
            apiKey = "",
            model = "hy4flash-free",
        )

        val updated = WorkspaceViewModel.applyResolvedActiveModel(
            state = settingsOpenState,
            profile = target,
            selectedModelId = target.model,
            selectedEffort = EffortLevel.HIGH,
            keepProfileScope = true,
            apiKeyConfigured = true,
        )

        assertEquals("WorkBuddy", updated.settingsDraft?.profileName)
        assertEquals("hy4flash-free", updated.settingsDraft?.modelLabel)
    }

    @Test
    fun clearingActiveProviderSyncsFallbackLabelsToSettingsDraft() {
        val opened = WorkspaceUiState(
            profileName = "Kilo",
            modelProfileId = "kilo-free",
            modelLabel = "kilo-auto/free",
        )
        val settingsOpenState = opened.copy(settingsDraft = SettingsDraft.from(opened))

        val updated = WorkspaceViewModel.applyResolvedActiveModel(
            state = settingsOpenState,
            profile = null,
            keepProfileScope = false,
            apiKeyConfigured = false,
        )

        assertEquals("未配置", updated.settingsDraft?.profileName)
        assertEquals("未设置", updated.settingsDraft?.modelLabel)
    }

    @Test
    fun applyToKeepsCurrentProviderAndModelWhenStaleDraftSavesOtherSetting() {
        val freshState = WorkspaceUiState(
            profileName = "WorkBuddy",
            modelProfileId = "p2",
            modelLabel = "hy4flash-free",
        )
        val staleDraft = SettingsDraft.from(
            WorkspaceUiState(profileName = "Kilo", modelLabel = "kilo-auto/free"),
        ).copy(webSearchEnabled = true)

        val applied = staleDraft.applyTo(freshState, keepDraft = true)

        assertEquals("WorkBuddy", applied.settingsDraft?.profileName)
        assertEquals("hy4flash-free", applied.settingsDraft?.modelLabel)
    }
}
