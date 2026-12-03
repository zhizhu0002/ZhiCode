package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.keepCompletedModelSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PiModelOutcomeTest {
    @Test
    fun timeoutReportsRetryAndOnlyReturnsAFinalErrorAfterSettling() {
        val outcome = PiModelOutcome()
        outcome.assistantEnded("error", "ETIMEDOUT")
        assertEquals("模型响应超时 · 正在重试（1/1）…", outcome.retryStarted(1, 1, ""))
        outcome.assistantEnded("error", "HTTP 504")
        outcome.retryEnded(false, "HTTP 504")
        assertEquals("模型响应超时（已重试 1 次）", outcome.settled(aborted = false))
        assertNull(outcome.settled(aborted = false))
    }

    @Test
    fun recoveredOrCancelledRetriesDoNotReportAnError() {
        val outcome = PiModelOutcome()
        outcome.assistantEnded("error", "503 Service Unavailable")
        assertEquals("模型服务暂不可用（HTTP 503） · 正在重试（1/1）…", outcome.retryStarted(1, 1, ""))
        outcome.assistantEnded("stop", "")
        outcome.retryEnded(true, "")
        assertNull(outcome.settled(aborted = false))

        outcome.assistantEnded("error", "ETIMEDOUT")
        outcome.retryStarted(1, 1, "")
        outcome.retryEnded(false, "Retry cancelled")
        assertNull(outcome.settled(aborted = true))
    }

    @Test
    fun anAuthenticationErrorHasASpecificFinalReason() {
        val outcome = PiModelOutcome()
        outcome.assistantEnded("error", "HTTP 503")
        outcome.retryStarted(1, 1, "")
        outcome.assistantEnded("toolUse", "")
        outcome.retryEnded(true, "")
        outcome.assistantEnded("error", "HTTP 401 Unauthorized")
        assertEquals("模型鉴权失败（HTTP 401）", outcome.settled(aborted = false))
    }

    @Test
    fun retryKeepsEarlierToolResultsAndDropsOnlyTheFailedResponseStep() {
        val text = ChatBlock.Text("previous", "已完成上一步")
        val tool = ChatBlock.Tool("tool", ToolActivity("tool", "edit", "修改文件", completed = true))
        val partial = ChatBlock.Text("partial", "未完成输出", streaming = true)
        val assistant = ChatItem(
            id = "assistant",
            kind = ChatKind.ASSISTANT,
            body = text.text + partial.text,
            blocks = listOf(text, tool, partial),
        )
        assertEquals(listOf(text, tool), assistant.keepCompletedModelSteps(2).blocks)
        assertEquals(text.text, assistant.keepCompletedModelSteps(2).body)
    }
}
