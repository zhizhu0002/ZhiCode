package com.zhizhu.zhicode.compose.ui

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhizhu.zhicode.compose.BuildConfig
import com.zhizhu.zhicode.compose.R
import com.zhizhu.zhicode.compose.runtime.StartupPhase
import kotlinx.coroutines.delay
import kotlin.math.sin

private val revealEasing = CubicBezierEasing(0.30f, 0f, 0.20f, 1f)

@Composable
internal fun StartupAnimation(
    phase: StartupPhase,
    dark: Boolean,
    backdrop: Color,
    onOobeFaded: () -> Unit,
    onOobeEntered: () -> Unit,
    onFinished: (StartupPhase) -> Unit,
    content: @Composable () -> Unit,
) {
    val active = phase != StartupPhase.Idle
    val oobeFade = phase == StartupPhase.OobeFade
    val failed = phase == StartupPhase.Failed || phase == StartupPhase.OobeFailed
    val context = LocalContext.current
    val shader = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { FlowRevealShader(context) }
                .onFailure { Log.w("ZhiStartup", "FlowReveal shader unavailable", it) }
                .getOrNull()
        } else null
    }
    val reveal = remember(active) { Animatable(0f) }
    val entry = remember(active) { Animatable(if (oobeFade) 0f else 1f) }
    val caption = remember(active) { Animatable(0f) }
    var center by remember(active) { mutableStateOf(Offset(0.5f, 0.5f)) }
    var time by remember(active) { mutableFloatStateOf(6f) }
    var revealing by remember(active) { mutableStateOf(false) }
    val blendPage = shader != null && (oobeFade || revealing)
    var minimumPlayed by remember(active) { mutableStateOf(false) }
    val confirm = minimumPlayed && (phase == StartupPhase.OobeReady || failed)
    val canConfirm by rememberUpdatedState(confirm)
    val currentPhase by rememberUpdatedState(phase)
    val currentClick by rememberUpdatedState(onOobeEntered)
    val currentFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        if (BuildConfig.DEBUG) Log.d("ZhiStartup", "Flow started")
        delay(700)
        minimumPlayed = true
    }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var lastFrame = 0L
        var direction = 1f
        while (true) {
            withFrameNanos { frame ->
                if (lastFrame == 0L) lastFrame = frame
                val elapsed = frame - lastFrame
                if (elapsed >= 30_000_000L) {
                    time += (elapsed * 1e-9f).coerceAtMost(0.05f) * direction
                    if (time >= 120f) direction = -1f
                    if (time <= 2f) direction = 1f
                    lastFrame = frame
                }
            }
        }
    }
    LaunchedEffect(oobeFade) {
        if (!oobeFade) return@LaunchedEffect
        entry.animateTo(1f, tween(360, easing = revealEasing))
        onOobeFaded()
    }
    LaunchedEffect(confirm) {
        caption.animateTo(if (confirm) 1f else 0f, tween(250))
        if (confirm && BuildConfig.DEBUG) Log.d("ZhiStartup", "Completion shown: $phase")
    }
    LaunchedEffect(phase, minimumPlayed) {
        if (phase != StartupPhase.OobeReveal && (phase != StartupPhase.Ready || !minimumPlayed)) {
            return@LaunchedEffect
        }
        if (BuildConfig.DEBUG) Log.d("ZhiStartup", "Reveal started: $phase")
        revealing = true
        val duration = if (phase == StartupPhase.OobeReveal) 1150 else 1500
        reveal.animateTo(1f, tween(if (shader != null) duration else 350, easing = revealEasing))
        if (BuildConfig.DEBUG) Log.d("ZhiStartup", "Reveal finished: $phase")
        onFinished(phase)
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().then(
                if (active) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier,
            ).then(
                if (blendPage) Modifier.graphicsLayer {
                    if (size.width > 0 && size.height > 0) {
                        renderEffect = shader.frame(size.width, size.height, time, dark, entry.value, reveal.value, center)
                    }
                }.background(backdrop) else Modifier,
            ),
        ) { content() }
        if (active) {
            BackHandler { }
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { point ->
                            if (!canConfirm) return@detectTapGestures
                            when (currentPhase) {
                                StartupPhase.OobeReady, StartupPhase.OobeFailed -> {
                                    center = Offset(point.x / size.width, point.y / size.height)
                                    currentClick()
                                }
                                StartupPhase.Failed -> currentFinished(StartupPhase.Failed)
                                else -> Unit
                            }
                        }
                    }
                    .semantics(mergeDescendants = true) {
                        if (confirm) onClick {
                            if (phase == StartupPhase.Failed) onFinished(phase) else onOobeEntered()
                            true
                        }
                    },
            ) {
                if (shader != null) {
                    if (!blendPage) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawIntoCanvas { shader.drawGlow(it.nativeCanvas, size.width, size.height, time, dark) }
                        }
                    }
                } else {
                    FallbackGlow(dark, { time }) { entry.value * (1f - reveal.value) }
                }
                if (confirm || phase == StartupPhase.OobeReveal) {
                    val color = if (dark) Color.White else Color(0xff24184b)
                    Column(
                        Modifier.align(Alignment.Center).systemBarsPadding().padding(horizontal = 24.dp)
                            .graphicsLayer { alpha = caption.value },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicText(
                            if (failed) "运行环境启动失败" else "软件已初始化完毕",
                            style = TextStyle(color, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                        )
                        BasicText(
                            "点击任意处进入软件",
                            style = TextStyle(color.copy(alpha = 0.85f), fontSize = 15.sp, textAlign = TextAlign.Center),
                        )
                    }
                }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class FlowRevealShader(context: Context) {
    private val shader = RuntimeShader(
        context.resources.openRawResource(R.raw.flow_reveal).bufferedReader().use { it.readText() },
    ).apply {
        val black = android.graphics.Color.BLACK
        setInputShader("uPage", LinearGradient(0f, 0f, 1f, 0f, black, black, Shader.TileMode.CLAMP))
    }
    private val paint = Paint().apply { shader = this@FlowRevealShader.shader }

    fun drawGlow(canvas: android.graphics.Canvas, width: Float, height: Float, time: Float, dark: Boolean) {
        setUniforms(width, height, time, dark, 1f, 0f, Offset(0.5f, 0.5f))
        canvas.drawPaint(paint)
    }

    fun frame(
        width: Float,
        height: Float,
        time: Float,
        dark: Boolean,
        entry: Float,
        reveal: Float,
        center: Offset,
    ): RenderEffect {
        setUniforms(width, height, time, dark, entry, reveal, center)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "uPage").asComposeRenderEffect()
    }

    private fun setUniforms(
        width: Float,
        height: Float,
        time: Float,
        dark: Boolean,
        entry: Float,
        reveal: Float,
        center: Offset,
    ) {
        shader.setFloatUniform("uResolution", width, height)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uDark", if (dark) 1f else 0f)
        shader.setFloatUniform("uEntry", entry)
        shader.setFloatUniform("uReveal", reveal)
        shader.setFloatUniform("uCenter", center.x, center.y)
    }
}

@Composable
private fun FallbackGlow(dark: Boolean, time: () -> Float, opacity: () -> Float) {
    val colors = remember(dark) {
        if (dark) listOf(Color(0xff172f75), Color(0xff1c6190), Color(0xff332164))
        else listOf(Color(0xffffb7bd), Color(0xffb3b9f5), Color(0xff766de1))
    }
    Canvas(Modifier.fillMaxSize()) {
        val shift = (0.5f + 0.5f * sin(time() * 0.6f)) * size.width
        drawRect(
            Brush.linearGradient(colors, Offset(shift, 0f), Offset(size.width - shift, size.height)),
            alpha = opacity(),
        )
    }
}
