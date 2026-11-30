package com.zhizhu.zhicode

import java.io.File
import java.io.IOException

internal class RuntimeRootfsSwap(
    private val live: File,
    private val staging: File,
    private val backup: File,
    private val deleteTree: (File) -> Boolean,
    private val isReady: (File) -> Boolean,
    private val rename: (File, File) -> Boolean = File::renameTo,
) {
    private val liveHome = File(live, "root")
    private val stagedHome = File(staging, "root")
    private val backupHome = File(backup, "root")

    fun recover() {
        if (!backup.exists()) return
        if (live.exists()) {
            if (staging.exists() || !liveHome.isDirectory || !isReady(live)) {
                throw IOException("无法确认运行环境备份归属：$backup")
            }
            remove(backup)
            return
        }
        if (!backupHome.exists() && stagedHome.isDirectory) move(stagedHome, backupHome)
        move(backup, live)
    }

    fun activate() {
        if (!stagedHome.isDirectory || !isReady(staging)) {
            throw IOException("运行环境暂存目录未准备好：$staging")
        }
        if (backup.exists()) throw IOException("运行环境备份尚未恢复：$backup")
        if (!live.exists()) {
            move(staging, live)
            return
        }

        val preserveHome = liveHome.isDirectory
        val defaults = if (preserveHome) {
            val profiles = listOf(".bashrc", ".profile", ".hushlogin").mapNotNull { name ->
                File(stagedHome, name).takeIf { it.isFile }?.let { name to it.readText() }
            }
            remove(stagedHome)
            profiles
        } else {
            if (liveHome.exists()) throw IOException("家目录无法迁移：$liveHome")
            emptyList()
        }
        try {
            move(live, backup)
            if (preserveHome) {
                if (!backupHome.isDirectory) throw IOException("备份家目录不可访问：$backupHome")
                move(backupHome, stagedHome)
                for ((name, contents) in defaults) {
                    val profile = File(stagedHome, name)
                    if (profile.createNewFile()) profile.writeText(contents)
                }
            }
            if (!stagedHome.isDirectory) throw IOException("暂存家目录不可访问：$stagedHome")
            move(staging, live)
        } catch (failure: Exception) {
            try {
                recover()
            } catch (recoveryFailure: Exception) {
                failure.addSuppressed(recoveryFailure)
            }
            throw failure
        }
        remove(backup)
    }

    private fun move(source: File, target: File) {
        if (!rename(source, target)) throw IOException("无法移动 $source 到 $target")
    }

    private fun remove(directory: File) {
        if (!deleteTree(directory)) throw IOException("无法清理运行环境目录：$directory")
    }
}
