package com.zhizhu.zhicode.compose.editor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EditorCharsetReloadTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun reopeningSameFileKeepsUnsavedContent() = runBlocking {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        val editor = EditorViewModel(scope)
        val file = tmp.newFile("recreated.txt").apply { writeText("original") }
        try {
            editor.load(file.path)
            val initial = withTimeout(5000) { editor.state.first { !it.loading } }
            initial.content!!.insert(0, 0, "unsaved ")
            editor.markDirty()
            editor.load(file.path)
            val reopened = withTimeout(5000) { editor.state.first { !it.loading } }
            assertSame(initial.content, reopened.content)
            assertEquals("unsaved original", reopened.content.toString())
            assertTrue(reopened.dirty)
            assertEquals("original", file.readText())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun changingEncodingKeepsEditsUntilTheUserConfirms() = runBlocking {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        val editor = EditorViewModel(scope)
        val file = tmp.newFile("test.txt").apply { writeText("ordinary text") }
        try {
            editor.load(file.path)
            val initial = withTimeout(5000) { editor.state.first { !it.loading } }
            editor.markDirty()
            editor.reload("GBK")

            assertSame(initial.content, editor.state.value.content)
            assertEquals("GBK", editor.state.value.pendingCharset)
            assertTrue(editor.state.value.dirty)

            editor.cancelExitConfirm()
            assertNull(editor.state.value.pendingCharset)
            assertTrue(editor.state.value.dirty)

            editor.reload("GBK")
            editor.completeExitOrReload { error("重读时不应退出编辑器") }
            val loaded = withTimeout(5000) { editor.state.first { !it.loading && it.charsetName == "GBK" } }
            assertFalse(loaded.dirty)
            assertEquals("ordinary text", loaded.content.toString())
        } finally {
            scope.cancel()
        }
    }
}
