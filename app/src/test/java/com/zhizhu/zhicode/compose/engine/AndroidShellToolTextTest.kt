package com.zhizhu.zhicode.compose.engine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidShellToolTextTest {

    @Test
    fun formatsAndroidShellNameSummaryAndCompactResult() {
        assertEquals("设备 Shell", ToolText.userFacingName("AndroidShell"))
        assertEquals(
            "getprop ro.product.model",
            ToolText.summary("AndroidShell", JSONObject().put("command", "getprop ro.product.model")),
        )
        assertTrue(
            ToolText.compactResult("AndroidShell", "Permission denied", 1)
                .startsWith("退出码 1 · Permission denied"),
        )
        assertEquals("2 行 · 点按展开", ToolText.compactResult("AndroidShell", "line1\nline2", 0))
    }
}
