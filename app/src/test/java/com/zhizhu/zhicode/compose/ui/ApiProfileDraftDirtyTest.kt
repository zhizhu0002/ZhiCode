package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.ApiProfileDraft
import com.zhizhu.zhicode.compose.model.ApiProtocol
import com.zhizhu.zhicode.pi.PiCatalogAndPresets
import com.zhizhu.zhicode.pi.PiModelConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiProfileDraftDirtyTest {

    @Test
    fun apiProfileDraftDetectsEditsAcrossFieldsAndModels() {
        val profile = ApiProfile(
            id = "p1",
            name = "DeepSeek",
            protocol = ApiProtocol.OPENAI_CHAT,
            baseUrl = "https://api.deepseek.com",
            apiKey = "secret",
            model = "deepseek-chat",
            models = listOf(PiModelConfig(id = "deepseek-chat", name = "DeepSeek Chat")),
        )
        val editing = ApiProfileDraft.from(profile)
        assertFalse(editing.dirty)
        assertTrue(editing.copy(name = "DeepSeek Edited").dirty)
        assertTrue(editing.copy(baseUrl = "https://example.com").dirty)
        assertTrue(editing.copy(apiKey = "new-key").dirty)
        assertTrue(editing.copy(protocol = ApiProtocol.ANTHROPIC).dirty)
        assertTrue(
            editing.copy(
                models = editing.models + PiModelConfig(id = "deepseek-reasoner", name = "Reasoner"),
            ).dirty,
        )

        val preset = PiCatalogAndPresets.presets.first()
        val fromPreset = ApiProfileDraft.fromPreset(preset)
        assertFalse(fromPreset.dirty)
        assertTrue(fromPreset.copy(apiKey = "sk-123").dirty)
    }
}
