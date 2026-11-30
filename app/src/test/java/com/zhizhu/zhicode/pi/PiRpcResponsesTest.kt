package com.zhizhu.zhicode.pi

import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PiRpcResponsesTest {
    @Test
    fun clearsTimedOutResponseAndIgnoresLateReply() {
        val responses = PiRpcResponses()
        val reply = responses.register("request")

        assertThrows(TimeoutException::class.java) { responses.await(reply, 0) }
        assertFalse(responses.complete("request", JSONObject()))
        val next = responses.register("request")
        responses.complete("request", JSONObject().put("success", true))
        assertEquals(true, next.get(0, TimeUnit.MILLISECONDS).getBoolean("success"))
    }

    @Test
    fun removesRequestsThatExpireWithoutABlockingWaiter() {
        val responses = PiRpcResponses()
        responses.register("request").completeExceptionally(TimeoutException())

        assertFalse(responses.complete("request", JSONObject()))
        responses.register("request")
    }
}
