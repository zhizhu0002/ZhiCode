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

    private fun message(id: String) =
        ComposerQueue.Message(ChatItem(id = id, kind = ChatKind.USER, body = id), id, JSONArray())
}
