package com.zhizhu.zhicode.compose.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class SessionArchiveCacheTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun removesBothTemporaryArchivesWhenAnOperationThrows() {
        val dir = tmp.newFolder()
        assertThrows(IOException::class.java) {
            withTemporarySessionArchive(dir) { first ->
                first.writeText("partial")
                withTemporarySessionArchive(dir) { second ->
                    assertNotEquals(first, second)
                    throw IOException("write failed")
                }
            }
        }
        assertEquals(emptyList<String>(), dir.list().orEmpty().toList())
    }
}
