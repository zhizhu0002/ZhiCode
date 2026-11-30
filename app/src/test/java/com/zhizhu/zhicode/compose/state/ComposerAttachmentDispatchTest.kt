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
        val dispatch = send.substringAfter("已发送（不等待回复）")
        val prepare = dispatch.indexOf("val promptWithTextAttachments = buildPromptWithTextAttachments(text)")
        val clear = dispatch.indexOf("clearAttachments()")

        assertTrue("清理附件之前应先生成请求内容", prepare in 0 until clear)
        assertTrue(dispatch.contains("startTurn(promptWithTextAttachments, imageBlocks)"))
    }
}
