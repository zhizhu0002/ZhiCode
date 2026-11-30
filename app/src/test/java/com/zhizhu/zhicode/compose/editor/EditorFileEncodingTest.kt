package com.zhizhu.zhicode.compose.editor

import com.zhizhu.zhicode.compose.data.FileBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EditorFileEncodingTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun opensUtf16WithBomAndPreservesItWhenSaving() {
        val file = tmp.newFile("script.txt")
        file.writeBytes("\uFEFFecho 你好".toByteArray(Charsets.UTF_16LE))

        val opened = EditorFileIo.load(file.path)

        assertEquals("UTF-16LE", opened.charsetName)
        assertEquals("echo 你好", opened.content.toString().removePrefix("\uFEFF"))
        val saved = EditorFileIo.saveChecked(file.path, opened.content.toString(), opened.charsetName, opened.contentHash)
        assertEquals(null, saved.error)
        assertEquals("\uFEFFecho 你好", file.readBytes().toString(Charsets.UTF_16LE))
        assertEquals("echo 你好", FileBrowser.read(file.path).content.removePrefix("\uFEFF"))
    }

    @Test
    fun opensExplicitUtf16WithoutBomAndRejectsBinaryByDefault() {
        val file = tmp.newFile("legacy.txt")
        file.writeBytes("hello".toByteArray(Charsets.UTF_16BE))

        assertThrows(EditorFileIo.Failure::class.java) { EditorFileIo.load(file.path) }
        assertEquals("hello", EditorFileIo.load(file.path, "UTF-16BE").content.toString())
    }
}
