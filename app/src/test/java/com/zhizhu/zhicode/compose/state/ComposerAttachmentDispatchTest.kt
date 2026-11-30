package com.zhizhu.zhicode.compose.state

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerAttachmentDispatchTest {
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
