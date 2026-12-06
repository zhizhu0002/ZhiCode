package com.zhizhu.zhicode.compose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TextAttachmentTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun readsGbkAndUtf16WithoutReplacementCharacters() {
        val file = tmp.newFile("notes.txt")
        file.writeBytes("中文".toByteArray(charset("GBK")))
        assertEquals("中文", FileBrowser.readTextForAttachment(file.path)?.text)
        file.writeBytes("\uFEFFhello 中文".toByteArray(Charsets.UTF_16LE))
        assertEquals("hello 中文", FileBrowser.readTextForAttachment(file.path)?.text)
        file.writeBytes(byteArrayOf(65, 0, 66))
        assertNull(FileBrowser.readTextForAttachment(file.path))
    }
    @Test
    fun boundedAttachmentDropsPartialCharacterAndMarksOnlyActualTruncation() {
        val limit = 256 * 1024
        val exact = checkNotNull(FileBrowser.readTextForAttachment("a".repeat(limit).byteInputStream()))
        assertFalse(exact.truncated)
        val large = checkNotNull(FileBrowser.readTextForAttachment(("a".repeat(limit - 1) + "中END").byteInputStream()))
        assertTrue(large.truncated)
        assertEquals("a".repeat(limit - 1), large.text)
    }
}
