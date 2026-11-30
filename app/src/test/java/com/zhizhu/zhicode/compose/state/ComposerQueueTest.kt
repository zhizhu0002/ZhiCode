package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComposerQueueTest {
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
