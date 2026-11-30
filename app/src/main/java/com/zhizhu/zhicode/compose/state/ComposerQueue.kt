package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.QueuedPrompt
import org.json.JSONArray

internal class ComposerQueue {
    data class Message(val item: ChatItem, val prompt: String, val images: JSONArray)

    private val messages = LinkedHashMap<String, Message>()

    fun add(message: Message) {
        messages[message.item.id] = message
    }

    fun remove(id: String): Message? = messages.remove(id)

    fun takeNext(): Message? = messages.keys.firstOrNull()?.let(::remove)

    fun preview(): List<QueuedPrompt> = messages.values.map { QueuedPrompt(it.item.id, it.item.body) }

    fun clear() = messages.clear()
}
