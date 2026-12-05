package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.Attachment

internal const val TEXT_ATTACHMENT_LIMIT = 60_000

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
