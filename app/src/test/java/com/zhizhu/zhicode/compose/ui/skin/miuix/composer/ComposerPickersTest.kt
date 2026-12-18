package com.zhizhu.zhicode.compose.ui.skin.miuix.composer

import com.zhizhu.zhicode.compose.model.EffortLevel
import com.zhizhu.zhicode.pi.PiModelConfig
import com.zhizhu.zhicode.pi.PiThinkingLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerPickersTest {

    @Test
    fun modelPickerSummary_showsSingleThinkingTierInsteadOfNonReasoning() {
        val singleHigh = PiModelConfig(
            id = "custom-high",
            reasoning = true,
            supportsImage = true,
            contextWindow = 128_000,
            thinkingLevelMap = mapOf(PiThinkingLevel.HIGH to "high"),
        )
        assertEquals("128K · 视觉 · high", modelPickerSummary(singleHigh, current = false, currentEffort = EffortLevel.LOW))
        assertEquals("128K · 视觉 · high", modelPickerSummary(singleHigh, current = true, currentEffort = EffortLevel.LOW))

        val nonReasoning = PiModelConfig(
            id = "gpt-4o",
            reasoning = false,
            supportsImage = true,
            contextWindow = 128_000,
        )
        assertEquals("128K · 视觉 · 非推理", modelPickerSummary(nonReasoning, current = false, currentEffort = EffortLevel.HIGH))

        val singleOff = PiModelConfig(
            id = "off-only",
            reasoning = true,
            supportsImage = false,
            contextWindow = 64_000,
            thinkingLevelMap = mapOf(PiThinkingLevel.OFF to "none"),
        )
        assertEquals("64K · 非推理", modelPickerSummary(singleOff, current = false, currentEffort = EffortLevel.HIGH))

        val multiTier = PiModelConfig(
            id = "multi",
            reasoning = true,
            supportsImage = false,
            contextWindow = 200_000,
            thinkingLevelMap = mapOf(
                PiThinkingLevel.LOW to "low",
                PiThinkingLevel.HIGH to "high",
            ),
        )
        assertEquals("200K · low/high", modelPickerSummary(multiTier, current = false, currentEffort = EffortLevel.MEDIUM))
        assertEquals("200K · high", modelPickerSummary(multiTier, current = true, currentEffort = EffortLevel.MEDIUM))
    }
}
