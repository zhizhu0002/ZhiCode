package com.zhizhu.zhicode.pi

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PiMessageForkTest {
    @Test
    fun repeatedPromptIsLocatedByItsPosition() {
        val messages = JSONArray()
            .put(entry("first", "相同内容"))
            .put(entry("middle", "另一条"))
            .put(entry("last", "相同内容"))

        assertEquals("last", findPiForkEntry(messages, listOf("相同内容", "另一条", "相同内容"), 2))
    }

    @Test
    fun rejectsAmbiguousMatchWhenTranscriptsDisagree() {
        val messages = JSONArray().put(entry("first", "重复")).put(entry("last", "重复"))

        assertNull(findPiForkEntry(messages, listOf("重复"), 0))
    }

    @Test
    fun allowsUniqueMatchWhenAnUnsentLocalMessageFollowsIt() {
        val messages = JSONArray().put(entry("accepted", "发到模型的问题"))

        assertEquals("accepted", findPiForkEntry(messages, listOf("发到模型的问题", "提交失败的问题"), 0))
        assertNull(findPiForkEntry(messages, listOf("提交失败的问题", "发到模型的问题"), 1))
    }

    private fun entry(id: String, text: String) = JSONObject().put("entryId", id).put("text", text)
}
