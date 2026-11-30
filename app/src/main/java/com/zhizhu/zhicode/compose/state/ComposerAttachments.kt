package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.Attachment

private const val TEXT_ATTACHMENT_LIMIT = 60_000

internal fun buildPromptWithTextAttachments(prompt: String, attachments: List<Attachment>): String {
    val texts = attachments.filter { !it.isImage && it.textBody != null }
    if (texts.isEmpty()) return prompt
    return buildString {
        append(prompt).append("\n\n<attached_context>")
        for (attachment in texts) {
            append("\n<attachment name=\"").append(attachment.label.replace("\"", "'")).append("\">\n")
            val body = attachment.textBody.orEmpty()
            append(if (body.length > TEXT_ATTACHMENT_LIMIT) body.take(TEXT_ATTACHMENT_LIMIT) + "\n[…attachment truncated…]" else body)
            append("\n</attachment>")
        }
        append("\n</attached_context>")
    }
}
