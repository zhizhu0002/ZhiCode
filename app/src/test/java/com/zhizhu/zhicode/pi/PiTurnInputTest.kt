package com.zhizhu.zhicode.pi

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiTurnInputTest {
    @Test
    fun `quiet messages and attachments reach the next prompt in order`() {
        val quiet = listOf(
            JSONArray().put(text("先读说明\n\n<attached_context>文本附件</attached_context>")),
            JSONArray().put(text("然后看图片")).put(image("quiet-image")),
        )

        val input = PiTurnInput.prepare("现在回答", JSONArray().put(image("current-image")), quiet, true)
        val command = input.toCommand()
        val prompt = command.getString("message")

        assertTrue(prompt.indexOf("文本附件") < prompt.indexOf("然后看图片"))
        assertTrue(prompt.endsWith("现在回答"))
        assertEquals("quiet-image", command.getJSONArray("images").getJSONObject(0).getString("data"))
        assertEquals("current-image", command.getJSONArray("images").getJSONObject(1).getString("data"))
        assertTrue(input.includesQuietContext)
    }

    @Test
    fun `no pending context leaves a plain request unchanged`() {
        val input = PiTurnInput.prepare("新的消息", null, emptyList(), false)

        assertEquals("新的消息", input.toCommand().getString("message"))
        assertFalse(input.toCommand().has("images"))
        assertFalse(input.includesQuietContext)
    }

    @Test
    fun `images only require an image capable model when delivering quiet context`() {
        val quiet = listOf(JSONArray().put(text("之前的图片")).put(image("quiet-image")))

        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            PiTurnInput.prepare("现在回答", null, quiet, false)
        }
    }

    private fun text(value: String) = JSONObject().put("type", "text").put("text", value)

    private fun image(data: String) = JSONObject().put("type", "image").put(
        "source", JSONObject().put("media_type", "image/png").put("data", data),
    )
}
