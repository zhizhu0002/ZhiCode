package com.zhizhu.zhicode.compose.data

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset

internal fun utf16BomCharset(bytes: ByteArray): Charset? = when {
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
    else -> null
}

internal fun decodeTextAttachment(bytes: ByteArray, truncated: Boolean = false): String? {
    fun decode(charset: Charset): String? {
        val input = ByteBuffer.wrap(bytes)
        val output = CharBuffer.allocate(bytes.size)
        val result = charset.newDecoder().decode(input, output, !truncated)
        if (result.isError) return null
        output.flip()
        return output.toString().takeUnless { '\u0000' in it }
    }
    val bom = utf16BomCharset(bytes)
    if (bom != null) return decode(bom)?.removePrefix("\uFEFF")
    if (0.toByte() in bytes) return null
    return (decode(Charsets.UTF_8) ?: decode(charset("GBK")))?.removePrefix("\uFEFF")
}

internal fun decodeNonBinaryText(bytes: ByteArray, charset: Charset): String? {
    if (charset == Charsets.UTF_16LE || charset == Charsets.UTF_16BE || charset == Charsets.UTF_16) {
        return String(bytes, charset).takeUnless { '\u0000' in it }
    }
    return if (0.toByte() in bytes) null else String(bytes, charset)
}
