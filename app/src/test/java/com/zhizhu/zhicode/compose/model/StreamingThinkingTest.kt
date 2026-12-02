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
}
