package com.zhizhu.zhicode.compose.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeMotionTest {

    private val uiRoot = listOf(File("app/src/main/java"), File("src/main/java"))
        .map { File(it, "com/zhizhu/zhicode/compose") }
        .first { it.isDirectory }

    @Test
    fun fixedBottomBarIsReservedByBothScaffolds() {
        for (page in listOf("m3e/M3eWorkspacePage.kt", "miuix/WorkspacePage.kt")) {
            val source = File(uiRoot, "ui/skin/$page").readText()
            assertFalse(page, source.contains(".padding(bottom = bottomInset)"))
            assertTrue(page, source.contains("LocalBottomBarInset provides bottomInset"))
            assertFalse(page, source.contains("navBarHideOnVerticalDrag"))
        }
        for (consumer in listOf(
            "m3e/M3eChatContent.kt",
            "miuix/ChatPage.kt",
            "m3e/M3eFilesPage.kt",
            "miuix/FilesPage.kt",
            "m3e/M3eWorkspaceContentPages.kt",
            "miuix/TerminalPage.kt",
        )) {
            val source = File(uiRoot, "ui/skin/$consumer").readText()
            assertTrue(consumer, source.contains("LocalBottomBarInset"))
        }
    }

    @Test
    fun syncInsets_recoversWhenDialogStoleImeControlMidAnimation() {
        val state = ImeMotionState()
        state.applyInsets(rawIme = 1085, nav = 0)
        assertTrue(state.imeVisible)
        assertEquals(1085, state.imeBottomPx)
        assertEquals(1085, state.settledLiftPx)

        // 模拟隐藏动画刚准备、尚未收到 onEnd 时弹窗抢走 IME 控制权后键盘消失。
        state.markImeAnimationPrepared()
        state.applyInsets(rawIme = 0, nav = 0)
        assertTrue("未同步动画计数前仍保持 imeVisible=true 导致悬空", state.imeVisible)
        assertEquals(1085, state.settledLiftPx)

        state.syncInsets(rawIme = 0, nav = 0)

        assertFalse(state.imeVisible)
        assertEquals(0, state.imeBottomPx)
        assertEquals(0, state.currentLiftPx)
        assertEquals(0, state.settledLiftPx)

        // 同步清掉残留动画计数后，后续常规 applyInsets 也能正常生效。
        state.applyInsets(rawIme = 900, nav = 0)
        assertTrue(state.imeVisible)
        assertEquals(900, state.settledLiftPx)
    }

    @Test
    fun contextDialogTrigger_hidesKeyboardAndResyncsOnWindowFocusReturn() {
        val m3eComposer = File(uiRoot, "ui/skin/m3e/M3eComposer.kt").readText()
        val miuixComposer = File(uiRoot, "ui/skin/miuix/composer/Composer.kt").readText()
        val mainActivity = File(uiRoot, "MainActivity.kt").readText()

        assertTrue("M3eComposer 需等待键盘收起后再展示上下文弹窗", m3eComposer.contains("rememberDialogOpenAfterIme("))
        assertTrue("Composer 需等待键盘收起后再展示上下文弹窗", miuixComposer.contains("rememberDialogOpenAfterIme("))
        assertTrue("MainActivity 需在窗口重新获焦时同步 IME insets", mainActivity.contains("onWindowFocusChanged"))
    }
}
