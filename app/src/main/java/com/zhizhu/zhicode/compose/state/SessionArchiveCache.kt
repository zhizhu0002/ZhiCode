package com.zhizhu.zhicode.compose.state

import java.io.File

internal fun <T> withTemporarySessionArchive(cacheDir: File, operation: (File) -> T): T {
    val file = File.createTempFile("session-", ".jsonl.gz", cacheDir)
    try {
        return operation(file)
    } finally {
        file.delete()
    }
}
