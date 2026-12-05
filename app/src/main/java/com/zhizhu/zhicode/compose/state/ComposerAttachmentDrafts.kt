package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.Attachment

internal class ComposerAttachmentDrafts {
    class Draft internal constructor() {
        var attachments: List<Attachment> = emptyList()
        var discarded = false
            private set

        fun discard(): List<Attachment> = attachments.also {
            discarded = true
            attachments = emptyList()
        }
    }

    private val drafts = mutableMapOf<String, Draft>()

    fun forSession(id: String): Draft = drafts.getOrPut(id, ::Draft)

    fun adopt(id: String) {
        drafts.remove("")?.let { drafts[id] = it }
    }

    fun discard(id: String): List<Attachment> = drafts.remove(id)?.discard().orEmpty()
}
