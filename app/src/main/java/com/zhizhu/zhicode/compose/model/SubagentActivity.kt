package com.zhizhu.zhicode.compose.model

import org.json.JSONObject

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

    fun toJson(): JSONObject = JSONObject().put("runId", runId).put("toolCallId", toolCallId)
        .put("agent", agent).put("task", task).put("status", status).put("model", model)
        .put("progress", progress).put("output", output).put("elapsedMs", elapsedMs)

    companion object {
        fun cardId(toolCallId: String): String = "pi_" + toolCallId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(100)

        fun fromJson(json: JSONObject): SubagentActivity? {
            val id = json.optString("runId")
            if (!id.matches(Regex("pi_[A-Za-z0-9_-]{1,100}"))) return null
            return SubagentActivity(id, json.optString("toolCallId"), json.optString("agent").take(120),
                json.optString("task").take(4_096), json.optString("status", "unknown"), json.optString("model").take(1_024),
                json.optString("progress").takeLast(16_384), json.optString("output").takeLast(32_768),
                json.optLong("elapsedMs").coerceAtLeast(0L))
        }
    }
}
