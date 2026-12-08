package com.zhizhu.zhicode.compose.data

import com.zhizhu.zhicode.compose.engine.ToolText
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.ui.core.formatTurnMetrics
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiSessionAndToolTextTest {
    @Test
    fun `restores each turn footer and leaves old timing intact`() {
        val rows = listOf(
            """{"type":"message","seq":1,"role":"assistant","content":[{"type":"text","text":"历史回复"}]}""",
            """{"type":"turn_elapsed","seq":2,"payload":{"elapsed_ms":1000}}""",
            """{"type":"message","seq":3,"role":"user","content":[{"type":"text","text":"继续"}]}""",
            """{"type":"message","seq":4,"role":"assistant","content":[{"type":"text","text":"新回复"}]}""",
            """{"type":"turn_elapsed","seq":5,"payload":{"elapsed_ms":2000,"input_tokens":1200,"output_tokens":50}}""",
            """{"type":"message","seq":6,"role":"user","content":[{"type":"text","text":"再试一次"}]}""",
            """{"type":"turn_elapsed","seq":7,"payload":{"elapsed_ms":3000,"input_tokens":2000}}""",
        ).map(::JSONObject)

        val footers = SessionReader.transcriptOf("session", rows)
            .filter { it.kind == ChatKind.ASSISTANT }
            .map(::formatTurnMetrics)

        assertEquals(listOf("1.0s", "2.0s · 平均 25.0 tok/s · 1,250 tokens"), footers)
    }

    @Test
    fun `restores confirmed changes and drops predictions from finished tools`() {
        val use = JSONObject(
            """{"type":"message","role":"assistant","content":[
                {"type":"tool_use","id":"failed","name":"edit","input":{"oldText":"before","newText":"after"}},
                {"type":"tool_use","id":"inline","name":"edit","input":{"oldText":"before","newText":"after","path":"README.md"}}
            ]}""",
        ).put("seq", 1)
        val result = JSONObject(
            """{"type":"message","role":"user","content":[
                {"type":"tool_result","tool_use_id":"failed","content":"Match failed","is_error":true},
                {"type":"tool_result","tool_use_id":"inline","content":"+1 first\n+2 second"}
            ]}""",
        ).put("seq", 2)

        val tools = SessionReader.transcriptOf("session", listOf(use, result)).single().allTools()
        assertEquals(0, tools[0].additions)
        assertEquals(0, tools[0].deletions)
        assertTrue(tools[0].failed)
        assertEquals(2, tools[1].additions)
        assertEquals(0, tools[1].deletions)
        assertFalse(tools[1].failed)
    }

    @Test
    fun `ToolText handles pi lowercase tools find path oldText newText and numbered diff`() {
        assertEquals("查找文件", ToolText.userFacingName("find"))
        assertEquals(ToolKind.SEARCH, ToolText.kindOf("find"))
        assertEquals(ToolKind.READ, ToolText.kindOf("read"))
        assertEquals(ToolKind.EDIT, ToolText.kindOf("edit"))
        assertEquals(ToolKind.COMMAND, ToolText.kindOf("bash"))

        val readInput = JSONObject().put("path", "src/Main.kt")
        assertEquals("src/Main.kt", ToolText.activityHint("read", readInput))

        val editInput = JSONObject()
            .put("path", "src/Main.kt")
            .put("oldText", "a\nb")
            .put("newText", "c\nd\ne")
        assertEquals(3 to 2, ToolText.delta("edit", editInput))
        assertTrue(ToolText.isFileDiff("edit", "-12 a\n+12 b"))
    }

    @Test
    fun `SessionReader restores ordered blocks and backfills post-result tool_diff`() {
        val longThinking = "思".repeat(3000)
        val rows = listOf(
            JSONObject()
                .put("seq", 1L)
                .put("type", "message")
                .put("role", "assistant")
                .put(
                    "content",
                    JSONArray()
                        .put(JSONObject().put("type", "thinking").put("thinking", longThinking).put("elapsed_ms", 850L))
                        .put(JSONObject().put("type", "text").put("text", "准备修改"))
                        .put(
                            JSONObject()
                                .put("type", "tool_use")
                                .put("id", "call-1")
                                .put("name", "edit")
                                .put("input", JSONObject().put("path", "app/Foo.kt")),
                        )
                        .put(JSONObject().put("type", "thinking").put("thinking", "").put("redacted", true).put("elapsed_ms", 200L)),
                ),
            // 故意让 tool_result 先于 tool_diff（覆盖旧版本落盘顺序）
            JSONObject()
                .put("seq", 2L)
                .put("type", "message")
                .put("role", "user")
                .put(
                    "content",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "tool_result")
                            .put("tool_use_id", "call-1")
                            .put("content", "Successfully replaced")
                            .put("is_error", false)
                            .put("exit_code", 0)
                            .put("duration_ms", 310L),
                    ),
                ),
            JSONObject()
                .put("seq", 3L)
                .put("type", "tool_diff")
                .put(
                    "payload",
                    JSONObject()
                        .put("tool_use_id", "call-1")
                        .put("additions", 2)
                        .put("deletions", 1)
                        .put("diff", "-10 old\n+10 new\n+11 extra"),
                ),
            JSONObject()
                .put("seq", 4L)
                .put("type", "context_compaction")
                .put("payload", JSONObject().put("automatic", true).put("kept_messages", 6)),
        )

        val items = SessionReader.transcriptOf("sess-1", rows)
        assertEquals(2, items.size)

        val assistant = items[0]
        assertEquals(ChatKind.ASSISTANT, assistant.kind)
        assertEquals(4, assistant.blocks.size)

        val think0 = assistant.blocks[0] as ChatBlock.Thinking
        assertEquals(3000, think0.text.length)
        assertEquals(850L, think0.elapsedMs)

        val text1 = assistant.blocks[1] as ChatBlock.Text
        assertEquals("准备修改", text1.text)

        val toolBlock = assistant.blocks[2] as ChatBlock.Tool
        assertTrue(toolBlock.activity.completed)
        assertEquals(310L, toolBlock.activity.elapsedMs)
        assertEquals(2, toolBlock.activity.additions)
        assertEquals(1, toolBlock.activity.deletions)
        assertTrue(toolBlock.activity.diff.contains("+10 new"))
        assertTrue(assistant.editedFiles.contains("app/Foo.kt"))

        val redactedThink = assistant.blocks[3] as ChatBlock.Thinking
        assertTrue(redactedThink.redacted)

        val compaction = items[1]
        assertEquals(ChatKind.INFO, compaction.kind)
        assertTrue(compaction.body.contains("自动压缩"))
        assertTrue(compaction.body.contains("6"))
    }
}
