package com.zhizhu.zhicode.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentActivityProgressTest {
    @Test fun parallelToolsAndConfirmationsKeepTheirOwnState() {
        val progress = AgentActivityProgress()
        progress.startTool("1", "读取文件")
        progress.startTool("2", "运行命令")
        progress.waitFor("permission")
        progress.waitFor("question")
        progress.finishTool("1", failed = false)
        progress.resumeFrom("permission")
        assertEquals(AgentActivityStage.WAITING, progress.snapshot().stage)

        progress.resumeFrom("question")
        assertEquals(AgentActivityStage.TOOL, progress.snapshot().stage)
        assertEquals("运行命令", progress.snapshot().detail)
        progress.finishTool("2", failed = true)
        assertEquals(AgentActivityStage.THINKING, progress.snapshot().stage)
        assertEquals("工具失败：运行命令", progress.snapshot().detail)
    }

    @Test fun stopTakesPrecedenceOverLateToolAndModelEvents() {
        val progress = AgentActivityProgress()
        progress.stopping()
        progress.startTool("1", "运行命令")
        progress.waitFor("permission")
        progress.answering()
        assertEquals(AgentActivityStage.STOPPING, progress.snapshot().stage)
    }

    @Test fun thinkingPrivacyAndRedactedBlocks() {
        val progress = AgentActivityProgress()
        progress.thinking(1)
        assertFalse(progress.appendThinking(1, " "))
        assertTrue(progress.appendThinking(1, "第一行\n"))
        assertFalse(progress.appendThinking(1, "第二行"))
        assertNull(progress.snapshot().preview)
        assertEquals("第一行 第二行", progress.snapshot(includePreview = true).preview)
        progress.endThinking(1, redacted = true)
        assertNull(progress.snapshot(includePreview = true).preview)
        assertFalse(progress.appendThinking(1, "迟到片段"))
        assertNull(progress.snapshot(includePreview = true).preview)

        progress.thinking(2)
        progress.appendThinking(2, "甲".repeat(500) + "尾部")
        val preview = checkNotNull(progress.snapshot(includePreview = true).preview)
        assertTrue(preview.endsWith("尾部"))
        assertTrue(preview.length <= 140)
        progress.answering()
        assertNull(progress.snapshot(includePreview = true).preview)
    }

    @Test fun lateOrUnknownToolResultDoesNotReplaceLastCompletedStep() {
        val progress = AgentActivityProgress()
        progress.startTool("1", "读取文件")
        progress.finishTool("1", failed = false)
        progress.finishTool("unknown", failed = true)
        assertEquals("已完成：读取文件", progress.snapshot().detail)
        assertFalse(progress.snapshot().stage == AgentActivityStage.TOOL)
    }

    @Test fun colorOsLifecycleSharesOnlyPublicTaskInformation() {
        val update = AgentActivityUpdate(
            "run-1", "/private/chat/id", 0, true,
            AgentActivityStatus(AgentActivityStage.THINKING, null, null, "private thinking"),
        )
        val config = ColorOsActivityConfig("Example.StressText", "service", "launcher")
        val link = "zhicode://agent-activity/run-1"
        for (action in 0..2) {
            val payload = colorOsPayload(config, update, action, link)
            assertEquals(action, payload.getJSONObject("intentAction").getInt("actionStatus"))
            val entity = payload.getJSONObject("intentEntity")
            assertEquals("run-1", entity.getString("entityId"))
            assertEquals("TASK", entity.getString("entityName"))
            assertEquals(link, entity.getJSONObject("primary").getString("clickAction"))
            assertFalse(payload.toString().contains("private"))
        }
    }
}
