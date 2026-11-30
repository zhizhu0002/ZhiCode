package com.zhizhu.zhicode

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RuntimeArchiveDownloadTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun retainsPartialBytesAndResumesAcrossInstallAttempts() {
        val archive = "完整的镜像内容".repeat(5).toByteArray()
        val cutoff = 13
        val firstRequest = AtomicBoolean(true)
        val online = AtomicBoolean(false)
        val resumedRange = AtomicReference<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/archive") { request ->
            request.use { exchange ->
                exchange.responseHeaders.set("Connection", "close")
                if (online.get()) {
                    resumedRange.set(exchange.requestHeaders.getFirst("Range"))
                    exchange.responseHeaders.set("Content-Range", "bytes $cutoff-${archive.lastIndex}/${archive.size}")
                    exchange.sendResponseHeaders(206, (archive.size - cutoff).toLong())
                    exchange.responseBody.write(archive, cutoff, archive.size - cutoff)
                } else if (firstRequest.compareAndSet(true, false)) {
                    exchange.sendResponseHeaders(200, archive.size.toLong())
                    exchange.responseBody.write(archive, 0, cutoff)
                } else {
                    exchange.sendResponseHeaders(503, -1)
                }
            }
        }
        server.start()
        try {
            val target = File(tmp.root, "rootfs.download")
            val url = "http://127.0.0.1:${server.address.port}/archive"
            val sha = MessageDigest.getInstance("SHA-256").digest(archive).joinToString("") { "%02x".format(it) }

            assertThrows(IOException::class.java) { RuntimeArchiveDownload.download(url, target, sha) { _, _ -> } }
            assertArrayEquals(archive.copyOf(cutoff), target.readBytes())
            online.set(true)
            RuntimeArchiveDownload.download(url, target, sha) { _, _ -> }

            assertEquals("bytes=$cutoff-", resumedRange.get())
            assertArrayEquals(archive, target.readBytes())
        } finally {
            server.stop(0)
        }
    }
}
