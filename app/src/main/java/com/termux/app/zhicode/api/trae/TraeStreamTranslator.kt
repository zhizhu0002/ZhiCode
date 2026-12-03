package com.termux.app.zhicode.api.trae

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/** Trae SSE 事件解码与 OpenAI Chat Completion 响应/流转换器。 */
internal object TraeStreamTranslator {

    data class SseEvent(val event: String, val dataRaw: String, val json: JSONObject?)

    sealed class FirstOutcome {
        data class Error(val code: String, val message: String) : FirstOutcome()
        data class Ready(val pending: List<Part>, val iterator: Iterator<Part>) : FirstOutcome()
    }

    sealed class Part {
        data class Text(val value: String) : Part()
        data class Reasoning(val value: String) : Part()
        data class ToolCall(val id: String, val name: String, val arguments: String) : Part()
        data class Usage(val json: JSONObject) : Part()
        data class Finish(val reason: String) : Part()
        data class Error(val code: String, val message: String) : Part()
    }

    private val answerEvents = setOf("", "output", "message", "delta", "content", "text", "answer", "chunk", "output_delta", "message_delta")
    private val progressPrefix = Regex("^(Building prompt:|Completed building prompt)")

    fun readParts(stream: InputStream): Sequence<Part> = sequence {
        val reader = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8))
        val textTools = TextTools()
        val nativeCalls = NativeCalls()
        val thoughts = Thoughts()
        var finish = ""

        for (ev in parseSseEvents(reader)) {
            if (ev.dataRaw == "[DONE]") break
            val evName = normalizeEventName(ev.event)
            val d = ev.json ?: JSONObject()

            val rawCode = d.opt("code")?.takeIf { it != JSONObject.NULL }?.toString()?.trim().orEmpty()
            val hasNonZeroCode = rawCode.isNotEmpty() && rawCode != "0"
            if (evName == "error" || (evName != "output" && hasNonZeroCode &&
                    d.optString("message").isNotEmpty() && !d.has("response") && !d.has("content"))
            ) {
                val (code, msg) = TraeWire.parseError(ev.dataRaw)
                yield(Part.Error(code, msg.ifEmpty { "Trae 返回错误" }))
                return@sequence
            }

            if (evName == "token_usage") {
                mapUsage(d.optJSONObject("usage") ?: d)?.let { yield(Part.Usage(it)) }
                continue
            }
            if (evName == "done" || evName == "response_done" || evName == "stream_done") {
                mapUsage(d.optJSONObject("usage"))?.let { yield(Part.Usage(it)) }
                finish = mapFinish(d).ifEmpty { finish }
                break
            }
            if (evName !in answerEvents) continue

            val delta = d.optJSONObject("delta")
            val said = listOf(
                d.optString("reasoning_content"),
                d.optString("reasoning"),
                delta?.optString("reasoning_content").orEmpty(),
                delta?.optString("reasoning").orEmpty(),
            ).firstOrNull { it.isNotEmpty() }.orEmpty()
            if (said.isNotEmpty()) {
                val r = thoughts.add(said)
                if (r.isNotEmpty()) yield(Part.Reasoning(r))
            }

            var text = when {
                d.opt("response") is String -> d.optString("response")
                d.opt("content") is String -> d.optString("content")
                delta != null && delta.opt("content") is String -> delta.optString("content")
                d.opt("delta") is String -> d.optString("delta")
                else -> ""
            }
            if (progressPrefix.containsMatchIn(text)) text = ""
            if (text.isNotEmpty()) {
                for (p in textTools.push(text, end = false)) {
                    if (p is Part.Reasoning) {
                        val dedup = thoughts.add(p.value)
                        if (dedup.isNotEmpty()) yield(Part.Reasoning(dedup))
                    } else {
                        yield(p)
                    }
                }
            }

            val tcs = d.optJSONArray("tool_calls")
            if (tcs != null) {
                for (i in 0 until tcs.length()) {
                    tcs.optJSONObject(i)?.let { nativeCalls.push(it) }
                }
            }
            mapUsage(d.optJSONObject("usage"))?.let { yield(Part.Usage(it)) }
            finish = mapFinish(d).ifEmpty { finish }
        }

        for (p in textTools.push("", end = true)) {
            if (p is Part.Reasoning) {
                val dedup = thoughts.add(p.value)
                if (dedup.isNotEmpty()) yield(Part.Reasoning(dedup))
            } else {
                yield(p)
            }
        }
        for (c in nativeCalls.take()) yield(c)
        if (finish.isNotEmpty()) yield(Part.Finish(finish))
    }

    fun probeFirst(stream: InputStream): FirstOutcome {
        val iterator = readParts(stream).iterator()
        val pending = mutableListOf<Part>()
        while (iterator.hasNext()) {
            val part = iterator.next()
            if (part is Part.Error && pending.all { it is Part.Usage }) {
                return FirstOutcome.Error(part.code, part.message)
            }
            pending += part
            if (part !is Part.Usage) {
                return FirstOutcome.Ready(pending, iterator)
            }
        }
        return FirstOutcome.Ready(pending, iterator)
    }

    fun writeOpenAiResponse(
        output: OutputStream,
        model: String,
        streamResponse: Boolean,
        pending: List<Part>,
        iterator: Iterator<Part>,
    ) {
        val chatId = "chatcmpl-${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val created = System.currentTimeMillis() / 1000L
        if (!streamResponse) {
            val body = collectSingleCompletion(chatId, created, model, pending, iterator)
            val bytes = body.toString().toByteArray(StandardCharsets.UTF_8)
            val head = (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: application/json; charset=utf-8\r\n" +
                    "Content-Length: ${bytes.size}\r\n" +
                    "Connection: close\r\n" +
                    "\r\n"
                ).toByteArray(StandardCharsets.US_ASCII)
            output.write(head)
            output.write(bytes)
            output.flush()
            return
        }

        output.write(
            (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/event-stream; charset=utf-8\r\n" +
                    "Cache-Control: no-cache\r\n" +
                    "Connection: close\r\n" +
                    "\r\n"
                ).toByteArray(StandardCharsets.US_ASCII),
        )
        output.flush()

        var sentRole = false
        var toolIndex = 0
        var hasCalls = false
        var finish = ""
        var usage: JSONObject? = null

        fun emitChunk(delta: JSONObject?, finishReason: String?, chunkUsage: JSONObject? = null) {
            val choice = JSONObject().put("index", 0)
            if (delta != null) choice.put("delta", delta)
            else choice.put("delta", JSONObject())
            choice.put("finish_reason", finishReason ?: JSONObject.NULL)
            val chunk = JSONObject().apply {
                put("id", chatId)
                put("object", "chat.completion.chunk")
                put("created", created)
                put("model", model)
                put("choices", JSONArray().put(choice))
                if (chunkUsage != null) put("usage", chunkUsage)
            }
            output.write("data: $chunk\n\n".toByteArray(StandardCharsets.UTF_8))
            output.flush()
        }

        fun consumePart(part: Part) {
            when (part) {
                is Part.Reasoning -> {
                    val delta = JSONObject().apply {
                        if (!sentRole) {
                            put("role", "assistant")
                            sentRole = true
                        }
                        put("reasoning_content", part.value)
                    }
                    emitChunk(delta, null)
                }
                is Part.Text -> {
                    val delta = JSONObject().apply {
                        if (!sentRole) {
                            put("role", "assistant")
                            sentRole = true
                        }
                        put("content", part.value)
                    }
                    emitChunk(delta, null)
                }
                is Part.ToolCall -> {
                    hasCalls = true
                    val tc = JSONObject().apply {
                        put("index", toolIndex++)
                        put("id", part.id)
                        put("type", "function")
                        put("function", JSONObject().put("name", part.name).put("arguments", part.arguments))
                    }
                    val delta = JSONObject().apply {
                        if (!sentRole) {
                            put("role", "assistant")
                            sentRole = true
                        }
                        put("tool_calls", JSONArray().put(tc))
                    }
                    emitChunk(delta, null)
                }
                is Part.Usage -> usage = part.json
                is Part.Finish -> finish = part.reason
                is Part.Error -> {
                    val err = JSONObject().put(
                        "error",
                        JSONObject().put("message", part.message).put("type", "api_error").put("code", part.code),
                    )
                    output.write("data: $err\n\n".toByteArray(StandardCharsets.UTF_8))
                    output.flush()
                }
            }
        }

        for (p in pending) consumePart(p)
        while (iterator.hasNext()) consumePart(iterator.next())

        val finalReason = when {
            hasCalls -> "tool_calls"
            finish.isNotEmpty() -> finish
            else -> "stop"
        }
        emitChunk(null, finalReason, usage)
        output.write("data: [DONE]\n\n".toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    private fun collectSingleCompletion(
        chatId: String,
        created: Long,
        model: String,
        pending: List<Part>,
        iterator: Iterator<Part>,
    ): JSONObject {
        val text = StringBuilder()
        val reasoning = StringBuilder()
        val calls = JSONArray()
        var finish = ""
        var usage: JSONObject? = null

        fun takePart(part: Part) {
            when (part) {
                is Part.Text -> text.append(part.value)
                is Part.Reasoning -> reasoning.append(part.value)
                is Part.ToolCall -> calls.put(
                    JSONObject().apply {
                        put("id", part.id)
                        put("type", "function")
                        put("function", JSONObject().put("name", part.name).put("arguments", part.arguments))
                    },
                )
                is Part.Usage -> usage = part.json
                is Part.Finish -> finish = part.reason
                is Part.Error -> Unit
            }
        }
        for (p in pending) takePart(p)
        while (iterator.hasNext()) takePart(iterator.next())

        val msg = JSONObject().apply {
            put("role", "assistant")
            put("content", if (text.isNotEmpty()) text.toString() else JSONObject.NULL)
            if (reasoning.isNotEmpty()) put("reasoning_content", reasoning.toString())
            if (calls.length() > 0) put("tool_calls", calls)
        }
        val finalReason = when {
            calls.length() > 0 -> "tool_calls"
            finish.isNotEmpty() -> finish
            else -> "stop"
        }
        return JSONObject().apply {
            put("id", chatId)
            put("object", "chat.completion")
            put("created", created)
            put("model", model)
            put("choices", JSONArray().put(JSONObject().put("index", 0).put("message", msg).put("finish_reason", finalReason)))
            if (usage != null) put("usage", usage)
        }
    }

    private fun parseSseEvents(reader: BufferedReader): Sequence<SseEvent> = sequence {
        var event = ""
        val dataLines = mutableListOf<String>()

        fun buildEvent(): SseEvent? {
            if (dataLines.isEmpty()) return null
            val raw = dataLines.joinToString("\n")
            dataLines.clear()
            val json = if (raw == "[DONE]") null else runCatching { JSONObject(raw) }.getOrNull()
            val ev = event.ifEmpty { json?.optString("event")?.ifEmpty { json.optString("type") }.orEmpty() }
            event = ""
            return SseEvent(ev, raw, json)
        }

        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) {
                buildEvent()?.let { yield(it) }
                continue
            }
            if (line.startsWith(":")) continue
            if (line.startsWith("event:")) {
                buildEvent()?.let { yield(it) }
                event = line.removePrefix("event:").trim()
            } else if (line.startsWith("data:")) {
                dataLines += line.removePrefix("data:").trimStart()
            }
        }
        buildEvent()?.let { yield(it) }
    }

    private fun normalizeEventName(raw: String): String =
        raw.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2")
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .lowercase(Locale.US)
            .trim('_')

    private fun mapFinish(d: JSONObject): String {
        val f = d.optString("finish_reason")
            .ifEmpty { d.optString("stop_reason") }
            .ifEmpty { d.optString("finishReason") }
            .lowercase(Locale.US)
        return when (f) {
            "length", "max_tokens", "max_output_tokens", "max_length" -> "length"
            "content_filter", "sensitive" -> "content_filter"
            else -> ""
        }
    }

    private fun mapUsage(u: JSONObject?): JSONObject? {
        if (u == null) return null
        fun firstInt(vararg keys: String): Int {
            for (k in keys) if (u.has(k)) return u.optInt(k, 0)
            return 0
        }
        val p = firstInt("prompt_tokens", "input_tokens", "promptTokens", "inputTokens")
        val c = firstInt("completion_tokens", "output_tokens", "completionTokens", "outputTokens")
        if (p == 0 && c == 0) return null
        val total = firstInt("total_tokens", "totalTokens").takeIf { it > 0 } ?: (p + c)
        val out = JSONObject().apply {
            put("prompt_tokens", p)
            put("completion_tokens", c)
            put("total_tokens", total)
        }
        val cached = listOf(
            u.optJSONObject("prompt_tokens_details")?.optInt("cached_tokens", 0) ?: 0,
            u.optJSONObject("input_tokens_details")?.optInt("cached_tokens", 0) ?: 0,
            u.optInt("prompt_cache_hit_tokens", 0),
            u.optInt("cached_tokens", 0),
            u.optInt("cache_read_input_tokens", 0),
            u.optInt("cacheReadInputTokens", 0),
        ).maxOrNull() ?: 0
        if (cached > 0) {
            out.put("prompt_tokens_details", JSONObject().put("cached_tokens", cached))
        }
        val reasoning = firstInt("reasoning_tokens").takeIf { it > 0 }
            ?: u.optJSONObject("completion_tokens_details")?.optInt("reasoning_tokens", 0)
            ?: 0
        if (reasoning > 0) {
            out.put("completion_tokens_details", JSONObject().put("reasoning_tokens", reasoning))
        }
        return out
    }

    private class Thoughts {
        private var all = ""
        private var last = ""

        fun add(raw: String): String {
            val prev = last
            last = raw
            if (raw == prev && raw.length >= 8) return ""
            if (all.length >= 16 && raw.length >= 16 && all.endsWith(raw)) return ""
            val piece = if (all.length >= 16 && raw.startsWith(all)) raw.substring(all.length) else raw
            all += piece
            return piece
        }
    }

    private class NativeCalls {
        private data class Entry(var id: String, var index: Int?, var name: String, var arguments: String)
        private val list = mutableListOf<Entry>()

        fun push(tc: JSONObject) {
            val fn = tc.optJSONObject("function") ?: tc.optJSONObject("function_call") ?: tc
            val name = fn.optString("name").ifEmpty { tc.optString("tool_name") }
            val index = if (tc.has("index")) tc.optInt("index", -1).takeIf { it >= 0 } else null
            val rawArgs = fn.opt("arguments") ?: fn.opt("args") ?: tc.opt("params") ?: tc.opt("input") ?: tc.opt("parameters")
            val args = when (rawArgs) {
                null, JSONObject.NULL -> ""
                is String -> rawArgs
                else -> rawArgs.toString()
            }
            val id = tc.optString("id").ifEmpty { tc.optString("tool_call_id") }
            if (name.isEmpty() && index == null && id.isEmpty() && args.isEmpty()) return

            var target = list.firstOrNull { (id.isNotEmpty() && it.id == id) || (id.isEmpty() && index != null && it.index == index) }
            if (target == null && id.isEmpty() && index == null) {
                target = list.lastOrNull { it.name == name && (it.arguments == args || (!isValidJson(it.arguments) && args.startsWith(it.arguments))) }
            }
            if (target == null && name.isEmpty() && id.isEmpty()) {
                val lastOpen = list.lastOrNull { !isValidJson(it.arguments) }
                if (lastOpen != null && (index == null || lastOpen.index == null || lastOpen.index == index)) {
                    target = lastOpen
                }
            }
            if (target == null) {
                if (name.isEmpty()) return
                list += Entry(id, index, name, args)
                return
            }
            if (target.name.isEmpty() || (name.isNotEmpty() && name.startsWith(target.name) && name != target.name)) {
                target.name = name
            }
            if (index != null && target.index == null) target.index = index
            if (args.isEmpty() || target.arguments.startsWith(args)) return
            target.arguments = if (args.startsWith(target.arguments) || isValidJson(target.arguments)) args else target.arguments + args
        }

        fun take(): List<Part.ToolCall> = list.filter { it.name.isNotEmpty() }.map { e ->
            var name = e.name
            var args = e.arguments
            if (name.trimStart().startsWith("{")) {
                runCatching { JSONObject(name) }.getOrNull()?.let { obj ->
                    val realName = obj.optString("name")
                    if (realName.isNotEmpty()) {
                        name = realName
                        val embedded = obj.opt("arguments") ?: obj.opt("input") ?: obj.opt("parameters")
                        if (args.isBlank() || args == "{}") {
                            args = embedded?.toString() ?: "{}"
                        }
                    }
                }
            }
            Part.ToolCall(
                id = e.id.ifEmpty { "call_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
                name = name,
                arguments = args.ifBlank { "{}" },
            )
        }

        private fun isValidJson(s: String): Boolean =
            s.isNotBlank() && runCatching { JSONObject(s) }.isSuccess
    }

    private class TextTools {
        private val buf = StringBuilder()
        private var sentText = ""
        private val openTag = "<tool_call>"
        private val closeTag = "</tool_call>"
        private val glmArg = Regex("<arg_key>\\s*([\\s\\S]*?)\\s*</arg_key>\\s*<arg_value>([\\s\\S]*?)</arg_value>")

        fun push(chunk: String, end: Boolean): List<Part> {
            buf.append(chunk)
            val out = mutableListOf<Part>()
            while (buf.isNotEmpty()) {
                val current = buf.toString()
                val startIdx = current.indexOf(openTag)
                val endIdx = if (startIdx >= 0) current.indexOf(closeTag, startIdx + openTag.length) else -1
                if (startIdx >= 0) {
                    if (startIdx > 0) {
                        val before = current.substring(0, startIdx)
                        emitTextOrReasoning(before, out)
                        buf.delete(0, startIdx)
                        continue
                    }
                    if (endIdx < 0) {
                        if (!end) break
                        emitTextOrReasoning(current, out)
                        buf.clear()
                        break
                    }
                    val inner = current.substring(openTag.length, endIdx).trim()
                    if (!isInsideCodeFence(sentText)) {
                        val parsed = parseBlock(inner)
                        if (parsed != null) {
                            out += parsed
                            buf.delete(0, endIdx + closeTag.length)
                            continue
                        }
                    }
                    emitTextOrReasoning(current.substring(0, endIdx + closeTag.length), out)
                    buf.delete(0, endIdx + closeTag.length)
                    continue
                }
                if (!end) {
                    val holdFrom = partialOpenIndex(current)
                    if (holdFrom > 0) {
                        emitTextOrReasoning(current.substring(0, holdFrom), out)
                        buf.delete(0, holdFrom)
                    } else if (holdFrom < 0) {
                        emitTextOrReasoning(current, out)
                        buf.clear()
                    }
                    break
                }
                emitTextOrReasoning(current, out)
                buf.clear()
            }
            return out
        }

        private fun parseBlock(inner: String): Part.ToolCall? {
            val json = runCatching { JSONObject(inner) }.getOrNull()
            if (json != null) {
                val name = json.optString("name").trim()
                if (name.isEmpty()) return null
                val argsObj = json.opt("arguments") ?: json.opt("input") ?: json.opt("parameters") ?: JSONObject()
                return Part.ToolCall(
                    id = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    name = name,
                    arguments = argsObj.toString(),
                )
            }
            val firstArg = inner.indexOf("<arg_key>")
            if (firstArg > 0) {
                val name = inner.substring(0, firstArg).trim()
                if (name.isEmpty()) return null
                val args = JSONObject()
                for (m in glmArg.findAll(inner)) {
                    val k = m.groupValues[1].trim()
                    val rawV = m.groupValues[2].trim()
                    val v: Any = runCatching { JSONObject("{\"v\":$rawV}").get("v") }.getOrElse { rawV }
                    args.put(k, v)
                }
                return Part.ToolCall(
                    id = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    name = name,
                    arguments = args.toString(),
                )
            }
            return null
        }

        private fun emitTextOrReasoning(chunk: String, out: MutableList<Part>) {
            if (chunk.isEmpty()) return
            val trimmed = chunk.trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                val r = obj?.optString("reasoning_content")?.takeIf { it.isNotEmpty() && obj.length() == 1 }
                if (r != null) {
                    out += Part.Reasoning(r)
                    return
                }
            }
            sentText += chunk
            out += Part.Text(chunk)
        }

        private fun partialOpenIndex(text: String): Int {
            val maxTail = minOf(openTag.length - 1, text.length)
            for (len in maxTail downTo 1) {
                if (text.endsWith(openTag.substring(0, len))) return text.length - len
            }
            return -1
        }

        private fun isInsideCodeFence(prefix: String): Boolean {
            var count = 0
            var idx = 0
            while (true) {
                val found = prefix.indexOf("```", idx)
                if (found < 0) break
                count++
                idx = found + 3
            }
            return count % 2 == 1
        }
    }
}
