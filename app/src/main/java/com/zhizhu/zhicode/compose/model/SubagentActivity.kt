package com.zhizhu.zhicode.compose.model

import org.json.JSONArray
import org.json.JSONObject

private val SUBAGENT_RUN_ID = Regex("pi_[A-Za-z0-9_-]{1,100}")

/** 子 Agent 会话页的一条记录：助手文本 / 思考 / 工具调用（含结果）。 */
data class SubagentEntry(
    val kind: String,
    val text: String = "",
    val name: String = "",
    val args: String = "",
    val output: String = "",
    val error: Boolean = false,
)

/** 子 Agent 的实时会话内容。 */
data class SubagentView(val runId: String, val task: String = "", val entries: List<SubagentEntry> = emptyList()) {
    companion object {
        fun fromJson(json: JSONObject): SubagentView? {
            val id = json.optString("runId")
            if (!id.matches(SUBAGENT_RUN_ID)) return null
            val rows = json.optJSONArray("entries") ?: JSONArray()
            val entries = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.map { row ->
                SubagentEntry(row.optString("k").take(16), row.optString("t").take(4_096),
                    row.optString("n").take(80), row.optString("a").take(400),
                    row.optString("o").takeLast(2_000), row.optBoolean("e"))
            }
            return SubagentView(id, json.optString("task").take(4_096), entries)
        }
    }
}

data class SubagentActivity(
    val runId: String,
    val toolCallId: String,
    val agent: String,
    val task: String = "",
    val status: String = "running",
    val model: String = "",
    val progress: String = "",
    val output: String = "",
    val elapsedMs: Long = 0L,
) {
    val running: Boolean get() = status == "running" || status == "queued"
    val statusLabel: String get() = when (status) {
        "queued" -> "排队中"
        "running" -> "运行中"
        "completed" -> "已完成"
        "failed" -> "失败"
        "cancelled" -> "已取消"
        "paused" -> "已暂停"
        else -> "状态待确认"
    }

    internal fun forHistory(): SubagentActivity = if (running) copy(status = "unknown") else this

    internal fun forMonitor(): SubagentActivity = copy(
        task = task.take(320),
        progress = progress.take(320),
        output = output.take(320),
    )

    fun toJson(): JSONObject = JSONObject().put("runId", runId).put("toolCallId", toolCallId)
        .put("agent", agent).put("task", task).put("status", status).put("model", model)
        .put("progress", progress).put("output", output).put("elapsedMs", elapsedMs)

    companion object {
        fun cardId(toolCallId: String): String = "pi_" + toolCallId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(100)

        fun fromJson(json: JSONObject): SubagentActivity? {
            val id = json.optString("runId")
            if (!id.matches(SUBAGENT_RUN_ID)) return null
            return SubagentActivity(id, json.optString("toolCallId"), json.optString("agent").take(120),
                json.optString("task").take(4_096), json.optString("status", "unknown"), json.optString("model").take(1_024),
                json.optString("progress").takeLast(16_384), json.optString("output").takeLast(32_768),
                json.optLong("elapsedMs").coerceAtLeast(0L))
        }
    }
}
