package com.zhizhu.zhicode.compose.runtime

import android.content.Context
import com.termux.app.zhicode.termux.TermuxShellExecutor
import com.zhizhu.zhicode.shizuku.ShizukuBridge

internal object AgentExecutionPermissions {
    fun rootGranted(context: Context): Boolean = runCatching {
        val result = TermuxShellExecutor(context).executeAsRoot("/system/bin/id -u", "/", 10_000)
        rootProbeGranted(result.exitCode, result.timedOut, result.stdout)
    }.getOrDefault(false)

    internal fun rootProbeGranted(exitCode: Int, timedOut: Boolean, stdout: String): Boolean =
        exitCode == 0 && !timedOut && stdout.trim() == "0"

    fun shizukuDenial(state: Int): String? = when (state) {
        ShizukuBridge.GRANTED -> null
        ShizukuBridge.DENIED -> "请先在「Shizuku 授权」中授权"
        ShizukuBridge.NOT_RUNNING -> "请先启动 Shizuku 服务"
        else -> "请先安装并启动 Shizuku"
    }
}
