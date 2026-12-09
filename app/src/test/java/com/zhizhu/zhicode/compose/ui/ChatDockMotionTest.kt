package com.zhizhu.zhicode.compose.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDockMotionTest {
    private val uiRoot = listOf(File("app/src/main/java"), File("src/main/java"))
        .map { File(it, "com/zhizhu/zhicode/compose/ui") }
        .first { it.isDirectory }

    @Test
    fun `两套皮肤的悬浮卡片使用带占位高度的进出场动画`() {
        for (path in listOf("skin/miuix/ChatPage.kt", "skin/m3e/M3eChatContent.kt")) {
            val page = uiRoot.resolve(path).readText()
            for (visibility in listOf("floating", "state.planApproval != null", "state.dockQuestion != null")) {
                assertTrue("$path: $visibility", page.contains("ChatDockVisibility($visibility)"))
            }
        }

        val messageBar = uiRoot.resolve("MessageBar.kt").readText()
        assertTrue(messageBar.contains("ChatDockVisibility(message != null)"))

        val motion = uiRoot.resolve("chat/ChatDockMotion.kt").readText()
        assertTrue(motion.contains("expandVertically(motion.sizeSpec, expandFrom = Alignment.Top)"))
        assertTrue(motion.contains("shrinkVertically(motion.sizeExitSpec, shrinkTowards = Alignment.Top)"))
        assertTrue(motion.contains(".animateContentSize(motion.sizeSpec)"))
    }
}
