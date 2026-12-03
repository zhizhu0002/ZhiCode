package com.zhizhu.zhicode.compose.ui.core

import com.zhizhu.zhicode.compose.model.DiffLineKind
import com.zhizhu.zhicode.compose.model.parseDiffLines
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolOutputDiffParseTest {

    @Test
    fun `preserves header-like lines inside unified hunks`() {
        val rows = parseDiffLines(
            "--- a/notes.md\n+++ b/notes.md\n@@ -4,2 +4,2 @@\n--- old rule\n+++ new rule\n unchanged",
        )
        assertEquals(DiffLineKind.DEL, rows[3].kind)
        assertEquals("4", rows[3].lineNumber)
        assertEquals("-- old rule", rows[3].code)
        assertEquals(DiffLineKind.ADD, rows[4].kind)
        assertEquals("4", rows[4].lineNumber)
        assertEquals("++ new rule", rows[4].code)
        assertEquals("5", rows[5].lineNumber)
    }

    @Test
    fun `a final newline does not create a blank diff row`() {
        val rows = parseDiffLines("@@ -0,0 +1 @@\n+line\n")
        assertEquals(2, rows.size)
    }

    @Test
    fun `mixed context and multiple files use their own hunk ranges`() {
        val rows = parseDiffLines(
            "--- a/a\n+++ b/a\n@@ -0,0 +1 @@\n+created\n\n--- a/b\n+++ b/b\n@@ -14 +0,0 @@\n-deleted\n",
        )
        assertEquals(listOf("1", "14"), rows.filter { it.kind == DiffLineKind.ADD || it.kind == DiffLineKind.DEL }
            .map { it.lineNumber })
        assertEquals(4, rows.count { it.kind == DiffLineKind.META })
    }

    @Test
    fun `parses pi edit numbered diff with aligned gutter numbers and ellipsis`() {
        val piDiff = """
             10   val keep = 1
            -11   val oldVal = 2
            +11   val newVal = 3
                ...
            +25   val addedTail = true
        """.trimIndent()

        val rows = parseDiffLines(piDiff)
        assertEquals(5, rows.size)
        assertEquals(DiffLineKind.CONTEXT, rows[0].kind)
        assertEquals("10", rows[0].lineNumber)
        assertEquals("  val keep = 1", rows[0].code)

        assertEquals(DiffLineKind.DEL, rows[1].kind)
        assertEquals("11", rows[1].lineNumber)
        assertEquals('-', rows[1].marker)

        assertEquals(DiffLineKind.ADD, rows[2].kind)
        assertEquals("11", rows[2].lineNumber)
        assertEquals('+', rows[2].marker)

        assertEquals(DiffLineKind.ELLIPSIS, rows[3].kind)

        assertEquals(DiffLineKind.ADD, rows[4].kind)
        assertEquals("25", rows[4].lineNumber)
    }

    @Test
    fun `parses unified diff hunk headers and preserves plus-digit code inside hunks`() {
        val unified = """
            --- a/Calc.kt
            +++ b/Calc.kt
            @@ -12,2 +12,3 @@ fun calc() {
             val a = 1
            -val b = 2
            +100
            +val b = 3
        """.trimIndent()

        val rows = parseDiffLines(unified)
        assertEquals(7, rows.size)
        assertEquals(DiffLineKind.META, rows[0].kind)
        assertEquals(DiffLineKind.META, rows[1].kind)
        assertEquals(DiffLineKind.HUNK, rows[2].kind)
        assertEquals(DiffLineKind.CONTEXT, rows[3].kind)
        assertEquals("12", rows[3].lineNumber)
        assertEquals(DiffLineKind.DEL, rows[4].kind)
        assertEquals("13", rows[4].lineNumber)
        // hunk 内的 `+100` 是实际代码文本而非 Pi 行号
        assertEquals(DiffLineKind.ADD, rows[5].kind)
        assertEquals("13", rows[5].lineNumber)
        assertEquals("100", rows[5].code)
        assertEquals(DiffLineKind.ADD, rows[6].kind)
        assertEquals("14", rows[6].lineNumber)
        assertEquals("val b = 3", rows[6].code)
    }
}
