package com.zhizhu.zhicode.sandbox

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.zhizhu.zhicode.compose.data.SandboxRepository
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.data.ThemeStore
import com.zhizhu.zhicode.compose.theme.ZhiAppTheme
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import kotlinx.coroutines.launch

class SandboxDashboardActivity : ComponentActivity() {

    companion object {
        private const val STOP_PACKAGE = "stop_package"

        /** 从悬浮条 / 侧栏打开沙盒页。 */
        fun intent(context: Context, stopPackage: String? = null): Intent =
            Intent(context, SandboxDashboardActivity::class.java)
                .putExtra(STOP_PACKAGE, stopPackage)
                .addFlags(
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // edge-to-edge 必须早于 super.onCreate：它设的是窗口 decor 的布局策略。
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleStop(intent)

        val themeSettings = runCatching { ThemeStore.read(this) }
            .getOrDefault(ThemeSettings())
        setContent {
            ZhiAppTheme(theme = themeSettings) {
                LocalZhiPageSet.current.SandboxBoard(onExit = { finish() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStop(intent)
    }

    private fun handleStop(intent: Intent) {
        val pkg = intent.getStringExtra(STOP_PACKAGE) ?: return
        intent.removeExtra(STOP_PACKAGE)
        lifecycleScope.launch {
            SandboxRepository(applicationContext).stop(pkg)
                .onFailure { SandboxDebugLog.event("停止失败: $it") }
        }
    }
}
