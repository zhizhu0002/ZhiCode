package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.Attachment
import org.junit.Assert.*
import org.junit.Test

class ComposerAttachmentDraftsTest {
    @Test
    fun delayedResultsStayWithTheirOriginalDraftThroughSwitchAndAdoption() {
        val drafts = ComposerAttachmentDrafts()
        val pending = drafts.forSession("")
        val history = drafts.forSession("history")
        val file = Attachment("a", "file", "file.txt", false)
        pending.attachments += file
        assertTrue(history.attachments.isEmpty())
        drafts.adopt("created")
        assertSame(pending, drafts.forSession("created"))
        assertEquals(listOf(file), drafts.discard("created"))
        assertTrue(pending.discarded)
        assertNotSame(pending, drafts.forSession("created"))
    }
}
