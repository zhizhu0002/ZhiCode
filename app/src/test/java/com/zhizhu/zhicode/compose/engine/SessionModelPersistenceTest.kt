package com.zhizhu.zhicode.compose.engine

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionModelPersistenceTest {
    @Test
    fun savingChoiceTargetsTheRequestedSessionAndReportsFailure() {
        val root = sequenceOf(File("app/src/main/java"), File("src/main/java")).first { it.isDirectory }
        val backend = File(root, "com/zhizhu/zhicode/pi/PiRpcBackend.kt").readText()
        val save = backend.substringAfter("fun saveSessionModel(").substringBefore("\n    fun ")
        assertTrue(save.contains("SessionStore.resume(sessionId)"))
        assertTrue(save.contains("check(store.flush())"))

        val workspace = File(root, "com/zhizhu/zhicode/compose/state/WorkspaceViewModel.kt").readText()
        assertTrue(workspace.contains("saved.await().onFailure"))
        assertTrue(workspace.contains("sessionModelSave === saved"))
    }
}
