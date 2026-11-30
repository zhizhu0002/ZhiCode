package com.zhizhu.zhicode.compose.data

import java.nio.charset.Charset

internal fun utf16BomCharset(bytes: ByteArray): Charset? = when {
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
    else -> null
}

internal fun decodeNonBinaryText(bytes: ByteArray, charset: Charset): String? {
    if (charset == Charsets.UTF_16LE || charset == Charsets.UTF_16BE || charset == Charsets.UTF_16) {
        return String(bytes, charset).takeUnless { '\u0000' in it }
    }
    return if (0.toByte() in bytes) null else String(bytes, charset)
}
