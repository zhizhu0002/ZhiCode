package com.zhizhu.zhicode.compose.ui.skin.m3e

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class M3eWorkspacePageTest {
    @Test
    fun `file selection toolbar works with navigation at the top or bottom`() {
        val workspace = File(
            "app/src/main/java/com/zhizhu/zhicode/compose/ui/skin/m3e/M3eWorkspacePage.kt",
        ).readText()
        val bottomBar = workspace.substringAfter("bottomBar = {").substringBefore(") { padding ->")
        val selection = bottomBar.indexOf("if (fileSelectionActive)")
        val toolbar = bottomBar.indexOf("M3eFileSelectionToolbar(")
        val navigation = bottomBar.indexOf("if (showBottomNavigation)")

        assertTrue(
            "文件多选工具栏必须独立于底部导航的开关",
            selection >= 0 && toolbar in (selection + 1) until navigation,
        )
    }
}
