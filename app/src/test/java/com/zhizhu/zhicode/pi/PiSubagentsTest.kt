package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.SubagentActivity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import com.zhizhu.zhicode.compose.data.SessionReader

class PiSubagentsTest {
    @Test
    fun bridgeTracksPluginEvents() {
        val root = File("tmp/pi-subagents-integration/js-tests").absoluteFile.apply { mkdirs() }
        val process = ProcessBuilder("node", "--test", "app/src/test/js/subagents.test.mjs").apply {
            environment()["TMPDIR"] = root.path
            environment()["TMP"] = root.path
            environment()["TEMP"] = root.path
            redirectErrorStream(true)
        }.start()
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS))
            assertEquals(process.inputStream.bufferedReader().readText(), 0, process.exitValue())
        } finally { process.destroyForcibly() }
    }

    @Test
    fun historyRestoresChildStatusOnItsLaunchToolAndNeverInventsALiveConnection() {
        val tool = JSONObject().put("type", "tool_use").put("id", "launch").put("name", "subagent").put("input", JSONObject())
        val launch = JSONObject().put("type", "message").put("role", "assistant").put("seq", 1).put("content", JSONArray().put(tool))
        val activity = SubagentActivity("pi_history", "launch", "reviewer", status = "running", output = "partial")
        val running = JSONObject().put("type", "subagent_activity").put("seq", 2).put("payload", activity.toJson())
        val initial = SessionReader.transcriptOf("session", listOf(launch, running)).single().allTools().single().subagent!!
        assertEquals("unknown", initial.status)
        assertEquals("partial", initial.output)
        val done = JSONObject().put("type", "subagent_activity").put("seq", 3).put("payload", activity.copy(status = "completed").toJson())
        assertEquals("completed", SessionReader.transcriptOf("session", listOf(launch, running, done)).single().allTools().single().subagent!!.status)
    }
    @Test
    fun backgroundDelegateIsRunningAfterItsLaunchToolCompletes() {
        val activity = SubagentActivity.fromJson(JSONObject("""{"runId":"pi_123_ab","toolCallId":"tool-1","agent":"reviewer","status":"running","task":"Review"}"""))!!
        assertTrue(activity.running)
        assertEquals("运行中", activity.statusLabel)
        val completed = SubagentActivity.fromJson(activity.toJson().put("status", "completed"))!!
        assertFalse(completed.running)
        assertEquals("已完成", completed.statusLabel)
        assertEquals(activity.runId, completed.runId)
    }

    @Test
    fun failedCancelledAndDisconnectedRunsAreDistinct() {
        val activity = SubagentActivity("pi_1", "tool-1", "reviewer")
        assertEquals("失败", activity.copy(status = "failed").statusLabel)
        assertEquals("已取消", activity.copy(status = "cancelled").statusLabel)
        assertEquals("状态待确认", activity.copy(status = "unknown").statusLabel)
        assertFalse(activity.copy(status = "cancelled").running)
        assertNull(SubagentActivity.fromJson(JSONObject().put("runId", "../../auth.json")))
    }

    @Test
    fun selectedProviderUsesItsAllocatedPiKeyAndRejectsDeletedModels() {
        val profiles = listOf(PiConfigSync.PiProviderSnapshot("profile-1", "custom_2", "Custom", PiApiFormat.OPENAI_RESPONSES,
            "https://example.test", "secret", "", "", listOf(PiModelConfig("family/model")), "KEY"))
        assertEquals("custom_2/family/model", PiSubagentSettings.resolveRoute("profile-1", "family/model", profiles).first)
        assertTrue(PiSubagentSettings.resolveRoute("missing", "family/model", profiles).second.isNotBlank())
        assertTrue(PiSubagentSettings.resolveRoute("profile-1", "deleted", profiles).second.isNotBlank())
        assertEquals("" to "", PiSubagentSettings.resolveRoute("", "", profiles))
    }

}
