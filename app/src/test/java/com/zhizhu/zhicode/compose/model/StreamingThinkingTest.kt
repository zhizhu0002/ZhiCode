package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingThinkingTest {
    private val assistant = ChatItem(id = "a", kind = ChatKind.ASSISTANT, streaming = true)

    @Test
    fun firstThinkingChunkExpandsUntilTheAnswerStarts() {
        assertFalse(assistant.thinkingExpanded)
        val thinking = assistant.copy(thinking = "First line\nSecond line")
        assertTrue(thinking.thinkingExpanded)
        assertFalse(thinking.copy(body = "Answer").thinkingExpanded)
        assertFalse(thinking.copy(streaming = false).thinkingExpanded)
    }

    @Test
    fun manualSelectionSurvivesLaterChunksAndCompletion() {
        val closed = assistant.copy(thinking = "First line", thinkingExpandedOverride = false)
        assertFalse(closed.copy(thinking = "First line\nSecond line").thinkingExpanded)
        val opened = closed.copy(thinkingExpandedOverride = true)
        assertTrue(opened.copy(body = "Answer", streaming = false).thinkingExpanded)
    }

    @Test
    fun streamedThinkingBlockStartsExpandedAndAutoCollapsesWhenFinished() {
        val live = ChatBlock.Thinking(
            id = "tb-1",
            text = "先分析问题",
            streaming = true,
            startedAtMs = 100L,
        )
        assertTrue(live.expanded)

        val collapsed = live.copy(streaming = false, elapsedMs = 850L)
        assertFalse(collapsed.expanded)

        val manuallyReopened = collapsed.copy(expandedOverride = true)
        assertTrue(manuallyReopened.expanded)
    }

    @Test
    fun waitingUsesAStableLabelWithoutAddingAThinkingBlock() {
        val wait = WorkspaceUiState(composerBusy = true).waitingForModel()
        assertTrue(wait.modelWaitIndicator().orEmpty().isNotBlank())
        assertEquals(wait.modelWaitIndicator(), wait.waitingForModel().modelWaitIndicator())
        assertTrue(TurnLayout.timeline(wait.transcript).isEmpty())
        assertNull(wait.copy(modelWaitLabel = null).modelWaitIndicator())
        assertNull(wait.copy(composerBusy = false).modelWaitIndicator())
        assertEquals("正在停止…", wait.copy(stopping = true).modelWaitIndicator())
    }
}
