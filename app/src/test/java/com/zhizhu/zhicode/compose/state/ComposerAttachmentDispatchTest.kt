package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.model.ChatAttachment
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ImageOrigin
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerAttachmentDispatchTest {
    @Test
    fun replayUsesOriginalPromptAndReloadsOnlyTheOriginalImage() {
        val origin = ImageOrigin("session-a", 4L, 1)
        val original = ChatItem(
            id = "old", kind = ChatKind.USER, body = "Read this",
            sentPrompt = "Read this\n\n<attached_context>original text</attached_context>",
            images = listOf(ChatImage("", "image/png", "original.png", origin)),
            attachments = listOf(ChatAttachment("old-file", "original.txt")),
        )
        val replay = replayMessage(original, "new") {
            assertEquals(origin, it)
            "YWJj"
        }
        assertEquals(original.sentPrompt, replay.prompt)
        assertEquals("new", replay.item.id)
        assertEquals(original.attachments, replay.item.attachments)
        assertEquals("YWJj", replay.images.getJSONObject(0).getJSONObject("source").getString("data"))
        assertTrue(replay.draftAttachments.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { replayMessage(original, "new") { "" } }
    }

    @Test
    fun replayRestoredHistoryKeepsThePersistedPromptIntact() {
        val prompt = "Read this\n\n<attached_context>original text</attached_context>"
        val item = ChatItem(id = "session-u-42", kind = ChatKind.USER, body = prompt)
        assertEquals(prompt, replayMessage(item, "new") { error("No images") }.prompt)
    }

    @Test
    fun capturesTextAttachmentBeforeClearingComposer() {
        val source = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .map { File(it, "com/zhizhu/zhicode/compose/state/WorkspaceViewModel.kt") }
            .first { it.isFile }
            .readText()
        val send = source.substringAfter("private fun sendInternal(")
            .substringBefore("private fun editAndResend(")
        val prepare = send.indexOf("buildPromptWithTextAttachments(text, draftAttachments)")
        val clear = send.indexOf("clearAttachments()")

        assertTrue("清理附件之前应先生成请求内容", prepare in 0 until clear)
        assertTrue(send.contains("startTurn(message.prompt, message.images, message.item.id)"))
    }
}
