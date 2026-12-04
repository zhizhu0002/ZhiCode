package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnChangesTest {

    private fun assistantWithTools(id: String, vararg tools: ToolActivity): ChatItem = ChatItem(
        id = id,
        kind = ChatKind.ASSISTANT,
        blocks = tools.map { ChatBlock.Tool(id = it.id, activity = it) },
    )

    @Test
    fun `没有成功改动文件时返回 null`() {
        val readOnly = assistantWithTools(
            "a1",
            ToolActivity(id = "t1", toolName = "Read", displayName = "读取文件", summary = "Foo.kt", completed = true),
            ToolActivity(
                id = "t2",
                toolName = "Edit",
                displayName = "修改文件",
                summary = "Bar.kt",
                completed = true,
                failed = true,
                diff = "--- a/Bar.kt\n+++ b/Bar.kt\n@@ -1 +1 @@\n-a\n+b\n",
                additions = 1,
                deletions = 1,
            ),
        )
        assertNull(summarizeTurnChanges(listOf(readOnly)))
    }

    @Test
    fun `单文件工具与同文件多次编辑按路径归并并累加计数`() {
        val item1 = assistantWithTools(
            "a1",
            ToolActivity(
                id = "t1",
                toolName = "Write",
                displayName = "写入文件",
                summary = "src/Foo.kt",
                completed = true,
                additions = 2,
                deletions = 0,
                diff = "--- /dev/null\n+++ b/src/Foo.kt\n@@ -0,0 +1,2 @@\n+a\n+b\n",
            ),
        )
        val item2 = assistantWithTools(
            "a2",
            ToolActivity(
                id = "t2",
                toolName = "Edit",
                displayName = "修改文件",
                summary = "src/Foo.kt",
                completed = true,
                additions = 1,
                deletions = 1,
                diff = "--- a/src/Foo.kt\n+++ b/src/Foo.kt\n@@ -1 +1 @@\n-a\n+c\n",
            ),
        )

        val summary = summarizeTurnChanges(listOf(item1, item2))
        assertNotNull(summary)
        summary!!
        assertEquals(1, summary.fileCount)
        assertEquals(3, summary.totalAdditions)
        assertEquals(1, summary.totalDeletions)
        val file = summary.files.single()
        assertEquals("src/Foo.kt", file.path)
        assertEquals(listOf("t1", "t2"), file.toolIds)
        assertTrue(file.diff.contains("--- /dev/null"))
        assertTrue(file.diff.contains("--- a/src/Foo.kt"))
    }

    @Test
    fun `MultiEdit 拼接多文件 unified diff 时正确拆分各文件`() {
        val multiDiff = """
            --- a/app/A.kt
            +++ b/app/A.kt
            @@ -1 +1,2 @@
             keep
            +addA
            --- a/app/B.kt
            +++ /dev/null
            @@ -1,2 +0,0 @@
            -oldB1
            -oldB2
        """.trimIndent()
        val item = assistantWithTools(
            "a1",
            ToolActivity(
                id = "t1",
                toolName = "MultiEdit",
                displayName = "修改文件",
                summary = "app/A.kt · 2 edits",
                completed = true,
                additions = 1,
                deletions = 2,
                diff = multiDiff,
            ),
        )

        val summary = summarizeTurnChanges(listOf(item))!!
        assertEquals(2, summary.fileCount)
        assertEquals(1, summary.totalAdditions)
        assertEquals(2, summary.totalDeletions)
        assertEquals("app/A.kt", summary.files[0].path)
        assertEquals(1, summary.files[0].additions)
        assertEquals(0, summary.files[0].deletions)
        assertEquals("app/B.kt", summary.files[1].path)
        assertEquals(0, summary.files[1].additions)
        assertEquals(2, summary.files[1].deletions)
    }

    @Test
    fun `Pi 编号行格式与截断历史标记能正确提取路径和补全标记`() {
        val piEdit = ToolActivity(
            id = "t-pi",
            toolName = "edit",
            displayName = "修改文件",
            summary = "dir with space/My File.kt",
            completed = true,
            additions = 2,
            deletions = 1,
            diff = "- 1 old\n+ 1 new1\n+ 2 new2",
        )
        val truncatedHistory = ToolActivity(
            id = "t-hist",
            toolName = "Write",
            displayName = "写入文件",
            summary = "Large.txt",
            completed = true,
            additions = 500,
            deletions = 0,
            diff = "",
        )

        val summary = summarizeTurnChanges(listOf(assistantWithTools("a1", piEdit, truncatedHistory)))!!
        assertEquals(2, summary.fileCount)
        assertEquals("dir with space/My File.kt", summary.files[0].path)
        assertEquals("Large.txt", summary.files[1].path)
        assertTrue(summary.files[1].needsFullDiff)
        assertEquals(502, summary.totalAdditions)
        assertEquals(1, summary.totalDeletions)
    }
}
