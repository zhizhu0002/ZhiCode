package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertFalse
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
    fun placeholderThinkingBlockStartsExpandedAndAutoCollapsesWhenFinished() {
        val placeholder = ChatBlock.Thinking(
            id = "tb-1",
            text = "",
            streaming = true,
            startedAtMs = 100L,
            isPlaceholder = true,
        )
        assertTrue(placeholder.expanded)

        val live = placeholder.copy(text = "先分析问题", isPlaceholder = false)
        assertTrue(live.expanded)

        val collapsed = live.copy(streaming = false, elapsedMs = 850L)
        assertFalse(collapsed.expanded)

        val manuallyReopened = collapsed.copy(expandedOverride = true)
        assertTrue(manuallyReopened.expanded)
    }

    @Test
    fun timelineEmitsImmediatePlaceholderThinkingNode() {
        val item = ChatItem(
            id = "a-live",
            kind = ChatKind.ASSISTANT,
            streaming = true,
            blocks = listOf(
                ChatBlock.Thinking(
                    id = "tb-live",
                    text = "",
                    streaming = true,
                    startedAtMs = 42L,
                    isPlaceholder = true,
                ),
            ),
        )
        val nodes = TurnLayout.timeline(listOf(item))
        assertTrue(nodes.size == 1 && nodes[0] is TurnLayout.TimelineNode.Thinking)
    }
}
