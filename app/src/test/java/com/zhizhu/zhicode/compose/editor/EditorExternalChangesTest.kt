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
        val saved = EditorFileIo.saveChecked(file.path, "val x = 3", opened.charsetName, opened.contentHash, opened.target)

        assertNotNull(saved.error)
        assertEquals("val x = 2", file.readText())
        assertNull(saved.contentHash)
    }

    @Test
    fun savesThroughSymlinkWithoutReplacingIt() {
        val target = tmp.newFile("original.txt")
        target.writeText("before")
        val link = target.toPath().resolveSibling("link.txt")
        java.nio.file.Files.createSymbolicLink(link, target.toPath().fileName)
        val opened = EditorFileIo.load(link.toString())

        val result = EditorFileIo.saveChecked(link.toString(), "after", opened.charsetName, opened.contentHash, opened.target)

        assertNull(result.error)
        org.junit.Assert.assertTrue(java.nio.file.Files.isSymbolicLink(link))
        assertEquals("after", target.readText())
    }

    @Test
    fun rejectsLinkRetargetedToAnotherFileWithIdenticalContents() {
        val first = tmp.newFile("first.txt").apply { writeText("before") }
        val second = tmp.newFile("second.txt").apply { writeText("before") }
        val link = first.toPath().resolveSibling("link.txt")
        java.nio.file.Files.createSymbolicLink(link, first.toPath().fileName)
        val opened = EditorFileIo.load(link.toString())
        java.nio.file.Files.delete(link)
        java.nio.file.Files.createSymbolicLink(link, second.toPath().fileName)

        val result = EditorFileIo.saveChecked(link.toString(), "after", opened.charsetName, opened.contentHash, opened.target)

        assertNotNull(result.error)
        assertEquals("before", first.readText())
        assertEquals("before", second.readText())
        assertEquals(second.toPath().fileName, java.nio.file.Files.readSymbolicLink(link))
    }

    @Test
    fun updatesVersionAfterEachSave() {
        val file = tmp.newFile("counter.kt")
        file.writeText("val x = 1")
        val opened = EditorFileIo.load(file.path)
        val first = EditorFileIo.saveChecked(file.path, "val x = 2", opened.charsetName, opened.contentHash, opened.target)
        val second = EditorFileIo.saveChecked(file.path, "val x = 3", opened.charsetName, checkNotNull(first.contentHash), opened.target)

        assertNull(first.error)
        assertNull(second.error)
        assertEquals("val x = 3", file.readText())
    }
}
