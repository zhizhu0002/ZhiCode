package com.termux.app.zhicode.api.workbuddy

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.GZIPOutputStream

/** WorkBuddy 请求体 Gzip 压缩与网关拒收自动回退明文缓存。 */
object WorkBuddyGzip {

    private const val MIN_BYTES = 1024
    private const val LEVEL = 1

    class Attempt<T>(val value: T, val status: Int, val errorBody: String = "") {
        val accepted: Boolean get() = status in 200..299
    }

    class Encoded(val bytes: ByteArray, val compressed: Boolean)

    private val refusing: MutableSet<WorkBuddyWire.Region> = mutableSetOf()

    fun <T> postChat(
        region: WorkBuddyWire.Region,
        body: String,
        onRefused: ((WorkBuddyWire.Region) -> Unit)? = null,
        send: (bytes: ByteArray, compressed: Boolean) -> Attempt<T>,
    ): Attempt<T> {
        val plain = body.toByteArray(Charsets.UTF_8)
        if (regionRefuses(region)) return send(plain, false)

        val encoded = encode(body)
        if (!encoded.compressed) return send(plain, false)

        val first = send(encoded.bytes, true)
        if (first.accepted || !looksLikeRejectedEncoding(first.status, first.errorBody)) {
            return first
        }

        noteCompressionRefused(region)
        onRefused?.invoke(region)
        return send(plain, false)
    }

    fun encode(text: String): Encoded {
        val raw = text.toByteArray(Charsets.UTF_8)
        if (raw.size < MIN_BYTES) return Encoded(raw, false)
        val deflated = runCatching {
            ByteArrayOutputStream(raw.size / 8 + 64).use { sink ->
                LeveledGzip(sink, 8192, LEVEL).use { gz -> gz.write(raw) }
                sink.toByteArray()
            }
        }.getOrNull() ?: return Encoded(raw, false)
        return if (deflated.size < raw.size) Encoded(deflated, true) else Encoded(raw, false)
    }

    fun looksLikeRejectedEncoding(status: Int, body: String): Boolean {
        if (status != 400 && status != 415 && status != 422) return false
        val payload = runCatching { JSONObject(body) }.getOrNull() ?: return true
        return !payload.has("code") && !payload.has("msg") && !payload.has("displayMsg")
    }

    fun regionRefuses(region: WorkBuddyWire.Region): Boolean = synchronized(refusing) { region in refusing }

    fun noteCompressionRefused(region: WorkBuddyWire.Region) {
        synchronized(refusing) { refusing += region }
    }

    internal fun resetForTest() {
        synchronized(refusing) { refusing.clear() }
    }

    private class LeveledGzip(out: OutputStream, size: Int, level: Int) : GZIPOutputStream(out, size) {
        init {
            def.setLevel(level)
        }
    }
}
