package com.zhizhu.zhicode.compose.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EditorExternalChangesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun keepsExternalChangesEvenWhenSizeAndTimestampMatch() {
        val file = tmp.newFile("code.kt")
        file.writeText("val x = 1")
        val opened = EditorFileIo.load(file.path)
        val timestamp = file.lastModified()

        file.writeText("val x = 2")
        check(file.setLastModified(timestamp))
        val saved = EditorFileIo.saveChecked(file.path, "val x = 3", opened.charsetName, opened.contentHash)

        assertNotNull(saved.error)
        assertEquals("val x = 2", file.readText())
        assertNull(saved.contentHash)
    }

    @Test
    fun updatesVersionAfterEachSave() {
        val file = tmp.newFile("counter.kt")
        file.writeText("val x = 1")
        val opened = EditorFileIo.load(file.path)
        val first = EditorFileIo.saveChecked(file.path, "val x = 2", opened.charsetName, opened.contentHash)
        val second = EditorFileIo.saveChecked(file.path, "val x = 3", opened.charsetName, checkNotNull(first.contentHash))

        assertNull(first.error)
        assertNull(second.error)
        assertEquals("val x = 3", file.readText())
    }
}
