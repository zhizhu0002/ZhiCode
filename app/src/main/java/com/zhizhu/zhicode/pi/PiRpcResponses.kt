package com.zhizhu.zhicode.pi

import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import org.json.JSONObject

internal class PiRpcResponses {
    private val pending = ConcurrentHashMap<String, CompletableFuture<JSONObject>>()

    fun register(id: String): CompletableFuture<JSONObject> {
        val reply = CompletableFuture<JSONObject>()
        check(pending.putIfAbsent(id, reply) == null) { "重复的 Pi 请求 ID：$id" }
        reply.whenComplete { _, _ -> pending.remove(id, reply) }
        return reply
    }

    fun await(reply: CompletableFuture<JSONObject>, timeoutMs: Long): JSONObject =
        try {
            reply.get(timeoutMs, TimeUnit.MILLISECONDS)
        } finally {
            reply.cancel(false)
        }

    fun complete(id: String, response: JSONObject): Boolean =
        pending[id]?.complete(response) == true

    fun failAll(error: Throwable) {
        for (reply in pending.values) reply.completeExceptionally(error)
    }
}
