package com.zhizhu.zhicode.compose

import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import com.zhizhu.zhicode.background.AgentLiveActivityService
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.state.WorkspaceViewModelFactory
import com.zhizhu.zhicode.compose.theme.ZhiThemeMode
import com.zhizhu.zhicode.compose.ui.ImeMotionState
import com.zhizhu.zhicode.compose.ui.LocalImeMotion
import com.zhizhu.zhicode.compose.ui.ZhiCodeApp
import com.zhizhu.zhicode.compose.ui.debug.ZhiFrameTrace
import com.zhizhu.zhicode.sandbox.SandboxThemeBridge
import com.termux.app.zhicode.tools.AndroidIntentBridge

class MainActivity : ComponentActivity() {

    private val imeMotion = ImeMotionState()

    private val viewModel: WorkspaceViewModel by viewModels {
        WorkspaceViewModelFactory(application)
    }

    private var viewModelCreated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // edge-to-edge 必须在 super.onCreate **之前**调用：它设置的是窗口 decor 的
        // 布局策略，晚于内容视图创建就只在下一帧生效（会看到一次状态栏闪动）。
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 刘海走窗口属性，开启时窗口铺进挖孔区，关闭时由系统让位。
        applyIgnoreNotch(com.zhizhu.zhicode.compose.data.ThemeStore.read(this).ignoreDisplayCutout)
        applyStatusBarAppearance()
        // DecorView 先拿到启动焦点，避免 Compose 首个可编辑节点被系统当成默认焦点，
        // 从而在用户尚未点击发送框时主动拉起输入法。
        window.decorView.isFocusableInTouchMode = true
        window.decorView.requestFocus()
        window.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN,
        )
        setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalImeMotion provides imeMotion) {
                ZhiCodeApp(
                    provideViewModel = {
                        viewModelCreated = true
                        viewModel
                    },
                )
            }
        }
        window.decorView.post {
            installImeMotionListener()
            if (savedInstanceState == null && viewModelCreated) viewModel.resetTabForLaunch()
        }
    }

    /** 根据「忽略刘海屏」切换窗口的挖孔裁剪策略。 */
    internal fun applyIgnoreNotch(ignore: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return
        val mode = if (ignore) {
            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        } else {
            // 关闭时用系统默认而非 MODE_NEVER，后者在虚拟窗口里可能挂载失败。
            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        }
        val params = window.attributes
        if (params.layoutInDisplayCutoutMode == mode) return
        params.layoutInDisplayCutoutMode = mode
        // 重新设置一次标志位，迫使系统按新模式重算窗口边界。
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        window.attributes = params
    }

    /** 在 DecorView 上接住 IME 动画，避免 ChatArea 自己重复观察窗口 inset。 */
    private fun installImeMotionListener() {
        val root = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            imeMotion.apply(insets)
            insets
        }
        ViewCompat.setWindowInsetsAnimationCallback(
            root,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    imeMotion.onPrepare(animation)
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>,
                ): WindowInsetsCompat = imeMotion.onProgress(insets)

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    imeMotion.onEnd(animation)
                }
            },
        )
        ViewCompat.requestApplyInsets(root)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> ZhiFrameTrace.markTouchDown()
            // 抬起时刻才是"用户完成点击"的那一瞬间：onClick 在抬起后才触发，
            // 所以「抬起 → 页面切完」才是用户说的"点完要等一会儿"。见 markTouchUp。
            MotionEvent.ACTION_UP -> {
                ZhiFrameTrace.markTouchUp()
                ZhiFrameTrace.stamp("up")
            }
            else -> Unit
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val root = findViewById<View>(android.R.id.content) ?: return
        ViewCompat.getRootWindowInsets(root)?.let(imeMotion::syncInsets)
        ViewCompat.requestApplyInsets(root)
    }

    override fun onResume() {
        super.onResume()
        // 主题可能在别处被改过（设置页 / 顶栏的循环按钮），回到前台时对齐一次。
        applyStatusBarAppearance()
        window.decorView.post {
            /* 保活恢复。 */
            val vm = viewModel.also { viewModelCreated = true }
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) vm.setAgentActivityForeground(true)
            openAgentActivity(intent, vm)
            vm.refreshAgentShizukuPermission()
            vm.refreshSharedStoragePermission()
            vm.resumeKeepAliveIfEnabled()
            // APK 安装权限被拒绝时，AndroidIntentBridge 会把安装 Intent 暂存起来并跳去系统设置页。
            val pending = runCatching { AndroidIntentBridge.resumePendingApkInstall(this) }
                .getOrElse { error ->
                    vm.reportExternalEvent("继续安装失败", error.message ?: "未知原因")
                    return@post
                } ?: return@post
            vm.reportExternalEvent(
                if (pending.isError) "继续安装失败" else "安装 APK",
                pending.content,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (viewModelCreated) openAgentActivity(intent, viewModel)
    }

    private fun openAgentActivity(intent: Intent, vm: WorkspaceViewModel) {
        val data = intent.data ?: return
        if (data.scheme != AgentLiveActivityService.LINK_SCHEME || data.host != AgentLiveActivityService.LINK_HOST) return
        val sessionId = when (intent.action) {
            AgentLiveActivityService.ACTION_OPEN -> intent.getStringExtra(AgentLiveActivityService.EXTRA_SESSION)
            Intent.ACTION_VIEW -> null
            else -> return
        }
        setIntent(Intent(this, MainActivity::class.java))
        vm.openAgentActivity(data.pathSegments.singleOrNull(), sessionId)
    }

    /** 退到后台时把去抖窗口里那次设置改动兑现。 */
    override fun onStop() {
        super.onStop()
        if (viewModelCreated) {
            viewModel.setAgentActivityForeground(false)
            viewModel.flushSettings()
        }
    }

    private fun applyStatusBarAppearance() {
        val mode = if (viewModelCreated) viewModel.state.value.themeMode else ZhiThemeMode.stored(this)
        val dark = ZhiThemeMode.resolve(mode, ZhiThemeMode.systemDark(this))
        ZhiThemeMode.appliedTo(this, dark)
        /* 顺手把深浅告诉沙箱。 */
        runCatching { SandboxThemeBridge.publishThemeDark(this, dark) }
    }
}
