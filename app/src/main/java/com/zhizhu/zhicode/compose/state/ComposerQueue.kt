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
    private var editingId: String? = null
    private var immediateId: String? = null

    val isNotEmpty: Boolean get() = messages.isNotEmpty()

    fun add(message: Message) {
        messages[message.item.id] = message
    }

    fun beginEdit(id: String) {
        if (editingId == null && id in messages && id != immediateId) editingId = id
    }

    fun finishEdit(id: String, text: String?) {
        if (editingId != id) return
        val message = messages[id] ?: return
        if (text != null) {
            val body = text.trim()
            if (body.isEmpty()) return
            messages[id] = message.copy(
                item = message.item.copy(body = body),
                prompt = buildPromptWithTextAttachments(body, message.draftAttachments),
            )
        }
        editingId = null
    }

    fun requestSendNow(id: String): Boolean {
        if (id !in messages || id == editingId) return false
        immediateId = id
        return true
    }

    fun remove(id: String): Message? {
        if (id == editingId) editingId = null
        if (id == immediateId) immediateId = null
        return messages.remove(id)
    }

    fun takeNext(): Message? {
        val id = immediateId ?: messages.keys.firstOrNull() ?: return null
        return if (id == editingId) null else remove(id)
    }

    fun takeAll(): List<Message> = messages.values.toList().also { clearPending() }

    fun preview(): List<QueuedPrompt> = messages.values.map {
        QueuedPrompt(it.item.id, it.item.body, editing = it.item.id == editingId)
    }

    fun rememberFailure(errorId: String, message: Message, retainedItems: List<ChatItem>) {
        failed.keys.retainAll(retainedItems.mapTo(HashSet()) { it.id })
        failed[errorId] = message
    }

    fun failedMessage(errorId: String?): Message? = errorId?.let(failed::get)

    fun clear() {
        clearPending()
        failed.clear()
    }

    private fun clearPending() {
        messages.clear()
        editingId = null
        immediateId = null
    }
}
