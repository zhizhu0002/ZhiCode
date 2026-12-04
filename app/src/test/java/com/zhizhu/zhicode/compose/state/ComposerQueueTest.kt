package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ChatKind
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComposerQueueTest {
    @Test
    fun takingBackOrDrainingQueueKeepsDraftAndApiPayload() {
        val queue = ComposerQueue()
        val attachment = Attachment("file", "script.kt", "", false, textBody = "val a = 1")
        val image = ChatImage("encoded", "image/png", "screenshot")
        val captured = message("a").copy(
            prompt = "original prompt with file context",
            draftAttachments = listOf(attachment),
            draftImages = mapOf("screenshot" to image),
        )
        queue.add(captured)
        queue.add(message("b"))

        assertEquals(captured, queue.remove("a"))
        assertEquals(listOf("b"), queue.takeAll().map { it.item.id })
        assertNull(queue.takeNext())
    }

    @Test
    fun failedMessageKeepsTheExactRequestUntilTheSessionChanges() {
        val queue = ComposerQueue()
        val original = message("failed").copy(prompt = "text plus attached file", images = JSONArray().put("image"))
        queue.rememberFailure("error", original, emptyList())

        assertEquals(original, queue.failedMessage("error"))
        assertNull(queue.takeNext())
        queue.clear()
        assertNull(queue.failedMessage("error"))
    }
    @Test
    fun removingOneMessageKeepsTheOtherMessagesInOrder() {
        val queue = ComposerQueue()
        queue.add(message("first"))
        queue.add(message("cancelled"))
        queue.add(message("last"))

        assertEquals("cancelled", queue.remove("cancelled")?.item?.id)
        assertEquals(listOf("first", "last"), queue.preview().map { it.chatItemId })
        assertEquals("first", queue.takeNext()?.item?.id)
        assertEquals("last", queue.takeNext()?.item?.id)
        assertNull(queue.takeNext())
    }

    @Test
    fun switchingSessionsClearsEveryPendingMessage() {
        val queue = ComposerQueue()
        queue.add(message("old-session"))

        queue.clear()

        assertEquals(emptyList<String>(), queue.preview().map { it.chatItemId })
        assertNull(queue.takeNext())
    }

    @Test
    fun immediateMessageRunsOnceAndTheRestKeepTheirOrder() {
        val queue = ComposerQueue()
        val urgent = message("urgent").copy(images = JSONArray().put("image"))
        queue.add(message("first"))
        queue.add(urgent)
        queue.add(message("last"))

        assertEquals(false, queue.requestSendNow("missing"))
        assertEquals(true, queue.requestSendNow("urgent"))
        assertEquals(urgent, queue.takeNext())
        assertEquals("first", queue.takeNext()?.item?.id)
        assertEquals("last", queue.takeNext()?.item?.id)
        assertNull(queue.takeNext())
    }

    @Test
    fun editingHoldsTheMessageInPlaceAndPreservesAttachments() {
        val queue = ComposerQueue()
        val file = Attachment("file", "note.txt", "", false, textBody = "attachment body")
        val original = message("first").copy(draftAttachments = listOf(file), images = JSONArray().put("image"))
        queue.add(original)
        queue.add(message("second"))

        queue.beginEdit("first")
        assertNull(queue.takeNext())
        assertEquals(false, queue.requestSendNow("first"))
        queue.finishEdit("first", "  ")
        assertNull(queue.takeNext())
        queue.finishEdit("first", "updated")
        val edited = requireNotNull(queue.takeNext())
        assertEquals("updated", edited.item.body)
        assertEquals(buildPromptWithTextAttachments("updated", listOf(file)), edited.prompt)
        assertEquals(original.images, edited.images)
        assertEquals("second", queue.takeNext()?.item?.id)
    }

    @Test
    fun cancellingEditKeepsOriginalAndClearingQueueForgetsInterruptAndEdit() {
        val queue = ComposerQueue()
        val original = message("a")
        queue.add(original)
        queue.beginEdit("a")
        queue.finishEdit("a", null)
        assertEquals(original, queue.takeNext())
        queue.add(original)
        queue.add(message("b"))
        queue.beginEdit("a")
        queue.requestSendNow("b")
        queue.clear()
        queue.add(original)
        queue.add(message("b"))
        assertEquals(original, queue.takeNext())
    }

    private fun message(id: String) =
        ComposerQueue.Message(ChatItem(id = id, kind = ChatKind.USER, body = id), id, JSONArray())
}
