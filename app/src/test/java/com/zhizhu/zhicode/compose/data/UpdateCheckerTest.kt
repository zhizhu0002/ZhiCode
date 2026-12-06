package com.zhizhu.zhicode.compose.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {
    private fun release(page: String, asset: String): UpdateChecker.Release {
        val json = JSONObject().put("tag_name", "v1.2.3").put("html_url", page)
            .put("assets", JSONArray().put(JSONObject().put("name", "ZhiCode.apk").put("browser_download_url", asset)))
        return UpdateChecker.parse(JSONArray().put(json).toString()).single()
    }

    @Test
    fun keepsCompletePageAndDownloadUrls() {
        val page = "https://example.test/releases/" + "v".repeat(170)
        val asset = "$page/ZhiCode.apk?token=a%2Bb"
        val release = release(page, asset)
        assertEquals(page, release.pageUrl)
        assertEquals(asset, release.apkUrl)
    }

    @Test
    fun rejectsInvalidUrlsRatherThanRewritingThem() {
        assertEquals("", release("", "").pageUrl)
        assertNull(release("", "").apkUrl)
        assertNull(release("", "https://example.test/bad\nname.apk").apkUrl)
        assertNull(release("", "file:///ZhiCode.apk").apkUrl)
    }
}
