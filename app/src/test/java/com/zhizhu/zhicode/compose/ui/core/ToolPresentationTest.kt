package com.zhizhu.zhicode.compose.ui.core

import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.closeUnfinishedTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolPresentationTest {
    private val edit = ToolActivity(
        id = "edit-1",
        toolName = "edit",
        displayName = "修改文件",
        completed = true,
        kind = ToolKind.EDIT,
    )

    @Test
    fun `inline and duplicate diffs each render only once`() {
        val diff = "-15 old\n+15 new"
        val expected = ToolOutputSections(diff, "")
        assertEquals(expected, toolOutputSections(edit.copy(output = diff)))
        assertEquals(expected, toolOutputSections(edit.copy(diff = diff, output = "$diff\n")))
    }

    @Test
    fun `preserves separate output even when the diagnostic is short`() {
        val diff = "-15 old\n+15 new"
        val message = "文件已修改，但格式化失败"
        assertEquals(ToolOutputSections(diff, message), toolOutputSections(edit.copy(diff = diff, output = message)))
    }

    @Test
    fun `line prefixes in failed and running results stay in plain output`() {
        val message = "-15 old\n+15 new"
        val expected = ToolOutputSections("", message)
        assertEquals(expected, toolOutputSections(edit.copy(failed = true, output = message)))
        assertEquals(expected, toolOutputSections(edit.copy(completed = false, output = message)))
    }

    @Test
    fun `an interrupted turn settles pending tools without claiming estimated changes`() {
        val pending = edit.copy(
            id = "pending",
            completed = false,
            additions = 3,
            deletions = 2,
            awaitingPermission = true,
            streamingArgs = true,
        )
        val item = ChatItem(
            id = "turn",
            kind = ChatKind.ASSISTANT,
            blocks = listOf(ChatBlock.Tool(edit.id, edit), ChatBlock.Tool(pending.id, pending)),
        ).closeUnfinishedTools("工具在返回结果前结束。")

        assertEquals(edit, item.findTool(edit.id))
        val settled = requireNotNull(item.findTool(pending.id))
        assertTrue(settled.completed && settled.failed)
        assertFalse(settled.streamingArgs || settled.awaitingPermission)
        assertEquals(0, settled.additions)
        assertEquals(0, settled.deletions)
        assertEquals(ToolStatusRegion.COLLAPSED, toolStatusRegion(settled))
    }

    @Test
    fun `a command that exited without output still displays the exit code`() {
        val activity = ToolActivity(
            id = "call-1",
            toolName = "bash",
            displayName = "bash",
            completed = true,
            failed = true,
            exitCode = 7,
            kind = ToolKind.COMMAND,
        )
        assertEquals("退出码 7", compactToolSummary(activity))
        assertEquals(ToolStatusRegion.COLLAPSED, toolStatusRegion(activity))
    }

    @Test
    fun `a successful command without output displays its exit code`() {
        val activity = edit.copy(toolName = "AndroidShell", kind = ToolKind.COMMAND, exitCode = 0, command = "true")
        assertEquals("退出码 0 · 无输出", compactToolSummary(activity))
        assertEquals(ToolStatusRegion.COLLAPSED, toolStatusRegion(activity))
        assertFalse(activity.hasDetails)
    }

    @Test
    fun `short command output is visible before expansion and kept in details`() {
        val activity = edit.copy(
            toolName = "bash",
            kind = ToolKind.COMMAND,
            exitCode = 0,
            command = "pwd",
            output = "/root/project\n",
        )
        assertEquals("/root/project · 点按展开", compactToolSummary(activity))
        assertTrue(activity.hasDetails)
        val expanded = activity.copy(expanded = true)
        assertEquals(ToolStatusRegion.EXPANDED, toolStatusRegion(expanded))
        assertEquals(ToolOutputSections("", "/root/project\n"), toolOutputSections(expanded))
    }
}
