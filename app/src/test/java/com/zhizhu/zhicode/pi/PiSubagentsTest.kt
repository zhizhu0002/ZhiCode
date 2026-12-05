package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.SubagentActivity
import com.zhizhu.zhicode.compose.model.SubagentView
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
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.SubagentEntry
import com.zhizhu.zhicode.compose.ui.chat.toChatItems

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
    fun subagentMonitorRestoresEachRunWithoutItsToolMessage() {
        val review = SubagentActivity("pi_review", "review", "reviewer", status = "running")
        val scout = SubagentActivity("pi_scout", "scout", "scout", status = "queued")
        val rows = JSONArray().put(review.toJson()).put(scout.toJson())
            .put(review.copy(status = "completed", output = "Reviewed").toJson())
        val entries = SessionReader.subagentsOf(rows)
        assertEquals(listOf("pi_review", "pi_scout"), entries.keys.toList())
        assertEquals("completed", entries["pi_review"]?.status)
        assertEquals("Reviewed", entries["pi_review"]?.output)
        assertEquals("unknown", entries["pi_scout"]?.status)
    }

    @Test
    fun toolActivationIsDefaultedWithoutReplacingPluginPreferences() {
        val root = File("tmp/pi-subagents-integration").apply { mkdirs() }
        val agent = java.nio.file.Files.createTempDirectory(root.toPath(), "activation-").toFile()
        val extensions = File(agent, "extensions")
        val plugin = File(extensions, "subagent")
        val config = File(plugin, "config.json")
        try {
            plugin.mkdirs()
            config.writeText("""{"pinToolDeclarations":false}""")
            assertEquals("dynamic", PiSubagentSettings.ensureToolActivation(agent))
            assertFalse(JSONObject(config.readText()).getBoolean("pinToolDeclarations"))

            val custom = """{"toolActivation":"eager","pinToolDeclarations":false}"""
            config.writeText(custom)
            assertEquals("eager", PiSubagentSettings.ensureToolActivation(agent))
            assertEquals(custom, config.readText())
        } finally {
            config.delete()
            plugin.delete()
            extensions.delete()
            agent.delete()
        }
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
    fun childViewKeepsEntryKindsAndRejectsForeignRunIds() {
        val json = JSONObject("""{"runId":"pi_abc","task":"Look around","entries":[
            {"k":"t","t":"Done."},
            {"k":"h","t":"hmm"},
            {"k":"c","n":"read","a":"{\"path\":\"a.ts\"}","o":"contents"},
            {"k":"c","n":"grep","a":"{\"pattern\":\"x\"}","o":"denied","e":true}
        ]}""")
        val view = SubagentView.fromJson(json)!!
        assertEquals("Look around", view.task)
        assertEquals(listOf("t", "h", "c", "c"), view.entries.map { it.kind })
        assertEquals("a.ts", Regex("\"path\":\"(.*)\"").find(view.entries[2].args)!!.groupValues[1])
        assertFalse(view.entries[2].error)
        assertTrue(view.entries[3].error)
        assertNull(SubagentView.fromJson(JSONObject("""{"runId":"../x","entries":[]}""")))
    }

    @Test
    fun childViewBecomesANormalConversation() {
        val view = SubagentView("pi_abc", "Look around", listOf(
            SubagentEntry("t", text = "Let me look."),
            SubagentEntry("c", name = "ls", args = """{"path":"/root"}"""),
            SubagentEntry("h", text = "hmm"),
            SubagentEntry("c", name = "grep", args = """{"pattern":"x"}""", output = "denied", error = true),
        ))
        val items = view.toChatItems(
            expandedTools = setOf("tool-3"), thinkingOpen = true, streaming = false, expandedGroups = setOf("group-1"),
        )
        assertEquals(setOf("group-1"), items[1].expandedGroups)
        assertEquals(listOf(ChatKind.USER, ChatKind.ASSISTANT), items.map { it.kind })
        assertEquals("Look around", items[0].body)
        val blocks = items[1].blocks
        assertEquals(listOf("Text", "Tool", "Thinking", "Tool"), blocks.map { it::class.simpleName })
        assertTrue((blocks[2] as ChatBlock.Thinking).expanded)
        val running = (blocks[1] as ChatBlock.Tool).activity
        assertEquals("列出文件", running.displayName)
        assertEquals("/root", running.summary)
        assertFalse(running.completed)
        val failed = (blocks[3] as ChatBlock.Tool).activity
        assertEquals("denied", failed.output)
        assertTrue(failed.failed && failed.expanded)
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
