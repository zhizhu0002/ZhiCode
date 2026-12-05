package com.zhizhu.zhicode.compose.ui.mascot

import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.model.WorkspaceUiState

internal enum class SpiderState {
    IDLE,
    THINKING,
    WORKING,
    JUGGLING,
    SWEEPING,
    NOTIFICATION,
    ASKING,
    HAPPY,
    ERROR,
}

internal enum class SpiderMoment {
    ERROR,
    HAPPY,
}

internal data class SpiderLevel(
    val state: SpiderState,
    val anim: SpiderAnim,
    val priority: Int,
)

private val LEVEL_IDLE = SpiderLevel(SpiderState.IDLE, SpiderAnim.IDLE, 1)
private val LEVEL_THINKING = SpiderLevel(SpiderState.THINKING, SpiderAnim.THINKING, 2)
private val LEVEL_SWEEPING = SpiderLevel(SpiderState.SWEEPING, SpiderAnim.COMPACTING, 6)
private val LEVEL_NOTIFICATION = SpiderLevel(SpiderState.NOTIFICATION, SpiderAnim.NOTIFICATION, 7)
private val LEVEL_ASKING = SpiderLevel(SpiderState.ASKING, SpiderAnim.ASKING, 7)

/** 把应用当前工作区状态映射成小织（Weavy）的状态与动画优先级。 */
internal fun resolveSpiderLevel(state: WorkspaceUiState): SpiderLevel {
    if (state.permissionRequest != null) {
        return LEVEL_NOTIFICATION
    }
    if (state.planApproval != null || state.dockQuestion != null) {
        return LEVEL_ASKING
    }

    if (isCompacting(state)) {
        return LEVEL_SWEEPING
    }

    val activeTools = latestActiveTools(state.transcript)
    val runningTasks = state.tasks.count { it.state == TaskState.RUNNING }
    if (runningTasks >= 2 || activeTools.size >= 2) {
        return SpiderLevel(SpiderState.JUGGLING, SpiderAnim.CONDUCTING, 4)
    }
    if (runningTasks == 1 && state.tasks.size >= 2 && state.composerBusy) {
        return SpiderLevel(SpiderState.JUGGLING, SpiderAnim.MUSIC, 4)
    }

    val currentTool = activeTools.lastOrNull()
    if (currentTool != null) {
        val anim = when (currentTool.kind) {
            ToolKind.COMMAND -> SpiderAnim.BUILDING
            ToolKind.SEARCH, ToolKind.READ -> SpiderAnim.SEARCHING
            ToolKind.EDIT, ToolKind.OTHER -> SpiderAnim.TYPING
        }
        return SpiderLevel(SpiderState.WORKING, anim, 3)
    }

    if (isStreamingText(state)) {
        return SpiderLevel(SpiderState.WORKING, SpiderAnim.TYPING, 3)
    }

    if (
        state.composerBusy ||
        state.stopping ||
        !state.modelWaitLabel.isNullOrBlank() ||
        !state.workingStatus.isNullOrBlank() ||
        isStreamingThinking(state) ||
        (state.activeSessionId.isNotEmpty() && state.activeSessionId in state.busySessionIds)
    ) {
        return LEVEL_THINKING
    }

    return LEVEL_IDLE
}

private fun isStreamingThinking(state: WorkspaceUiState): Boolean {
    val tail = state.transcript.lastOrNull() ?: return false
    if (tail.kind != ChatKind.ASSISTANT || !tail.streaming) return false
    return tail.blocks.lastOrNull()?.let { it is ChatBlock.Thinking && it.streaming } == true
}

private fun isCompacting(state: WorkspaceUiState): Boolean {
    val status = state.workingStatus.orEmpty()
    if ("整理上下文" in status || "整理项目说明" in status || "压缩" in status) return true
    val tail = state.transcript.lastOrNull() ?: return false
    return tail.kind == ChatKind.INFO && tail.title == "上下文压缩" && "正在整理上下文" in tail.body
}

private fun latestActiveTools(transcript: List<ChatItem>): List<ToolActivity> {
    if (transcript.isEmpty()) return emptyList()
    val start = maxOf(0, transcript.size - 2)
    val out = ArrayList<ToolActivity>(2)
    for (i in start until transcript.size) {
        val tools = transcript[i].allTools()
        for (tool in tools) {
            if (!tool.completed) out += tool
        }
    }
    return out
}

private fun isStreamingText(state: WorkspaceUiState): Boolean {
    if (state.workingStatus == "正在回复…") return true
    val tail = state.transcript.lastOrNull() ?: return false
    if (tail.kind != ChatKind.ASSISTANT || !tail.streaming) return false
    if (tail.blocks.isNotEmpty()) {
        val lastBlock = tail.blocks.lastOrNull()
        return lastBlock is ChatBlock.Text && lastBlock.streaming
    }
    return tail.body.isNotEmpty()
}

/** 比对连续的界面状态快照，识别一次性事件（完成开心 / 出错惊吓）。 */
internal class SpiderEventTracker {
    private var initialized = false
    private var lastSessionId: String = ""
    private var wasBusy = false
    private var wasStopping = false
    private var lastMessageIsError = false
    private var lastErrorItemId: String? = null
    private val seenFailedToolIds = HashSet<String>()

    fun observe(state: WorkspaceUiState): SpiderMoment? {
        if (state.restoringSession || state.transcriptLoading) {
            resetBaseline(state)
            return null
        }
        if (!initialized) {
            resetBaseline(state)
            return null
        }
        if (state.activeSessionId != lastSessionId) {
            // 新会话首轮结束落盘时会从空 ID 切到新建 ID，不能当作切会话丢掉交付开心。
            if (lastSessionId.isEmpty() && state.activeSessionId.isNotEmpty()) {
                lastSessionId = state.activeSessionId
            } else {
                resetBaseline(state)
                return null
            }
        }

        val errorMoment = detectError(state)
        val completedCleanly = wasBusy && !state.composerBusy && !wasStopping && !state.stopping && !errorMoment

        wasBusy = state.composerBusy
        wasStopping = state.stopping
        lastMessageIsError = state.messageIsError

        return when {
            errorMoment -> SpiderMoment.ERROR
            completedCleanly -> SpiderMoment.HAPPY
            else -> null
        }
    }

    private fun resetBaseline(state: WorkspaceUiState) {
        initialized = true
        lastSessionId = state.activeSessionId
        wasBusy = state.composerBusy
        wasStopping = state.stopping
        lastMessageIsError = state.messageIsError
        lastErrorItemId = state.transcript.lastOrNull { it.kind == ChatKind.ERROR }?.id
        seenFailedToolIds.clear()
        val start = maxOf(0, state.transcript.size - 4)
        for (i in start until state.transcript.size) {
            for (tool in state.transcript[i].allTools()) {
                if (tool.failed && tool.id.isNotBlank()) seenFailedToolIds.add(tool.id)
            }
        }
    }

    private fun detectError(state: WorkspaceUiState): Boolean {
        var found = false
        if (state.messageIsError && !lastMessageIsError) {
            found = true
        }
        val tailErrorId = state.transcript.lastOrNull { it.kind == ChatKind.ERROR }?.id
        if (tailErrorId != null && tailErrorId != lastErrorItemId) {
            lastErrorItemId = tailErrorId
            found = true
        }
        val start = maxOf(0, state.transcript.size - 2)
        for (i in start until state.transcript.size) {
            for (tool in state.transcript[i].allTools()) {
                if (tool.failed && tool.id.isNotBlank() && seenFailedToolIds.add(tool.id)) {
                    found = true
                }
            }
        }
        return found
    }
}
