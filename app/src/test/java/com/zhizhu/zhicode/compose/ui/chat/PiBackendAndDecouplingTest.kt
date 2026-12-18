package com.zhizhu.zhicode.compose.ui.chat

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiBackendAndDecouplingTest {

    private fun rootDir(): File = sequenceOf(
        File("app/src/main"),
        File("src/main"),
    ).first { it.isDirectory }

    @Test
    fun `m3e chat content does not depend on miuix chat package and hosts inline docks`() {
        val m3e = File(rootDir(), "java/com/zhizhu/zhicode/compose/ui/skin/m3e/M3eChatContent.kt").readText()
        assertFalse(m3e.contains("skin.miuix.chat"))
        assertTrue(m3e.contains("ConversationList("))
        assertTrue(m3e.contains("PlanApprovalDock("))
        assertTrue(m3e.contains("QuestionDock("))

        val miuix = File(rootDir(), "java/com/zhizhu/zhicode/compose/ui/skin/miuix/ChatPage.kt").readText()
        assertTrue(miuix.contains("PlanApprovalDock("))
        assertTrue(miuix.contains("QuestionDock("))

        val overlayHost = File(rootDir(), "java/com/zhizhu/zhicode/compose/ui/OverlayHost.kt").readText()
        assertFalse(overlayHost.contains("PlanApprovalOverlay("))
        assertTrue(overlayHost.contains("isInlineDock"))
    }

    @Test
    fun `pi bridge and rpc backend support native AskUserQuestion and Plan workflows`() {
        val bridge = File(rootDir(), "assets/pi/zhicode-bridge.ts").readText()
        assertTrue(bridge.contains("AskUserQuestion"))
        assertTrue(bridge.contains("EnterPlanMode"))
        assertTrue(bridge.contains("ExitPlanMode"))
        assertTrue(bridge.contains("zhicode_question"))
        assertTrue(bridge.contains("zhicode_plan_approval"))

        val backend = File(rootDir(), "java/com/zhizhu/zhicode/pi/PiRpcBackend.kt").readText()
        assertTrue(backend.contains("replaceSnapshot = true"))
        assertTrue(backend.contains("pendingUiInputs"))
        assertTrue(backend.contains("storeWriteExecutor"))

        val sessionStore = File(rootDir(), "java/com/termux/app/zhicode/storage/SessionStore.java").readText()
        val prepareBlock = sessionStore.substringAfter("private static ContentValues prepareBlock(").substringBefore("private void insertRow(")
        val toolUseIdIdx = prepareBlock.indexOf("C_TOOL_USE_ID")
        val blobIdx = prepareBlock.indexOf("BlobStore.THRESHOLD_BYTES")
        assertTrue("prepareBlock 必须在 Blob 早退前记录 C_TOOL_USE_ID", toolUseIdIdx in 0 until blobIdx)
    }

    @Test
    fun `model wait does not start the thinking clock and thinking still auto collapses`() {
        val vm = File(rootDir(), "java/com/zhizhu/zhicode/compose/state/WorkspaceViewModel.kt").readText()
        assertFalse(vm.contains("newImmediateThinkingAssistant("))
        val thinkingStart = vm.substringAfter("override fun onEngineThinkingStart(")
            .substringBefore("override fun onEngineThinkingBlock(")
        assertFalse(thinkingStart.contains("SystemClock"))
        assertFalse(thinkingStart.contains("ChatBlock.Thinking("))
        assertTrue(vm.contains("private const val THINKING_LIMIT = 160_000"))

        val reader = File(rootDir(), "java/com/zhizhu/zhicode/compose/data/SessionReader.kt").readText()
        assertTrue(reader.contains("THINKING_PREVIEW_CHARS = 160_000"))

        val stream = File(rootDir(), "java/com/zhizhu/zhicode/compose/ui/chat/ClaudeTurnStream.kt").readText()
        assertTrue(stream.contains("AnimatedVisibility("))
        assertTrue(stream.contains("rememberRunningClock(block.streaming && block.startedAtMs > 0L"))
        assertFalse(stream.contains("EnterTransition.None"))

        val backend = File(rootDir(), "java/com/zhizhu/zhicode/pi/PiRpcBackend.kt").readText()
        val messageEnd = backend.substringAfter("private fun handleMessageEnd(").substringBefore("private fun handleToolExecutionStart(")
        assertTrue(messageEnd.contains("sink.onThinkingEnd("))
    }

    @Test
    fun `thinking rows render only their own thinking block`() {
        val stream = File(rootDir(), "java/com/zhizhu/zhicode/compose/ui/chat/ClaudeTurnStream.kt").readText()
        assertFalse(stream.contains("processSteps"))
        assertTrue(stream.contains("is TurnLayout.TimelineNode.SingleTool"))
    }

    @Test
    fun `pi defers assistant errors until the agent is settled`() {
        val backend = File(rootDir(), "java/com/zhizhu/zhicode/pi/PiRpcBackend.kt").readText()
        val messageEnd = backend.substringAfter("private fun handleMessageEnd(").substringBefore("private fun handleToolStart(")
        assertFalse(messageEnd.contains("sink.onError("))
        val settled = backend.substringAfter("private fun handleAgentSettled(").substringBefore("// ------")
        assertTrue(settled.contains("sink.onError("))
    }

    @Test
    fun `tool group row avoids IntrinsicSize around lazy output rows`() {
        val stream = File(rootDir(), "java/com/zhizhu/zhicode/compose/ui/chat/ClaudeTurnStream.kt").readText()
        val groupBody = stream.substringAfter("private fun ClaudeToolGroupRow(")
            .substringBefore("@Composable\nprivate fun ClaudeTurnFooter(")
        assertFalse(
            "ClaudeToolGroupRow 内部包含 OutputLines/DiffLines 的 LazyColumn，禁止外层使用 IntrinsicSize",
            groupBody.contains("IntrinsicSize"),
        )
    }
}
