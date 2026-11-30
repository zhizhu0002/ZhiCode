package com.zhizhu.zhicode.compose.state

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionDeleteFailureTest {
    @Test
    fun failedDeleteExitsBeforeResettingEngine() {
        val source = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .map { File(it, "com/zhizhu/zhicode/compose/state/WorkspaceViewModel.kt") }
            .first { it.isFile }
            .readText()
        val afterDelete = source.substringAfter("SessionReader.delete(id)")
            .substringBefore("private fun switchProjectPathInternal(")
        val onFailure = afterDelete.indexOf("if (!removed)")
        val reset = afterDelete.indexOf("engine.resetConversation()")

        assertTrue(onFailure in 0 until reset)
        assertTrue(afterDelete.substring(onFailure, reset).contains("return@launch"))
    }
}
