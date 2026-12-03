package com.zhizhu.zhicode.pi

internal class PiModelOutcome {
    private var failure: String? = null
    private var retryCount = 0

    @Synchronized
    fun reset() {
        failure = null
        retryCount = 0
    }

    @Synchronized
    fun assistantEnded(stopReason: String, error: String) {
        failure = if (stopReason == "error") error.ifBlank { "模型请求失败" } else null
    }

    @Synchronized
    fun retryStarted(attempt: Int, maxAttempts: Int, error: String): String {
        retryCount = maxOf(retryCount, attempt)
        val reason = modelFailureReason(error.ifBlank { failure.orEmpty() })
        val progress = if (maxAttempts > 0) "$attempt/$maxAttempts" else "$attempt"
        return "$reason · 正在重试（$progress）…"
    }

    @Synchronized
    fun retryEnded(success: Boolean, error: String) {
        if (success) {
            reset()
        } else if (error.isNotBlank() && !error.equals("Retry cancelled", ignoreCase = true)) {
            failure = error
        }
    }

    @Synchronized
    fun settled(aborted: Boolean): String? {
        val finalError = failure?.takeUnless { aborted }?.let {
            val reason = modelFailureReason(it)
            if (retryCount > 0) "$reason（已重试 $retryCount 次）" else reason
        }
        reset()
        return finalError
    }
}

private val httpStatus = Regex("""(?:^|\b(?:HTTP(?: error)?|status(?: code)?)[ :]+)([45]\d\d)\b""", RegexOption.IGNORE_CASE)

internal fun modelFailureReason(error: String): String {
    val lower = error.lowercase()
    val status = httpStatus.find(error.trim())?.groupValues?.get(1)?.toInt()
    return when {
        status == 401 || status == 403 -> "模型鉴权失败（HTTP $status）"
        status == 429 -> "模型接口限流（HTTP 429）"
        status == 408 || status == 504 || "timeout" in lower || "timed out" in lower ||
            "etimedout" in lower || "超时" in error -> "模型响应超时"
        status != null && status >= 500 -> "模型服务暂不可用（HTTP $status）"
        status != null -> "模型接口返回 HTTP $status"
        listOf("fetch failed", "network error", "econnreset", "connection reset", "socket hang up",
            "stream disconnected", "connection refused", "connection closed").any { it in lower } ->
            "模型连接中断"
        else -> error.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(160) ?: "模型请求失败"
    }
}
