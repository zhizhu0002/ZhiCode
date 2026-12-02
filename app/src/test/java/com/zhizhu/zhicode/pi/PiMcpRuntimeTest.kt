package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.McpExposure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PiMcpRuntimeTest {

    @Test
    fun parseListJson_stripsNoisePrefixAndParsesStatusesAndOverrides() {
        val raw = """
            proot warning: something ignored
            {
              "servers": [
                {
                  "name": "github",
                  "state": "connected",
                  "exposure": "codemode",
                  "resources": true,
                  "tools": ["create_issue", "delete_repo"],
                  "toolExposure": {
                    "create_issue": "direct",
                    "delete_repo": "hidden"
                  }
                },
                {
                  "name": "notion",
                  "state": "needs-auth",
                  "authProvider": "Notion OAuth",
                  "tools": []
                },
                {
                  "name": "legacy",
                  "state": "disabled"
                }
              ],
              "errors": ["broken.json: parse error"],
              "note": "some servers inactive"
            }
        """.trimIndent()

        val report = PiMcpRuntime.parseListJson(raw)
        assertNotNull(report)
        report!!
        assertEquals(3, report.statuses.size)
        assertEquals(listOf("broken.json: parse error"), report.errors)
        assertEquals("some servers inactive", report.note)

        val github = report.statuses[0]
        assertTrue(github.connected)
        assertFalse(github.needsAuth)
        assertTrue(github.hasResources)
        assertEquals(2, github.tools.size)
        assertEquals(McpExposure.DIRECT, github.tools[0].effectiveExposure)
        assertTrue(github.tools[0].hasOverride)
        assertEquals(McpExposure.HIDDEN, github.tools[1].effectiveExposure)
        assertTrue(github.tools[1].hasOverride)

        val notion = report.statuses[1]
        assertFalse(notion.connected)
        assertTrue(notion.needsAuth)
        assertEquals("Notion OAuth", notion.authProvider)

        val legacy = report.statuses[2]
        assertFalse(legacy.connected)
        assertEquals("disabled", legacy.stateLabel)
    }
}
