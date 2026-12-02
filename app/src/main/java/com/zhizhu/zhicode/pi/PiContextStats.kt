package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.ContextStats
import org.json.JSONArray
import org.json.JSONObject

internal data class ContentCharCounts(
    val thinkingChars: Long = 0L,
    val textChars: Long = 0L,
    val toolChars: Long = 0L,
) {
    val totalChars: Long
        get() = thinkingChars + textChars + toolChars
}

internal data class PiSessionStatsSeed(
    val cacheReadTokens: Long = 0L,
    val totalInputWithCacheTokens: Long = 0L,
    val speedOutputTokens: Long = 0L,
    val speedDurationMs: Long = 0L,
    val activeThinkingChars: Long = 0L,
    val activeTextChars: Long = 0L,
    val activeToolChars: Long = 0L,
    val ttftSumMs: Long = 0L,
    val ttftCount: Int = 0,
) {
    fun toContextStats(): ContextStats = buildContextStats(
        cacheReadTokens = cacheReadTokens,
        totalInputWithCacheTokens = totalInputWithCacheTokens,
        speedOutputTokens = speedOutputTokens,
        speedDurationMs = speedDurationMs,
        ttftSumMs = ttftSumMs,
        ttftCount = ttftCount,
        thinkingChars = activeThinkingChars,
        textChars = activeTextChars,
        toolChars = activeToolChars,
    )
}

