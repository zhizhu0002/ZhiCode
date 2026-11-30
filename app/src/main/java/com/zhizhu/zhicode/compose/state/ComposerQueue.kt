package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.QueuedPrompt
import org.json.JSONArray

internal class ComposerQueue {
    data class Message(
        val item: ChatItem,
        val prompt: String,
        val images: JSONArray,
        val draftAttachments: List<Attachment> = emptyList(),
        val draftImages: Map<String, ChatImage> = emptyMap(),
    )

    private val messages = LinkedHashMap<String, Message>()
    private val failed = mutableMapOf<String, Message>()

    fun add(message: Message) {
        messages[message.item.id] = message
    }

    fun remove(id: String): Message? = messages.remove(id)

    fun takeNext(): Message? = messages.keys.firstOrNull()?.let(::remove)

    fun takeAll(): List<Message> = messages.values.toList().also { messages.clear() }

    fun preview(): List<QueuedPrompt> = messages.values.map { QueuedPrompt(it.item.id, it.item.body) }

    fun rememberFailure(errorId: String, message: Message, retainedItems: List<ChatItem>) {
        failed.keys.retainAll(retainedItems.mapTo(HashSet()) { it.id })
        failed[errorId] = message
    }

    fun failedMessage(errorId: String?): Message? = errorId?.let(failed::get)

    fun clear() {
        messages.clear()
        failed.clear()
    }
}
