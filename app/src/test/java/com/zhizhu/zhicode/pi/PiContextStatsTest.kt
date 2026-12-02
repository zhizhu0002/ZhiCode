package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.AppSettings
import com.zhizhu.zhicode.compose.model.ContextCompositionTenths
import com.zhizhu.zhicode.compose.model.ContextStats
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.model.formatContextRatePercent
import com.zhizhu.zhicode.compose.model.formatContextTokensPerSec
import com.zhizhu.zhicode.compose.model.formatContextTtft
import com.zhizhu.zhicode.compose.model.formatTenthsPercent
import com.zhizhu.zhicode.compose.ui.core.buildContextDetailsSummaryText
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PiContextStatsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `格式化函数与空状态处理符合预期`() {
        val empty = ContextStats()
        assertFalse(empty.hasComposition)
        assertNull(empty.compositionTenths())
        assertEquals("暂无", formatContextRatePercent(empty.cacheHitRate))
        assertEquals("暂无", formatContextTokensPerSec(empty.avgTokensPerSec))
        assertEquals("暂无", formatContextTtft(empty.avgTtftMs))

        assertEquals("0%", formatContextRatePercent(0f))
        assertEquals("0.1%", formatContextRatePercent(0.0001f))
        assertEquals("78.4%", formatContextRatePercent(0.784f))
        assertEquals("100%", formatContextRatePercent(1f))

        assertEquals("42.6 tok/s", formatContextTokensPerSec(42.64))
        assertEquals("暂无", formatContextTokensPerSec(0.0))

        assertEquals("420ms", formatContextTtft(420L))
        assertEquals("1.2s", formatContextTtft(1_200L))
        assertEquals("1m 5s", formatContextTtft(65_000L))
    }

    @Test
    fun `构成比例千分比归一化之和恒为 1000 且非零项不低于 0_1`() {
        val equal = ContextStats(thinkingTokens = 1, textTokens = 1, toolTokens = 1).compositionTenths()
        assertEquals(ContextCompositionTenths(334, 333, 333), equal)

        val tiny = ContextStats(thinkingTokens = 1, textTokens = 1_000_000, toolTokens = 1).compositionTenths()
        assertNotNull(tiny)
        assertEquals(1, tiny!!.thinking)
        assertEquals(998, tiny.text)
        assertEquals(1, tiny.tool)
        assertEquals(1000, tiny.thinking + tiny.text + tiny.tool)

        val single = ContextStats(thinkingTokens = 0, textTokens = 500, toolTokens = 0).compositionTenths()
        assertEquals(ContextCompositionTenths(0, 1000, 0), single)
        assertEquals("0%", formatTenthsPercent(single!!.thinking))
        assertEquals("100%", formatTenthsPercent(single.text))
    }

    @Test
    fun `累加器正确测算流式首字延迟 缓存命中 与 平均生成速率`() {
        var now = 1_000L
        val acc = PiContextStatsAccumulator { now }

        acc.onMessageEnd(
            JSONObject()
                .put("role", "user")
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "12345678"))),
        )

        acc.onTurnStart()
        now += 350L
        val capturedFirst = acc.onMessageUpdate(
            JSONObject()
                .put("assistantMessageEvent", JSONObject().put("type", "thinking_delta").put("delta", "abcd"))
                .put(
                    "message",
                    JSONObject().put("role", "assistant").put(
                        "content",
                        JSONArray().put(JSONObject().put("type", "thinking").put("thinking", "abcdefgh")),
                    ),
                ),
        )
        assertTrue(capturedFirst)
        assertEquals(350L, acc.snapshot().avgTtftMs)

        now += 150L
        val capturedSecond = acc.onMessageUpdate(
            JSONObject().put("assistantMessageEvent", JSONObject().put("type", "text_delta").put("delta", "xy")),
        )
        assertFalse(capturedSecond)

        val ttft1 = acc.onMessageEnd(
            JSONObject()
                .put("role", "assistant")
                .put("stopReason", "toolUse")
                .put("durationMs", 2_000L)
                .put(
                    "usage",
                    JSONObject()
                        .put("input", 100L)
                        .put("cacheRead", 800L)
                        .put("cacheWrite", 100L)
                        .put("output", 100L),
                )
                .put(
                    "content",
                    JSONArray()
                        .put(JSONObject().put("type", "thinking").put("thinking", "12345678"))
                        .put(JSONObject().put("type", "text").put("text", "1234"))
                        .put(JSONObject().put("type", "toolCall").put("name", "bash").put("arguments", JSONObject().put("cmd", "ls"))),
                ),
        )
        assertEquals(350L, ttft1)

        // 工具结果
        acc.onMessageEnd(
            JSONObject()
                .put("role", "toolResult")
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "output-line"))),
        )

        // 发生重试然后开始第二轮（toolcall_start 作为首个内容信号）
        acc.onTurnStart()
        now += 9_999L
        acc.onAutoRetryStart()
        now += 100L
        acc.onTurnStart()
        now += 150L
        assertTrue(
            acc.onMessageUpdate(
                JSONObject().put("assistantMessageEvent", JSONObject().put("type", "toolcall_start")),
            ),
        )
        assertEquals(250L, acc.snapshot().avgTtftMs)
        val ttft2 = acc.onMessageEnd(
            JSONObject()
                .put("role", "assistant")
                .put("stopReason", "stop")
                .put("durationMs", 3_000L)
                .put(
                    "usage",
                    JSONObject()
                        .put("input", 200L)
                        .put("cacheRead", 800L)
                        .put("cacheWrite", 0L)
                        .put("output", 150L),
                )
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "done"))),
        )
        assertEquals(150L, ttft2)

        val stats = acc.snapshot()
        // 累计缓存命中率: (800 + 800) / (1000 + 1000) = 0.8
        assertEquals(0.8f, stats.cacheHitRate!!, 0.0001f)
        // 累计平均生成速度: (100 + 150) / ((2000 + 3000) / 1000.0) = 50.0 tok/s
        assertEquals(50.0, stats.avgTokensPerSec!!, 0.0001)
        // 平均 TTFT: (350 + 150) / 2 = 250 ms
        assertEquals(250L, stats.avgTtftMs)
        assertTrue(stats.thinkingTokens > 0)
        assertTrue(stats.textTokens > 0)
        assertTrue(stats.toolTokens > 0)
    }

    @Test
    fun `中止与错误回复不计入速度缓存与首字延迟`() {
        var now = 100L
        val acc = PiContextStatsAccumulator { now }
        acc.onTurnStart()
        now += 200L
        acc.onMessageUpdate(
            JSONObject().put("assistantMessageEvent", JSONObject().put("type", "text_delta").put("delta", "half")),
        )
        // 流式进行中实时反映待定 TTFT，中止结束后回退
        assertEquals(200L, acc.snapshot().avgTtftMs)
        val recordedAborted = acc.onMessageEnd(
            JSONObject()
                .put("role", "assistant")
                .put("stopReason", "aborted")
                .put("durationMs", 500L)
                .put("usage", JSONObject().put("input", 100L).put("cacheRead", 100L).put("output", 50L))
                .put("content", JSONArray()),
        )
        assertNull(recordedAborted)
        val stats = acc.snapshot()
        assertNull(stats.cacheHitRate)
        assertNull(stats.avgTokensPerSec)
        assertNull(stats.avgTtftMs)
        assertFalse(stats.hasComposition)
    }

    @Test
    fun `从 JSONL 读取会话统计保留压缩前历史速率缓存并仅按有效上下文计算构成`() {
        val file = tempFolder.newFile("stats-session.jsonl")
        file.writeText(
            listOf(
                """{"type":"session","version":3,"id":"s1"}""",
                // 已被压缩且未在 firstKeptEntryId 内的大段工具历史（仍贡献历史速率/缓存）
                """{"type":"message","id":"m1","parentId":null,"message":{"role":"assistant","stopReason":"toolUse","durationMs":1000,"usage":{"input":500,"cacheRead":500,"cacheWrite":0,"output":40},"content":[{"type":"toolCall","id":"t1","name":"bash","arguments":{"command":"very long command output omitted"}}]}}""",
                """{"type":"message","id":"m2","parentId":"m1","message":{"role":"toolResult","content":[{"type":"text","text":"huge compacted tool result string that should be excluded from composition"}]}}""",
                // 压缩保留起点 m3（纯思维链）
                """{"type":"message","id":"m3","parentId":"m2","message":{"role":"assistant","stopReason":"stop","durationMs":2000,"usage":{"input":100,"cacheRead":900,"cacheWrite":0,"output":80},"content":[{"type":"thinking","thinking":"123456789012"}]}}""",
                // 压缩摘要（4 字符 -> 1 token 正文）
                """{"type":"compaction","id":"c1","parentId":"m3","summary":"1234","firstKeptEntryId":"m3","tokensBefore":5000}""",
                // 被分支放弃的兄弟分支，不应计入
                """{"type":"message","id":"m_alt","parentId":"c1","message":{"role":"assistant","stopReason":"stop","durationMs":9000,"usage":{"input":9999,"cacheRead":0,"output":9},"content":[{"type":"text","text":"abandoned"}]}}""",
                // 活动路径最新用户正文（4 字符 -> 1 token 正文）
                """{"type":"message","id":"m4","parentId":"c1","message":{"role":"user","content":[{"type":"text","text":"abcd"}]}}""",
            ).joinToString("\n"),
        )

        val history = PiRpcBackend.readSessionHistory(file).withTtft(sumMs = 600L, count = 2)
        val stats = history.contextStats
        // 缓存命中率：(500 + 900) / (1000 + 1000) = 0.7
        assertEquals(0.7f, stats.cacheHitRate!!, 0.0001f)
        // 平均速度：(40 + 80) / ((1000 + 2000) / 1000.0) = 40.0 tok/s
        assertEquals(40.0, stats.avgTokensPerSec!!, 0.0001)
        // 平均 TTFT: 600 / 2 = 300ms
        assertEquals(300L, stats.avgTtftMs)
        // 有效构成仅包含 c1 摘要 (4 chars -> 1 token) + m3 保留的 thinking (12 chars -> 3 tokens) + m4 user (4 chars -> 1 token)
        // 工具消息 m1/m2 在 firstKeptEntryId 之前被压缩移除，故 toolTokens = 0
        assertEquals(3, stats.thinkingTokens)
        assertEquals(2, stats.textTokens)
        assertEquals(0, stats.toolTokens)
    }

    @Test
    fun `上下文详情摘要文本完整展示缓存 速率 与 首字延迟`() {
        val populated = WorkspaceUiState(
            profileName = "DeepSeek",
            modelLabel = "deepseek-reasoner",
            contextStats = ContextStats(
                cacheHitRate = 0.784f,
                avgTokensPerSec = 42.6,
                avgTtftMs = 420L,
                thinkingTokens = 200,
                textTokens = 600,
                toolTokens = 200,
            ),
            settings = AppSettings(autoCompact = true, autoCompactPercent = 60),
        )
        val summary = buildContextDetailsSummaryText(populated, used = 12_345, remaining = 187_655, window = 200_000)
        assertTrue(summary.contains("缓存命中率：78.4%"))
        assertTrue(summary.contains("平均速率：42.6 tok/s"))
        assertTrue(summary.contains("平均首字延迟：420ms"))
        assertFalse(summary.contains("内容构成：暂无"))

        val empty = WorkspaceUiState(profileName = "DeepSeek", modelLabel = "deepseek-chat")
        val emptySummary = buildContextDetailsSummaryText(empty, used = 0, remaining = 200_000, window = 200_000)
        assertTrue(emptySummary.contains("内容构成：暂无"))
        assertTrue(emptySummary.contains("缓存命中率：暂无"))
        assertTrue(emptySummary.contains("平均速率：暂无"))
        assertTrue(emptySummary.contains("平均首字延迟：暂无"))
    }
}
