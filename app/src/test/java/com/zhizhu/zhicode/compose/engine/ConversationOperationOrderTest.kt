package com.zhizhu.zhicode.compose.engine

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationOperationOrderTest {
    @Test
    fun firstPromptCannotOvertakeConversationReset() {
        val source = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .map { File(it, "com/zhizhu/zhicode/compose/engine/ZhiEngineController.kt") }
            .first { it.isFile }
            .readText()
        val send = source.substringAfter("fun sendPrompt(").substringBefore("fun cancel(")
        val reset = source.substringAfter("fun resetConversation(").substringBefore("fun shutdown(")

        val submit = send.indexOf("engineOps.execute")
        val prompt = send.indexOf("pi().sendPrompt(")
        assertTrue("首条消息与会话重置必须进入同一执行队列", submit in 0 until prompt)
        assertTrue(reset.contains("engineOps.execute"))
        assertFalse("提交新消息后也必须执行此前排队的重置", reset.contains("generation != genAtSubmit"))
    }
}