internal fun buildContextStats(
    cacheReadTokens: Long,
    totalInputWithCacheTokens: Long,
    speedOutputTokens: Long,
    speedDurationMs: Long,
    ttftSumMs: Long,
    ttftCount: Int,
    thinkingChars: Long,
    textChars: Long,
    toolChars: Long,
): ContextStats {
    val cacheHitRate = if (totalInputWithCacheTokens > 0L) {
        (cacheReadTokens.toDouble() / totalInputWithCacheTokens.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        null
    }
    val avgTokensPerSec = if (speedDurationMs > 0L && speedOutputTokens > 0L) {
        (speedOutputTokens.toDouble() * 1000.0) / speedDurationMs.toDouble()
    } else {
        null
    }
    val avgTtftMs = if (ttftCount > 0 && ttftSumMs >= 0L) {
        ttftSumMs / ttftCount.toLong()
    } else {
        null
    }
    return ContextStats(
        cacheHitRate = cacheHitRate,
        avgTokensPerSec = avgTokensPerSec,
        avgTtftMs = avgTtftMs,
        thinkingTokens = roughCharsToTokens(thinkingChars).toIntOrMax(),
        textTokens = roughCharsToTokens(textChars).toIntOrMax(),
        toolTokens = roughCharsToTokens(toolChars).toIntOrMax(),
    )
}

internal class PiContextStatsAccumulator(
    private val nowElapsedMs: () -> Long = { android.os.SystemClock.elapsedRealtime() },
) {
    private val lock = Any()

    private var cacheReadTokens: Long = 0L
    private var totalInputWithCacheTokens: Long = 0L
    private var speedOutputTokens: Long = 0L
    private var speedDurationMs: Long = 0L
    private var ttftSumMs: Long = 0L
    private var ttftCount: Int = 0

    private var activeThinkingChars: Long = 0L
    private var activeTextChars: Long = 0L
    private var activeToolChars: Long = 0L

    private var streamingThinkingChars: Long = 0L
    private var streamingTextChars: Long = 0L
    private var streamingToolChars: Long = 0L

    private var pendingTurnStartElapsedMs: Long = 0L
    private var firstTokenCaptured: Boolean = false
    private var pendingTurnTtftMs: Long = -1L

    fun reset() {
        synchronized(lock) {
            cacheReadTokens = 0L
            totalInputWithCacheTokens = 0L
            speedOutputTokens = 0L
            speedDurationMs = 0L
            ttftSumMs = 0L
            ttftCount = 0
            activeThinkingChars = 0L
            activeTextChars = 0L
            activeToolChars = 0L
            clearStreamingLocked()
            clearTurnTimingLocked()
        }
    }

    fun loadSeed(seed: PiSessionStatsSeed) {
        synchronized(lock) {
            cacheReadTokens = seed.cacheReadTokens.coerceAtLeast(0L)
            totalInputWithCacheTokens = seed.totalInputWithCacheTokens.coerceAtLeast(0L)
            speedOutputTokens = seed.speedOutputTokens.coerceAtLeast(0L)
            speedDurationMs = seed.speedDurationMs.coerceAtLeast(0L)
            ttftSumMs = seed.ttftSumMs.coerceAtLeast(0L)
            ttftCount = seed.ttftCount.coerceAtLeast(0)
            activeThinkingChars = seed.activeThinkingChars.coerceAtLeast(0L)
            activeTextChars = seed.activeTextChars.coerceAtLeast(0L)
            activeToolChars = seed.activeToolChars.coerceAtLeast(0L)
            clearStreamingLocked()
            clearTurnTimingLocked()
        }
    }

    fun mergeTtftIfEmpty(sumMs: Long, count: Int) {
        if (count <= 0 || sumMs < 0L) return
        synchronized(lock) {
            if (ttftCount == 0) {
                ttftSumMs = sumMs
                ttftCount = count
            }
        }
    }

    fun replaceActiveComposition(thinkingChars: Long, textChars: Long, toolChars: Long) {
        synchronized(lock) {
            activeThinkingChars = thinkingChars.coerceAtLeast(0L)
            activeTextChars = textChars.coerceAtLeast(0L)
            activeToolChars = toolChars.coerceAtLeast(0L)
            clearStreamingLocked()
        }
    }

    fun onTurnStart() {
        synchronized(lock) {
            pendingTurnStartElapsedMs = nowElapsedMs()
            firstTokenCaptured = false
            pendingTurnTtftMs = -1L
            clearStreamingLocked()
        }
    }

    fun onAutoRetryStart() {
        synchronized(lock) {
            clearStreamingLocked()
            clearTurnTimingLocked()
        }
    }

    fun onCancel() {
        synchronized(lock) {
            clearStreamingLocked()
            clearTurnTimingLocked()
        }
    }

    fun onMessageStart(message: JSONObject) {
        if (message.optString("role", "") != "assistant") return
        synchronized(lock) {
            clearStreamingLocked()
        }
    }

    /** 记录流式首个内容增量并更新暂存字符数；首次捕获 TTFT 时返回 true。 */
    fun onMessageUpdate(event: JSONObject): Boolean {
        val nested = event.optJSONObject("assistantMessageEvent") ?: return false
        val nestedType = nested.optString("type", "")
        var capturedNow = false
        synchronized(lock) {
            if (!firstTokenCaptured && pendingTurnStartElapsedMs > 0L && isFirstContentTokenEvent(nestedType)) {
                pendingTurnTtftMs = maxOf(0L, nowElapsedMs() - pendingTurnStartElapsedMs)
                firstTokenCaptured = true
                capturedNow = true
            }
            val partialMsg = event.optJSONObject("message")
            val contentArray = partialMsg?.optJSONArray("content")
            if (contentArray != null) {
                val counts = measureMessageCategoryChars(partialMsg)
                streamingThinkingChars = counts.thinkingChars
                streamingTextChars = counts.textChars
                streamingToolChars = counts.toolChars
            } else {
                val deltaLen = nested.optString("delta", "").length.toLong()
                when (nestedType) {
                    "thinking_delta" -> streamingThinkingChars += deltaLen
                    "text_delta" -> streamingTextChars += deltaLen
                    "toolcall_delta" -> streamingToolChars += deltaLen
                }
            }
        }
        return capturedNow
    }

    /** 提交结束消息的用量、构成和 TTFT 样本；需持久化 TTFT 时返回耗时（ms）。 */
    fun onMessageEnd(message: JSONObject): Long? {
        val role = message.optString("role", "")
        if (role == "system" || role.isBlank()) return null

        synchronized(lock) {
            if (role == "assistant") {
                clearStreamingLocked()
                val stopReason = message.optString("stopReason", "")
                var recordedTtft: Long? = null
                if (stopReason != "error") {
                    val counts = measureMessageCategoryChars(message)
                    activeThinkingChars += counts.thinkingChars
                    activeTextChars += counts.textChars
                    activeToolChars += counts.toolChars
                }
                if (stopReason != "aborted" && stopReason != "error") {
                    val usage = message.optJSONObject("usage")
                    if (usage != null) {
                        val input = usage.optLong("input", 0L).coerceAtLeast(0L)
                        val cacheRead = usage.optLong("cacheRead", 0L).coerceAtLeast(0L)
                        val cacheWrite = usage.optLong("cacheWrite", 0L).coerceAtLeast(0L)
                        val output = usage.optLong("output", 0L).coerceAtLeast(0L)
                        val totalIn = input + cacheRead + cacheWrite
                        if (totalIn > 0L) {
                            cacheReadTokens += cacheRead
                            totalInputWithCacheTokens += totalIn
                        }
                        val duration = message.optLong("durationMs", -1L)
                        if (duration > 0L && output > 0L) {
                            speedOutputTokens += output
                            speedDurationMs += duration
                        }
                    }
                    if (firstTokenCaptured && pendingTurnTtftMs >= 0L) {
                        ttftSumMs += pendingTurnTtftMs
                        ttftCount += 1
                        recordedTtft = pendingTurnTtftMs
                    }
                }
                clearTurnTimingLocked()
                return recordedTtft
            }

            val counts = measureMessageCategoryChars(message)
            activeThinkingChars += counts.thinkingChars
            activeTextChars += counts.textChars
            activeToolChars += counts.toolChars
            return null
        }
    }

    fun hasStreamingChars(): Boolean = synchronized(lock) {
        streamingThinkingChars > 0L || streamingTextChars > 0L || streamingToolChars > 0L
    }

    fun hasSessionActivity(): Boolean = synchronized(lock) {
        totalInputWithCacheTokens > 0L ||
            speedDurationMs > 0L ||
            ttftCount > 0 ||
            activeThinkingChars > 0L ||
            activeTextChars > 0L ||
            activeToolChars > 0L
    }

    fun snapshot(): ContextStats = synchronized(lock) {
        val liveTtftSum = if (firstTokenCaptured && pendingTurnTtftMs >= 0L) ttftSumMs + pendingTurnTtftMs else ttftSumMs
        val liveTtftCount = if (firstTokenCaptured && pendingTurnTtftMs >= 0L) ttftCount + 1 else ttftCount
        buildContextStats(
            cacheReadTokens = cacheReadTokens,
            totalInputWithCacheTokens = totalInputWithCacheTokens,
            speedOutputTokens = speedOutputTokens,
            speedDurationMs = speedDurationMs,
            ttftSumMs = liveTtftSum,
            ttftCount = liveTtftCount,
            thinkingChars = activeThinkingChars + streamingThinkingChars,
            textChars = activeTextChars + streamingTextChars,
            toolChars = activeToolChars + streamingToolChars,
        )
    }

    private fun clearStreamingLocked() {
        streamingThinkingChars = 0L
        streamingTextChars = 0L
        streamingToolChars = 0L
    }

    private fun clearTurnTimingLocked() {
        pendingTurnStartElapsedMs = 0L
        firstTokenCaptured = false
        pendingTurnTtftMs = -1L
    }

    private fun isFirstContentTokenEvent(nestedType: String): Boolean =
        nestedType == "thinking_delta" ||
            nestedType == "text_delta" ||
            nestedType == "toolcall_start" ||
            nestedType == "toolcall_delta"
}

private const val IMAGE_ESTIMATE_CHARS = 4800L

internal fun roughCharsToTokens(chars: Long): Long = if (chars <= 0L) 0L else (chars + 3L) / 4L

private fun Long.toIntOrMax(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

internal fun estimateContentChars(content: Any?): Long = when (content) {
    is String -> content.length.toLong()
    is JSONArray -> estimateArrayTextImageChars(content)
    else -> 0L
}

private fun estimateArrayTextImageChars(content: JSONArray): Long {
    var chars = 0L
    for (i in 0 until content.length()) {
        val block = content.optJSONObject(i) ?: continue
        when (block.optString("type", "")) {
            "text" -> chars += block.optString("text", "").length
            "image" -> chars += IMAGE_ESTIMATE_CHARS
        }
    }
    return chars
}

internal fun measureMessageCategoryChars(message: JSONObject): ContentCharCounts {
    val role = message.optString("role", "")
    return when (role) {
        "assistant" -> measureAssistantContentChars(message.opt("content"))
        "toolResult", "bashExecution" -> {
            val chars = estimateContentChars(message.opt("content")) +
                message.optString("command", "").length +
                message.optString("output", "").length
            ContentCharCounts(toolChars = chars)
        }
        "user", "custom", "branchSummary", "compactionSummary" -> {
            val chars = estimateContentChars(message.opt("content")) +
                message.optString("command", "").length +
                message.optString("output", "").length
            ContentCharCounts(textChars = chars)
        }
        else -> ContentCharCounts()
    }
}

private fun measureAssistantContentChars(content: Any?): ContentCharCounts {
    if (content is String) return ContentCharCounts(textChars = content.length.toLong())
    if (content !is JSONArray) return ContentCharCounts()
    var thinking = 0L
    var text = 0L
    var tool = 0L
    for (i in 0 until content.length()) {
        val block = content.optJSONObject(i) ?: continue
        when (block.optString("type", "")) {
            "thinking" -> thinking += block.optString("thinking", "").length
            "text" -> text += block.optString("text", "").length
            "toolCall", "tool_use" -> {
                tool += block.optString("name", "").length
                tool += (block.optJSONObject("arguments") ?: block.optJSONObject("input"))?.toString()?.length ?: 0
            }
        }
    }
    return ContentCharCounts(thinkingChars = thinking, textChars = text, toolChars = tool)
}

/** 从 Pi 分支条目列表解析当前有效上下文条目及各条目最新 `context_edit` 替换映射。 */
internal fun collectActiveContextComposition(branch: List<JSONObject>): ContentCharCounts {
    var compactionIdx = -1
    for (i in branch.indices) {
        if (branch[i].optString("type", "") == "compaction") compactionIdx = i
    }
    val activeEntries = if (compactionIdx < 0) {
        branch
    } else {
        val compaction = branch[compactionIdx]
        val firstKeptId = compaction.optString("firstKeptEntryId", "")
        var foundFirstKept = false
        buildList {
            add(compaction)
            for (i in 0 until compactionIdx) {
                val entry = branch[i]
                if (firstKeptId.isNotEmpty() && entry.optString("id", "") == firstKeptId) {
                    foundFirstKept = true
                }
                val entryType = entry.optString("type", "")
                val role = if (entryType == "message") entry.optJSONObject("message")?.optString("role", "") else ""
                if (foundFirstKept && entryType != "compaction" && role != "system") {
                    add(entry)
                }
            }
            for (i in (compactionIdx + 1) until branch.size) {
                add(branch[i])
            }
        }
    }

    val edits = HashMap<String, JSONObject>()
    for (entry in activeEntries) {
        if (entry.optString("type", "") == "context_edit") {
            val targetId = entry.optString("targetId", "")
            if (targetId.isNotEmpty()) edits[targetId] = entry
        }
    }

    var thinking = 0L
    var text = 0L
    var tool = 0L
    for ((index, entry) in activeEntries.withIndex()) {
        val id = entry.optString("id", "")
        val edit = if (id.isNotEmpty()) edits[id] else null
        if (edit != null && edit.isNull("replacement")) continue

        when (entry.optString("type", "")) {
            "compaction" -> if (compactionIdx < 0 || index == 0) {
                text += entry.optString("summary", "").length
            }
            "branch_summary" -> text += entry.optString("summary", "").length
            "custom_message" -> {
                val raw = edit?.optJSONObject("replacement")?.opt("content") ?: entry.opt("content")
                text += estimateContentChars(raw)
            }
            "message" -> {
                val msg = entry.optJSONObject("message") ?: continue
                val role = msg.optString("role", "")
                if (role == "system") continue
                if (role == "assistant") {
                    val stopReason = msg.optString("stopReason", "")
                    if (stopReason == "error") continue
                }
                val replacement = edit?.optJSONObject("replacement")
                val effectiveMsg = if (replacement != null) {
                    JSONObject().put("role", role).put("content", replacement.opt("content"))
                } else {
                    msg
                }
                val counts = measureMessageCategoryChars(effectiveMsg)
                thinking += counts.thinkingChars
                text += counts.textChars
                tool += counts.toolChars
            }
        }
    }
    return ContentCharCounts(thinkingChars = thinking, textChars = text, toolChars = tool)
}
