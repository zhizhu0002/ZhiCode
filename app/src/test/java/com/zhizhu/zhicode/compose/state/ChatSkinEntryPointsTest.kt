package com.zhizhu.zhicode.compose.state

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSkinEntryPointsTest {
    private val sourceRoot = listOf(File("app/src/main/java"), File("src/main/java"))
        .map { File(it, "com/zhizhu/zhicode/compose/ui") }
        .first { it.isDirectory }

    @Test
    fun bothSkinsUseTheSameComposerAndHistoryActions() {
        val callbacks = listOf(
            "onSend = { viewModel.sendFromComposerText(textState) }",
            "onSendWithoutReply = { viewModel.sendWithoutReplyFromComposerText(textState) }",
            "onRemoveQueued = viewModel::removeQueuedPrompt",
            "onEditQueued = viewModel::editQueuedPrompt",
            "onFinishQueuedEdit = viewModel::finishQueuedEdit",
            "onSendQueuedNow = viewModel::sendQueuedNow",
            "onMessageActions = viewModel::showMessageActions",
        )
        for (page in listOf("skin/miuix/ChatPage.kt", "skin/m3e/M3eChatContent.kt")) {
            assertUses(page, callbacks)
        }
        for (sidebar in listOf("WorkspaceLayouts.kt", "skin/m3e/M3eSidebar.kt")) {
            assertUses(sidebar, listOf("onOpenSession = viewModel::openSession", "onNewSessionInWorkspace = viewModel::newSessionInWorkspace"))
        }
        for (composer in listOf("skin/miuix/composer/Composer.kt", "skin/m3e/M3eComposer.kt")) {
            assertUses(composer, listOf("val sendBlock = state.sessionSendBlockReason", "val canSend = hasSendText && sendBlock == null"))
        }
    }

    private fun assertUses(path: String, callbacks: List<String>) {
        val source = File(sourceRoot, path).readText()
        for (callback in callbacks) assertTrue("$path must use $callback", source.contains(callback))
    }
}
