package com.zhizhu.zhicode

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal object RuntimeArchiveDownload {
    private const val MAX_ATTEMPTS = 3
    private val range = Regex("bytes (\\d+)-(\\d+)/(\\d+)")

    fun download(url: String, target: File, expectedSha: String, onBytes: (Long, Long) -> Unit) {
        val source = "$expectedSha\n$url"
        val metadata = metadataFile(target)
        if (!metadata.isFile || metadata.readText() != source) {
            removePartial(target)
            metadata.writeText(source)
        }
        if (target.isFile && sha256(target).equals(expectedSha, ignoreCase = true)) {
            onBytes(target.length(), target.length())
            return
        }
        var lastError: IOException? = null
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                transfer(url, target, onBytes)
                lastError = null
                break
            } catch (failure: IOException) {
                lastError = failure
            }
        }
        lastError?.let { throw it }
        val actualSha = sha256(target)
        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
            removePartial(target)
            throw IOException("Ubuntu 24.04 镜像 SHA-256 校验失败（$actualSha != $expectedSha）")
        }
    }

    fun discard(target: File) {
        target.delete()
        metadataFile(target).delete()
    }

    private fun metadataFile(target: File) = File(target.parentFile, "${target.name}.source")

    private fun transfer(url: String, target: File, onBytes: (Long, Long) -> Unit) {
        val offset = target.length()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ZhiCode")
            setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
        }
        try {
            val code = conn.responseCode
            if (code == 416 && offset > 0L) {
                removePartial(target)
                throw IOException("镜像续传位置已失效")
            }
            val append = code == HttpURLConnection.HTTP_PARTIAL
            val total = when (code) {
                HttpURLConnection.HTTP_OK -> conn.contentLengthLong
                HttpURLConnection.HTTP_PARTIAL -> validateRange(conn, offset)
                else -> throw IOException("下载失败 HTTP $code")
            }
            var downloaded = if (append) offset else 0L
            var lastReport = downloaded
            onBytes(downloaded, total)
            conn.inputStream.use { input ->
                FileOutputStream(target, append).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                        downloaded += count
                        if (downloaded - lastReport >= 512 * 1024) {
                            lastReport = downloaded
                            onBytes(downloaded, total)
                        }
                    }
                }
            }
            if (total > 0L && downloaded != total) {
                if (downloaded > total) removePartial(target)
                throw IOException("下载未完成（$downloaded / $total 字节）")
            }
            onBytes(downloaded, total)
        } finally {
            conn.disconnect()
        }
    }

    private fun validateRange(conn: HttpURLConnection, offset: Long): Long {
        val match = range.matchEntire(conn.getHeaderField("Content-Range").orEmpty())
            ?: throw IOException("镜像续传响应缺少有效范围")
        val (start, end, size) = match.destructured
        val first = start.toLongOrNull()
        val last = end.toLongOrNull()
        val total = size.toLongOrNull()
        if (offset <= 0 || first != offset || last == null || total == null || last < offset || last >= total) {
            throw IOException("镜像续传范围与本地文件不一致")
        }
        val length = conn.contentLengthLong
        if (length >= 0 && length != last - offset + 1) throw IOException("镜像续传长度不一致")
        return total
    }

    private fun removePartial(target: File) {
        if (target.exists() && !target.delete()) throw IOException("无法清理过期镜像下载：$target")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
