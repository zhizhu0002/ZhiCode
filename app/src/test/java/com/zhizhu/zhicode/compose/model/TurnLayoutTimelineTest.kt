package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnLayoutTimelineTest {

    @Test
    fun `timeline preserves chronological ChatBlock order and merges cross-step read tools`() {
        val step1 = ChatItem(
            id = "a1",
            kind = ChatKind.ASSISTANT,
            blocks = listOf(
                ChatBlock.Thinking(id = "t1", text = "分析问题", elapsedMs = 420L),
                ChatBlock.Text(id = "x1", text = "先读配置文件。"),
                ChatBlock.Tool(
                    id = "tool-read-1",
                    activity = ToolActivity(id = "tool-read-1", toolName = "read", displayName = "读取", hint = "a.kt", completed = true),
                ),
            ),
        )
        val step2 = ChatItem(
            id = "a2",
            kind = ChatKind.ASSISTANT,
            blocks = listOf(
                ChatBlock.Tool(
                    id = "tool-find-2",
                    activity = ToolActivity(id = "tool-find-2", toolName = "find", displayName = "查找", hint = "*.kt", completed = true),
                ),
                ChatBlock.Tool(
                    id = "tool-edit-3",
                    activity = ToolActivity(id = "tool-edit-3", toolName = "edit", displayName = "修改", summary = "a.kt", kind = ToolKind.EDIT, completed = true),
                ),
                ChatBlock.Text(id = "x2", text = "已更新。"),
            ),
        )

        val nodes = TurnLayout.timeline(listOf(step1, step2))
        assertEquals(5, nodes.size)
        assertTrue(nodes[0] is TurnLayout.TimelineNode.Thinking)
        assertTrue(nodes[1] is TurnLayout.TimelineNode.Text)
        assertTrue(nodes[2] is TurnLayout.TimelineNode.ToolGroup)
        val group = nodes[2] as TurnLayout.TimelineNode.ToolGroup
        assertEquals(listOf("tool-read-1", "tool-find-2"), group.tools.map { it.second.activity.id })
        assertTrue(nodes[3] is TurnLayout.TimelineNode.SingleTool)
        assertTrue(nodes[4] is TurnLayout.TimelineNode.Text)
    }

    @Test
    fun `timeline falls back cleanly for legacy assistant and tool group items`() {
        val assistant = ChatItem(
            id = "legacy-a",
            kind = ChatKind.ASSISTANT,
            thinking = "旧版思考",
            body = "旧版正文",
        )
        val tools = ChatItem(
            id = "legacy-g",
            kind = ChatKind.TOOL_GROUP,
            tools = listOf(
                ToolActivity(id = "lt-1", toolName = "Bash", displayName = "Bash", kind = ToolKind.COMMAND, completed = true),
            ),
        )
        val notice = ChatItem(id = "legacy-i", kind = ChatKind.INFO, body = "压缩完成")

        val nodes = TurnLayout.timeline(listOf(assistant, tools, notice))
        assertEquals(4, nodes.size)
        assertTrue(nodes[0] is TurnLayout.TimelineNode.Thinking)
        assertTrue(nodes[1] is TurnLayout.TimelineNode.Text)
        assertTrue(nodes[2] is TurnLayout.TimelineNode.SingleTool)
        assertTrue(nodes[3] is TurnLayout.TimelineNode.Notice)
    }
}
