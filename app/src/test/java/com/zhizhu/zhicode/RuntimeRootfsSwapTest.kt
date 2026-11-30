package com.zhizhu.zhicode

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RuntimeRootfsSwapTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun preservesHomeWhenActivationFails() {
        val dirs = prepare()
        val swap = dirs.swap { from, to -> from != dirs.staging && from.renameTo(to) }

        assertThrows(IOException::class.java) { swap.activate() }

        assertEquals("project data", File(dirs.live, "root/project.txt").readText())
        assertEquals("old system", File(dirs.live, "system.txt").readText())
        assertFalse(dirs.backup.exists())
    }

    @Test
    fun preservesHomeWhenMovingItFails() {
        val dirs = prepare()
        val swap = dirs.swap { from, to -> from != File(dirs.backup, "root") && from.renameTo(to) }

        assertThrows(IOException::class.java) { swap.activate() }

        assertEquals("project data", File(dirs.live, "root/project.txt").readText())
        assertFalse(dirs.backup.exists())
    }

    @Test
    fun recoversInterruptedActivationWhenHomeIsAlreadyInStaging() {
        val dirs = prepare()
        check(File(dirs.staging, "root").deleteRecursively())
        check(dirs.live.renameTo(dirs.backup))
        check(File(dirs.backup, "root").renameTo(File(dirs.staging, "root")))

        dirs.swap().recover()

        assertEquals("project data", File(dirs.live, "root/project.txt").readText())
        assertFalse(dirs.backup.exists())
    }

    @Test
    fun failedRollbackKeepsBothDirectoriesForNextRecovery() {
        val dirs = prepare()
        val swap = dirs.swap { from, to -> to != dirs.live && from.renameTo(to) }

        assertThrows(IOException::class.java) { swap.activate() }
        assertEquals("project data", File(dirs.backup, "root/project.txt").readText())

        dirs.swap().recover()

        assertEquals("project data", File(dirs.live, "root/project.txt").readText())
        assertFalse(dirs.backup.exists())
    }

    @Test
    fun doesNotEraseBackupWhenLiveAndStagingBothExist() {
        val dirs = prepare()
        check(dirs.live.renameTo(dirs.backup))
        check(dirs.live.mkdir())

        assertThrows(IOException::class.java) { dirs.swap().recover() }

        assertEquals("project data", File(dirs.backup, "root/project.txt").readText())
    }

    @Test
    fun activationKeepsUserFilesAndInstallsNewSystem() {
        val dirs = prepare()
        dirs.swap().activate()

        assertEquals("project data", File(dirs.live, "root/project.txt").readText())
        assertEquals("default profile", File(dirs.live, "root/.profile").readText())
        assertEquals("new system", File(dirs.live, "system.txt").readText())
        assertFalse(dirs.backup.exists())
    }

    private fun prepare(): Directories {
        val live = tmp.newFolder("live")
        val staging = tmp.newFolder("staging")
        check(File(live, "root").mkdir())
        check(File(staging, "root").mkdir())
        File(live, "root/project.txt").writeText("project data")
        File(live, "system.txt").writeText("old system")
        File(staging, "root/.profile").writeText("default profile")
        File(staging, "system.txt").writeText("new system")
        return Directories(live, staging, File(tmp.root, "backup"))
    }

    private data class Directories(val live: File, val staging: File, val backup: File) {
        fun swap(rename: (File, File) -> Boolean = File::renameTo) =
            RuntimeRootfsSwap(live, staging, backup, File::deleteRecursively, { File(it, "system.txt").isFile }, rename)
    }
}
