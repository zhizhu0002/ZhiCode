package com.zhizhu.zhicode.background

internal enum class AgentActivityStage(val label: String) {
    THINKING("思考中"),
    ANSWERING("生成回复"),
    TOOL("执行工具"),
    WAITING("等待确认"),
    STOPPING("正在停止"),
}

internal enum class AgentActivityOutcome(val label: String) {
    COMPLETED("任务已完成"), FAILED("任务失败"), STOPPED("任务已停止"),
}

internal data class AgentActivityStatus(
    val stage: AgentActivityStage,
    val detail: String?,
    val lastStep: String?,
    val preview: String?,
)

internal class AgentActivityProgress {
    private var modelStage = AgentActivityStage.THINKING
    private var thinkingIndex: Int? = null
    private var thinkingTail = ""
    private val redactedBlocks = mutableSetOf<Int>()
    private val tools = linkedMapOf<String, String>()
    private val confirmations = mutableSetOf<String>()
    private var lastStep: String? = null
    private var stopping = false

    fun nextStep() {
        modelStage = AgentActivityStage.THINKING
        thinkingIndex = null
        thinkingTail = ""
        redactedBlocks.clear()
    }

    fun thinking(index: Int) {
        modelStage = AgentActivityStage.THINKING
        if (thinkingIndex == index) return
        thinkingIndex = index
        thinkingTail = ""
    }

    fun appendThinking(index: Int, delta: String): Boolean {
        if (index in redactedBlocks) return false
        thinking(index)
        val firstPreview = thinkingTail.isBlank()
        thinkingTail = (thinkingTail + delta.takeLast(PREVIEW_LIMIT)).takeLast(PREVIEW_LIMIT)
        return firstPreview && thinkingTail.isNotBlank()
    }

    fun endThinking(index: Int, redacted: Boolean) {
        if (!redacted) return
        redactedBlocks += index
        if (thinkingIndex == index) thinkingTail = ""
    }

    fun answering() {
        modelStage = AgentActivityStage.ANSWERING
        thinkingTail = ""
    }

    fun startTool(id: String, name: String) {
        tools[id] = name
        thinkingTail = ""
        modelStage = AgentActivityStage.THINKING
    }

    fun finishTool(id: String, failed: Boolean) {
        val name = tools.remove(id) ?: return
        lastStep = if (failed) "工具失败：$name" else "已完成：$name"
    }

    fun waitFor(id: String) { confirmations += id }
    fun resumeFrom(id: String) { confirmations -= id }
    fun stopping() { stopping = true }
    fun clearPreview() { thinkingTail = "" }

    fun snapshot(includePreview: Boolean = false): AgentActivityStatus {
        val stage = when {
            stopping -> AgentActivityStage.STOPPING
            confirmations.isNotEmpty() -> AgentActivityStage.WAITING
            tools.isNotEmpty() -> AgentActivityStage.TOOL
            else -> modelStage
        }
        val detail = when {
            stage == AgentActivityStage.WAITING -> "打开会话处理请求"
            stage == AgentActivityStage.TOOL && tools.size > 1 -> "${tools.values.last()} · ${tools.size} 项工具运行中"
            stage == AgentActivityStage.TOOL -> tools.values.last()
            stage == AgentActivityStage.STOPPING -> null
            else -> lastStep
        }
        val preview = if (includePreview && stage == AgentActivityStage.THINKING) {
            thinkingTail.dropWhile { it.isLowSurrogate() }.replace(WHITESPACE, " ").trim().ifBlank { null }
        } else null
        return AgentActivityStatus(stage, detail, lastStep, preview)
    }

    private companion object {
        const val PREVIEW_LIMIT = 140
        val WHITESPACE = Regex("[\\s\\p{Cntrl}]+")
    }
}
