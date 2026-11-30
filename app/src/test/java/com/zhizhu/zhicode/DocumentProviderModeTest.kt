package com.zhizhu.zhicode

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentProviderModeTest {
    @Test
    fun openDescriptorDelegatesModeParsingToAndroid() {
        val source = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .map { File(it, "com/zhizhu/zhicode/ZhiDocumentsProvider.kt") }
            .first { it.isFile }
            .readText()
        val open = source.substringAfter("private fun openDescriptor(").substringBefore("override fun createDocument(")

        assertTrue(open.contains("ParcelFileDescriptor.parseMode("))
        assertTrue(open.contains("ParcelFileDescriptor.open(file, flags)"))
    }
}
