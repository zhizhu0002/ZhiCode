package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.ui.core.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamingMarkdownIncrementalTest {

    @Test
    fun `incremental prefix parsing matches full parse and resets cleanly`() {
        val parser = StreamingMarkdownParser()
        val p1 = "## 第一段标题\n\n这是已经完结的第一段内容。"
        val p2 = "$p1\n\n```kotlin\nval x = 1\n```\n"
        val p3 = "$p2\n第三段结论"

        assertEquals(parseMarkdown(p1), parser.parseIncremental(p1))
        assertEquals(parseMarkdown(p2), parser.parseIncremental(p2))
        assertEquals(parseMarkdown(p3), parser.parseIncremental(p3))

        parser.reset()
        val other = "全新内容"
        assertEquals(parseMarkdown(other), parser.parseIncremental(other, freezePrefix = false))
    }
}
