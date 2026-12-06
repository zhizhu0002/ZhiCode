package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ImageOrigin
import org.json.JSONArray
import org.json.JSONObject

internal const val TEXT_ATTACHMENT_LIMIT = 60_000

internal fun replayMessage(item: ChatItem, newId: String, loadImage: (ImageOrigin) -> String): ComposerQueue.Message {
    require(item.kind == ChatKind.USER) { "这条消息没有可重发的内容" }
    val prompt = item.sentPrompt ?: item.body
    val images = item.images.map { image ->
        val data = image.data.ifEmpty { image.origin?.let(loadImage).orEmpty() }
        require(data.isNotEmpty()) { "无法读取原消息的图片" }
        image.copy(data = data, origin = null)
    }
    require(prompt.isNotBlank() || images.isNotEmpty()) { "这条消息没有可重发的内容" }
    require(item.attachments.isEmpty() || item.sentPrompt != null) { "无法读取原消息的文本附件" }
    val blocks = JSONArray()
    for (image in images) {
        blocks.put(JSONObject().put("type", "image").put("name", image.name).put(
            "source",
            JSONObject().put("type", "base64").put("media_type", image.mimeType).put("data", image.data),
        ))
    }
    return ComposerQueue.Message(item.copy(id = newId, images = images, quietContext = false), prompt, blocks)
}

internal fun buildPromptWithTextAttachments(prompt: String, attachments: List<Attachment>): String {
    val texts = attachments.filter { !it.isImage && it.textBody != null }
    if (texts.isEmpty()) return prompt
    return buildString {
        append(prompt).append("\n\n<attached_context>")
        for (attachment in texts) {
            append("\n<attachment name=\"").append(attachment.label.replace("\"", "'")).append("\">\n")
            val body = attachment.textBody.orEmpty()
            val end = TEXT_ATTACHMENT_LIMIT.coerceAtMost(body.length)
            val safeEnd = if (end < body.length && end > 0 && body[end - 1].isHighSurrogate()) end - 1 else end
            append(body, 0, safeEnd)
            if (attachment.textTruncated || safeEnd < body.length) append("\n[…attachment truncated…]")
            append("\n</attachment>")
        }
        append("\n</attached_context>")
    }
}
