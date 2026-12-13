package com.zhizhu.zhicode.compose.ui.mascot

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.Surface
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

/** 像素格目标边长：横屏放大一档，保持同一观感。 */
internal fun spiderCellTargetDp(wide: Boolean): Dp = if (wide) 2.25.dp else 1.75.dp

private val SpiderSlotHeightDp = 32.dp
private val SilkPullColor = Color(0xFFCBD5E1)
private val WanderEase = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
private const val TILT_DEADZONE_DEG = 18f
private const val TILT_SPAN_DEG = 32f
internal const val MAX_TILT_SLIDE_DP_PER_SEC = 520f
internal const val TILT_SURPRISE_SPEED_DP_THRESHOLD = 165f
private const val TILT_SURPRISE_HOLD_MS = 480L

/** 把重力向量换算到屏幕坐标：横屏时设备 X 轴是屏幕竖直方向，不能直接当左右倾角。 */
internal fun resolveSpiderTiltRate(gravity: FloatArray, rotation: Int): Float = when (rotation) {
    Surface.ROTATION_90 -> resolveSpiderTiltRate(-gravity[1], gravity[0], gravity[2])
    Surface.ROTATION_180 -> resolveSpiderTiltRate(-gravity[0], -gravity[1], gravity[2])
    Surface.ROTATION_270 -> resolveSpiderTiltRate(gravity[1], -gravity[0], gravity[2])
    else -> resolveSpiderTiltRate(gravity[0], gravity[1], gravity[2])
}

/** 把重力向量换算为带死区的横向滑动速率 [-1f..1f]；超过 18° 才随倾角加快滑行。 */
internal fun resolveSpiderTiltRate(gx: Float, gy: Float, gz: Float): Float {
    val norm = sqrt(gx * gx + gy * gy + gz * gz)
    if (norm < 1f) return 0f
    val tiltDeg = Math.toDegrees(atan2(-gx.toDouble(), hypot(gy.toDouble(), gz.toDouble()))).toFloat()
    val excess = abs(tiltDeg) - TILT_DEADZONE_DEG
    if (excess <= 0f) return 0f
    val t = (excess / TILT_SPAN_DEG).coerceIn(0f, 1f)
    return sign(tiltDeg) * t * (0.28f + 0.72f * t)
}

private fun canTiltPush(rate: Float, velDp: Float, xPx: Float, spanPx: Float): Boolean {
    val leftPx = -spanPx
    return ((rate < -0.001f || velDp < -4f) && xPx > leftPx + 0.05f) ||
        ((rate > 0.001f || velDp > 4f) && xPx < -0.05f)
}

internal fun topDockCardTopMargin(state: WorkspaceUiState): Dp = when {
    state.tasks.isNotEmpty() -> 8.dp
    state.planApproval != null -> 6.dp
    state.dockQuestion != null -> 6.dp
    state.message != null -> 6.dp
    else -> 4.dp
}

@Stable
internal class SpiderMascotController(
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private val stage = SpiderStage(nowMs = clockMs())
    private val events = SpiderEventTracker()

    var currentAnim by mutableStateOf(SpiderAnim.IDLE)
        private set
    var frameIndex by mutableIntStateOf(0)
        private set
    internal var extrasAllowed: Boolean = true
    internal var sleepOverlayOwnsSprite by mutableStateOf(false)
    internal var slotBottomInRootPx: Float = -1f
    internal var slotRightInRootPx: Float = -1f
    internal var dockCanvasOffsetYPx: Float = 0f
    internal var wanderOffsetXPx by mutableFloatStateOf(0f)
    internal var wanderMirrorX by mutableStateOf(false)
    private var lastLevel by mutableStateOf(SpiderLevel(SpiderState.IDLE, SpiderAnim.IDLE, 1))
    private var signalEpoch by mutableLongStateOf(0L)
    private var lastAwakeActivityAtMs: Long = 0L

    fun onUiState(state: WorkspaceUiState) {
        val now = clockMs()
        events.observe(state)?.let { moment ->
            stage.onMoment(moment, now)
        }
        val next = resolveSpiderLevel(state)
        if (next != lastLevel) {
            lastLevel = next
            step(now)
        } else if (stage.decide(now, next, extrasAllowed).anim != currentAnim) {
            step(now)
        }
    }

    fun notifyActivity() {
        val now = clockMs()
        val woke = stage.onUserActivity(now)
        if (woke) {
            step(now)
            return
        }
        if (now - lastAwakeActivityAtMs >= 250L) {
            lastAwakeActivityAtMs = now
            signalEpoch++
        }
    }

    fun onPoke(isLeftSide: Boolean) {
        val now = clockMs()
        stage.onPoke(isLeftSide, now)
        step(now)
    }

    fun onDragStart() {
        val now = clockMs()
        stage.onDragStart(now)
        step(now)
    }

    fun onDragEnd() {
        val now = clockMs()
        stage.onDragEnd(now)
        step(now)
    }

    fun onOneShotFinished(anim: SpiderAnim) {
        val now = clockMs()
        stage.onOneShotFinished(anim, now)
        step(now)
    }

    fun stepNow() {
        step(clockMs())
    }

    fun advanceFrame(): Boolean {
        val anim = currentAnim
        val nextFrame = frameIndex + 1
        if (nextFrame >= anim.frameCount) {
            if (anim.loop) {
                frameIndex = 0
                return false
            }
            return true
        }
        frameIndex = nextFrame
        return false
    }

    fun nextDecisionDelayMs(): Long? {
        val now = clockMs()
        val pick = stage.decide(now, lastLevel, extrasAllowed)
        val waitSettle = pick.anim != currentAnim && !stage.switchSettles(pick, now)
        val at = stage.nextDecisionAtMs(now, waitSettle)
        if (at == Long.MAX_VALUE) return null
        return (at - now).coerceAtLeast(16L)
    }

    internal fun scheduleKey(): Long = signalEpoch

    private fun step(now: Long) {
        val pick = stage.decide(now, lastLevel, extrasAllowed)
        if (stage.switchSettles(pick, now) && stage.commitShown(pick, now)) {
            currentAnim = pick.anim
            frameIndex = 0
        }
        signalEpoch++
    }
}

@Composable
internal fun rememberSpiderMascotController(): SpiderMascotController =
    remember { SpiderMascotController() }

/** 无侵入监听整屏触控/滑动，用于重置 15 秒睡眠计时并在休眠时惊醒。 */
internal fun Modifier.observeSpiderActivity(
    controller: SpiderMascotController,
    enabled: Boolean,
): Modifier {
    if (!enabled) return this
    return pointerInput(controller) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                controller.notifyActivity()
            }
        }
    }
}

/** 站在对话输入卡（或上方浮动卡片）右上沿的像素小蜘蛛（小织 Weavy）。 */
@Composable
internal fun SpiderMascotSlot(
    state: WorkspaceUiState,
    controller: SpiderMascotController,
    endCardInset: Dp,
    dark: Boolean,
    accentColor: Color,
    inkColor: Color,
    errorColor: Color,
    gyroEnabled: Boolean = false,
    wide: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val active = !state.settingsOpen && !state.sidebarOpen && !state.uiDebugOpen && !state.environmentOpen
    controller.extrasAllowed = active

    LaunchedEffect(controller, state) {
        controller.onUiState(state)
    }

    // 驱动当前动画帧步进；非循环动作播完尾帧后交回状态机。
    LaunchedEffect(controller, controller.currentAnim) {
        val anim = controller.currentAnim
        while (true) {
            delay(anim.frameMs)
            val ended = controller.advanceFrame()
            if (ended) {
                controller.onOneShotFinished(anim)
                break
            }
        }
    }

    // 单一调度定时器：负责 15s 休眠、随机彩蛋、Moment 过期及防抖回落。
    LaunchedEffect(controller, controller.scheduleKey(), controller.currentAnim, active) {
        if (!active) return@LaunchedEffect
        val delayMs = controller.nextDecisionDelayMs() ?: return@LaunchedEffect
        delay(delayMs)
        controller.stepNow()
    }

    val density = LocalDensity.current
    val cellPx = remember(density, wide) {
        with(density) { spiderCellTargetDp(wide).toPx() }.roundToInt().coerceAtLeast(1)
    }
    val canvasW = remember(density, cellPx) {
        with(density) { (SpiderSpriteData.GRID_WIDTH * cellPx).toDp() }
    }
    val canvasH = remember(density, cellPx) {
        with(density) { (SpiderSpriteData.GRID_HEIGHT * cellPx).toDp() }
    }

    val scope = rememberCoroutineScope()
    // 拖拽位移用普通状态同步累加，松手后再交给 Animatable 回弹。
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var slotWidthPx by remember { mutableFloatStateOf(0f) }

    var tiltRate by remember { mutableFloatStateOf(0f) }
    var gravitySliding by remember { mutableStateOf(false) }
    var gravitySurprised by remember { mutableStateOf(false) }
    var gravityMirrorX by remember { mutableStateOf(false) }
    var slideStep by remember { mutableIntStateOf(0) }

    val anim = controller.currentAnim
    val frame = controller.frameIndex
    val effectiveAnim = when {
        gravitySurprised -> SpiderAnim.WAKING
        gravitySliding -> SpiderAnim.IDLE_WALK
        else -> anim
    }
    val palette = rememberSpiderPalette(
        dark = dark,
        anim = effectiveAnim,
        accentColor = accentColor,
        inkColor = inkColor,
        errorColor = errorColor,
    )

    val endPadding = endCardInset + 24.dp
    val emptyBelowGroundDp = with(density) {
        ((SpiderSpriteData.GRID_HEIGHT - SpiderSpriteData.GROUND_ROW_BOTTOM) * cellPx).toDp()
    }
    // 让站立脚底精准踩在上方卡片的顶边平面。
    val cardTopMargin by animateDpAsState(topDockCardTopMargin(state), label = "spiderCardTopMargin")
    val canvasOffsetY = cardTopMargin + emptyBelowGroundDp
    controller.dockCanvasOffsetYPx = with(density) { canvasOffsetY.toPx() }

    // 站立时小织左缘相对 slot 左缘的位置；可走范围不能超过它，否则会走出对话列盖到侧栏。
    val standLeftDp = if (slotWidthPx > 0f) {
        with(density) { (slotWidthPx - with(density) { (endPadding + canvasW).toPx() }).toDp() }
    } else {
        0.dp
    }
    val cardFlatSpanPx = if (slotWidthPx > 0f) {
        (slotWidthPx - with(density) { (endPadding + canvasW + endCardInset + 24.dp).toPx() })
            .coerceAtMost(with(density) { standLeftDp.toPx() })
            .coerceAtLeast(0f)
    } else {
        with(density) { 96.dp.toPx() }
    }
    val currentCardFlatSpanPx by rememberUpdatedState(cardFlatSpanPx)

    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(context, view, gyroEnabled, active) {
        if (!gyroEnabled || !active) {
            tiltRate = 0f
            return@DisposableEffect onDispose {}
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            tiltRate = 0f
            return@DisposableEffect onDispose {}
        }
        val isRawAccel = sensor.type == Sensor.TYPE_ACCELEROMETER
        var gx = 0f
        var gy = 0f
        var gz = 0f
        var primed = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val vx = event.values[0]
                val vy = event.values[1]
                val vz = event.values[2]
                if (!isRawAccel || !primed) {
                    gx = vx; gy = vy; gz = vz; primed = true
                } else {
                    gx = gx * 0.84f + vx * 0.16f
                    gy = gy * 0.84f + vy * 0.16f
                    gz = gz * 0.84f + vz * 0.16f
                }
                tiltRate = resolveSpiderTiltRate(floatArrayOf(gx, gy, gz), view.display?.rotation ?: Surface.ROTATION_0)
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            tiltRate = 0f
        }
    }

    LaunchedEffect(controller, gyroEnabled, active) {
        if (!gyroEnabled || !active) {
            gravitySliding = false
            gravitySurprised = false
            return@LaunchedEffect
        }
        var velocityDpPerSec = 0f
        var surprisedUntilMs = 0L
        while (true) {
            snapshotFlow {
                !controller.sleepOverlayOwnsSprite &&
                    canTiltPush(tiltRate, 0f, controller.wanderOffsetXPx, currentCardFlatSpanPx)
            }.first { it }

            var prevNanos = 0L
            var stepAccum = 0f
            while (true) {
                val nowNanos = withFrameNanos { it }
                val nowMs = SystemClock.uptimeMillis()
                if (controller.sleepOverlayOwnsSprite) break

                val spanPx = currentCardFlatSpanPx
                val boundLeft = -spanPx
                val rate = tiltRate

                if (prevNanos != 0L) {
                    val dt = ((nowNanos - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    if (dt > 0.0001f) {
                        if (abs(rate) > 0.001f) {
                            val targetVelDp = rate * MAX_TILT_SLIDE_DP_PER_SEC
                            val blend = (14f * dt).coerceIn(0f, 1f)
                            velocityDpPerSec += (targetVelDp - velocityDpPerSec) * blend
                        } else {
                            // 回正后快速衰减惯性并平滑刹停
                            velocityDpPerSec *= (1f - 9f * dt).coerceIn(0f, 1f)
                            if (abs(velocityDpPerSec) < 4f) velocityDpPerSec = 0f
                        }

                        val prevX = controller.wanderOffsetXPx
                        val deltaPx = with(density) { velocityDpPerSec.dp.toPx() } * dt
                        val nextX = (prevX + deltaPx).coerceIn(boundLeft, 0f)
                        val movedPx = nextX - prevX
                        val moving = abs(movedPx) > 0.05f
                        controller.wanderOffsetXPx = nextX

                        // 抵边停止后清零惯性，避免贴边继续算速度
                        if (!moving && (
                                (velocityDpPerSec < 0f && nextX <= boundLeft + 0.05f) ||
                                    (velocityDpPerSec > 0f && nextX >= -0.05f)
                                )
                        ) {
                            velocityDpPerSec = 0f
                        }

                        gravitySliding = moving
                        if (moving) {
                            gravityMirrorX = movedPx > 0f
                            val actualSpeedDp = abs(movedPx) / (density.density * dt)
                            if (actualSpeedDp >= TILT_SURPRISE_SPEED_DP_THRESHOLD) {
                                surprisedUntilMs = nowMs + TILT_SURPRISE_HOLD_MS
                            }
                            val stepIntervalSec = if (actualSpeedDp >= TILT_SURPRISE_SPEED_DP_THRESHOLD) 0.08f else 0.11f
                            stepAccum += dt
                            if (stepAccum >= stepIntervalSec) {
                                stepAccum = 0f
                                slideStep = (slideStep + 1) and 3
                            }
                        } else if (nowMs < surprisedUntilMs) {
                            stepAccum += dt
                            if (stepAccum >= 0.11f) {
                                stepAccum = 0f
                                slideStep = (slideStep + 1) and 3
                            }
                        }
                    }
                }
                prevNanos = nowNanos
                val surprisingNow = nowMs < surprisedUntilMs
                gravitySurprised = surprisingNow
                if (!canTiltPush(rate, velocityDpPerSec, controller.wanderOffsetXPx, spanPx) && !surprisingNow) {
                    break
                }
            }

            gravitySliding = false
            gravitySurprised = false
            velocityDpPerSec = 0f
            surprisedUntilMs = 0L
        }
    }

    val isTilting = gyroEnabled && abs(tiltRate) > 0.001f
    val isWalking = anim == SpiderAnim.IDLE_WALK && !isTilting && !gravitySliding && !gravitySurprised
    LaunchedEffect(controller, isWalking) {
        if (!isWalking) {
            controller.wanderMirrorX = false
            return@LaunchedEffect
        }
        val maxLeftPx = currentCardFlatSpanPx.coerceAtMost(with(density) { 120.dp.toPx() })
        val minStepPx = with(density) { 26.dp.toPx() }
        if (maxLeftPx < minStepPx) return@LaunchedEffect
        val startX = controller.wanderOffsetXPx
        val targetX = if (startX > -maxLeftPx * 0.45f) {
            -(maxLeftPx * (0.55f + 0.40f * Math.random().toFloat()))
        } else {
            -(maxLeftPx * (0.05f + 0.35f * Math.random().toFloat()))
        }
        controller.wanderMirrorX = targetX > startX
        val walker = Animatable(startX)
        walker.animateTo(
            targetValue = targetX,
            animationSpec = tween(
                durationMillis = (SpiderAnim.IDLE_WALK.frameCount * SpiderAnim.IDLE_WALK.frameMs).toInt(),
                easing = WanderEase,
            ),
        ) {
            controller.wanderOffsetXPx = value
        }
        controller.wanderMirrorX = false
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SpiderSlotHeightDp)
            .zIndex(2f)
            .onGloballyPositioned { coords ->
                slotWidthPx = coords.size.width.toFloat()
                controller.slotBottomInRootPx = coords.positionInRoot().y + coords.size.height
                controller.slotRightInRootPx = coords.positionInRoot().x + coords.size.width
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        if (!controller.sleepOverlayOwnsSprite) {
            val pull = dragOffset
            val maxDownPx = with(density) { 46.dp.toPx() }
            val minUpPx = with(density) { -22.dp.toPx() }
            // 拖拽横向范围跟地面实际可走宽度一致，避免在横屏里被写死的窄区间卡住。
            val maxLeftPx = -maxOf(cardFlatSpanPx, with(density) { 26.dp.toPx() })
            val maxRightPx = with(density) { 12.dp.toPx() }

            // 向下拖拽时，从顶边锚点拉伸出一根像素蛛丝连向小织背部。
            if (pull.y > cellPx.toFloat()) {
                val silkWidth = with(density) { cellPx.toDp() }
                val silkHeight = with(density) { pull.y.toDp() }
                val silkEndPad = endPadding + canvasW / 2 - with(density) { (controller.wanderOffsetXPx + pull.x + cellPx).toDp() }
                Canvas(
                    modifier = Modifier
                        .wrapContentSize(align = Alignment.BottomEnd, unbounded = true)
                        .padding(end = silkEndPad.coerceAtLeast(0.dp))
                        .offset(y = canvasOffsetY - canvasH + silkHeight)
                        .size(width = silkWidth, height = silkHeight),
                ) {
                    drawRect(color = SilkPullColor, size = Size(cellPx.toFloat(), size.height))
                }
            }

            Canvas(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.BottomEnd, unbounded = true)
                    .padding(end = endPadding)
                    .offset(y = canvasOffsetY)
                    .offset { IntOffset((controller.wanderOffsetXPx + pull.x).roundToInt(), pull.y.roundToInt()) }
                    .size(width = canvasW, height = canvasH)
                    .semantics { contentDescription = "小织（Weavy）" }
                    .pointerInput(controller) {
                        // 半档滑动阈值就接管：小织贴在卡片上沿，等满档容易被下层列表抢走。
                        val slop = viewConfiguration.touchSlop * 0.5f
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            controller.notifyActivity()
                            val startPos = down.position
                            var accumulated = Offset.Zero
                            // 跟手位移在指针协程里直接写状态，异步提交会读到过期值丢位移。
                            var dragPos = dragOffset
                            var lifted = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val delta = change.position - change.previousPosition
                                    accumulated += delta
                                    if (!lifted && hypot(accumulated.x, accumulated.y) >= slop) {
                                        lifted = true
                                        isDragging = true
                                        controller.onDragStart()
                                    }
                                    if (lifted) {
                                        change.consume()
                                        dragPos = Offset(
                                            x = (dragPos.x + delta.x).coerceIn(maxLeftPx, maxRightPx),
                                            y = (dragPos.y + delta.y).coerceIn(minUpPx, maxDownPx),
                                        )
                                        dragOffset = dragPos
                                    }
                                }
                                if (!lifted && !isDragging) {
                                    controller.onPoke(isLeftSide = startPos.x < size.width / 2f)
                                }
                            } finally {
                                if (lifted) {
                                    isDragging = false
                                    controller.onDragEnd()
                                    scope.launch {
                                        Animatable(dragOffset, Offset.VectorConverter).animateTo(
                                            targetValue = Offset.Zero,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ) {
                                            dragOffset = value
                                        }
                                    }
                                }
                            }
                        }
                    },
            ) {
                val activeRuns = when {
                    gravitySurprised -> SpiderAnim.WAKING.runsAt(1 + (slideStep and 1) * 2)
                    gravitySliding -> SpiderAnim.IDLE_WALK.runsAt(slideStep)
                    else -> anim.runsAt(frame)
                }
                val activeMirror = when {
                    gravitySurprised -> false
                    gravitySliding -> gravityMirrorX
                    else -> isWalking && controller.wanderMirrorX
                }
                drawSpiderRuns(
                    runs = activeRuns,
                    palette = palette,
                    step = cellPx.toFloat(),
                    mirrorX = activeMirror,
                )
            }
        }
    }
}

/** 15 秒无操作休眠覆盖层：右缘缓慢爬行上顶、拉丝倒挂打盹，点击惊醒时丝线断开掉落。 */
private class SleepPoseTrack {
    var left: Float = 0f
    var top: Float = 0f
    var hasSilk: Boolean = false
    var progress: Float = 0f
    var wasSleeping: Boolean = false
}

@Composable
internal fun SpiderSleepOverlay(
    controller: SpiderMascotController,
    topInset: Dp,
    endCardInset: Dp,
    dark: Boolean,
    accentColor: Color,
    inkColor: Color,
    errorColor: Color,
    wide: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var containerTopInRootPx by remember { mutableFloatStateOf(0f) }
    var containerLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var containerSizePx by remember { mutableStateOf(Pair(0f, 0f)) }
    val sleeping = controller.currentAnim == SpiderAnim.SLEEPING
    val transition = remember { Animatable(0f) }
    val drop = remember { Animatable(1f) }
    val poseTrack = remember { SleepPoseTrack() }
    var dropActive by remember { mutableStateOf(false) }
    var dropFromLeft by remember { mutableFloatStateOf(0f) }
    var dropFromTop by remember { mutableFloatStateOf(0f) }
    var dropHadSilk by remember { mutableStateOf(false) }

    LaunchedEffect(sleeping) {
        if (sleeping) {
            dropActive = false
            drop.snapTo(1f)
            poseTrack.wasSleeping = true
            poseTrack.progress = 0f
            controller.sleepOverlayOwnsSprite = true
            transition.snapTo(0f)
            transition.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 5_200, easing = LinearEasing),
            )
            return@LaunchedEffect
        }

        val hadClimbed = poseTrack.wasSleeping && poseTrack.progress > 0.14f
        poseTrack.wasSleeping = false
        transition.snapTo(0f)
        if (hadClimbed) {
            dropFromLeft = poseTrack.left
            dropFromTop = poseTrack.top
            dropHadSilk = poseTrack.hasSilk
            controller.wanderOffsetXPx = 0f
            dropActive = true
            controller.sleepOverlayOwnsSprite = true
            drop.snapTo(0f)
            drop.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 780, easing = LinearEasing),
            )
            dropActive = false
        }
        controller.sleepOverlayOwnsSprite = false
    }

    val density = LocalDensity.current
    val cellPx = remember(density, wide) {
        with(density) { spiderCellTargetDp(wide).toPx() }.roundToInt().coerceAtLeast(1)
    }
    val anim = controller.currentAnim
    val frame = controller.frameIndex
    val palette = rememberSpiderPalette(
        dark = dark,
        anim = anim,
        accentColor = accentColor,
        inkColor = inkColor,
        errorColor = errorColor,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(2f)
            .onGloballyPositioned { coords ->
                containerTopInRootPx = coords.positionInRoot().y
                containerLeftInRootPx = coords.positionInRoot().x
                containerSizePx = coords.size.width.toFloat() to coords.size.height.toFloat()
            },
    ) {
        if ((!sleeping && !dropActive) || containerSizePx.first <= 0f) return@Box

        val step = cellPx.toFloat()
        val canvasWpx = SpiderSpriteData.GRID_WIDTH * step
        val canvasHpx = SpiderSpriteData.GRID_HEIGHT * step
        val boxW = containerSizePx.first
        val boxH = containerSizePx.second
        val topInsetPx = with(density) { topInset.toPx() }
        val endPadPx = with(density) { (endCardInset + 24.dp).toPx() }
        val hangDropPx = with(density) { 42.dp.toPx() }
        val silkColor = (if (dark) SilkPullColor else Color(0xFF94A3B8)).copy(alpha = 0.78f)

        val fallbackStartTop = (boxH - with(density) { 120.dp.toPx() }).coerceAtLeast(topInsetPx)
        val measuredStartTop = if (controller.slotBottomInRootPx > 0f) {
            controller.slotBottomInRootPx - containerTopInRootPx + controller.dockCanvasOffsetYPx - canvasHpx
        } else {
            fallbackStartTop
        }

        // 站立落点取 slot 实测右缘；爬墙仍贴容器右缘，横屏窄对话列里两者才各自对齐。
        val standRight = if (controller.slotRightInRootPx > 0f) {
            (controller.slotRightInRootPx - containerLeftInRootPx).coerceIn(0f, boxW)
        } else {
            boxW
        }
        val startLeft = (standRight - endPadPx - canvasWpx).coerceAtLeast(0f)
        val wallLeft = (boxW - canvasWpx).coerceAtLeast(0f)
        val wanderStartLeft = (startLeft + controller.wanderOffsetXPx).coerceIn(0f, wallLeft)
        val ceilingTop = topInsetPx
        val hangFinalTop = topInsetPx + hangDropPx

        if (sleeping) {
            val p = transition.value
            val climbFrame = (p * 52f).toInt() and 3
            val walkFrame = (p * 44f).toInt() and 3
            val (curLeft, curTop, runs, mirror) = when {
                p < 0.12f -> {
                    val t = WanderEase.transform(p / 0.12f)
                    Quad(
                        wanderStartLeft + (wallLeft - wanderStartLeft) * t,
                        measuredStartTop,
                        SpiderAnim.IDLE_WALK.runsAt(walkFrame),
                        true,
                    )
                }
                p < 0.74f -> {
                    val t = (p - 0.12f) / 0.62f
                    Quad(
                        wallLeft,
                        measuredStartTop + (ceilingTop - measuredStartTop) * t,
                        SpiderSpriteData.climbingRuns(climbFrame),
                        false,
                    )
                }
                p < 0.85f -> {
                    val t = WanderEase.transform((p - 0.74f) / 0.11f)
                    Quad(
                        wallLeft + (startLeft - wallLeft) * t,
                        ceilingTop,
                        SpiderSpriteData.ceilingCrawlRuns(climbFrame),
                        false,
                    )
                }
                else -> {
                    val t = ((p - 0.85f) / 0.15f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - t) * (1f - t)
                    Quad(
                        startLeft,
                        ceilingTop + (hangFinalTop - ceilingTop) * eased,
                        SpiderAnim.SLEEPING.runsAt(frame),
                        false,
                    )
                }
            }
            poseTrack.left = curLeft
            poseTrack.top = curTop
            poseTrack.hasSilk = p >= 0.85f
            poseTrack.progress = p

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (p >= 0.85f) {
                    val silkX = curLeft + SpiderSpriteData.SLEEP_SILK_COL * step
                    val silkEndY = (curTop + step).coerceAtLeast(topInsetPx)
                    if (silkEndY > topInsetPx) {
                        drawRect(
                            color = silkColor,
                            topLeft = Offset(silkX, topInsetPx),
                            size = Size(step, silkEndY - topInsetPx),
                        )
                    }
                }
                drawSpiderRuns(runs, palette, step, origin = Offset(curLeft, curTop), mirrorX = mirror)
            }
            return@Box
        }

        // 惊醒坠落：断丝回弹收缩 + 重力垂直下落 + 落地回弹惊醒。
        val d = drop.value
        val fallStartTop = dropFromTop
        val targetBottomTop = measuredStartTop.coerceAtLeast(fallStartTop)
        val (curLeft, curTop, runs) = when {
            d < 0.18f -> {
                val snapDrop = (d / 0.18f) * 4f * step
                Triple(dropFromLeft, fallStartTop + snapDrop, SpiderAnim.DRAG.runsAt(0))
            }
            d < 0.80f -> {
                val g = ((d - 0.18f) / 0.62f).coerceIn(0f, 1f)
                val yFactor = g * g
                val curX = dropFromLeft + (startLeft - dropFromLeft) * g
                val curY = fallStartTop + 4f * step + (targetBottomTop - (fallStartTop + 4f * step)) * yFactor
                val fallFrame = (g * 5f).toInt()
                Triple(curX, curY, SpiderAnim.DRAG.runsAt(fallFrame))
            }
            else -> {
                val b = ((d - 0.80f) / 0.20f).coerceIn(0f, 1f)
                val bounce = kotlin.math.sin(b * Math.PI).toFloat() * with(density) { 4.dp.toPx() }
                Triple(startLeft, targetBottomTop - bounce, SpiderAnim.WAKING.runsAt(3))
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (dropHadSilk && d < 0.50f) {
                val retract = (d / 0.50f).coerceIn(0f, 1f)
                val stubLen = ((fallStartTop - topInsetPx) * 0.45f) * (1f - retract)
                if (stubLen > step) {
                    val silkX = dropFromLeft + SpiderSpriteData.SLEEP_SILK_COL * step
                    drawRect(
                        color = silkColor.copy(alpha = (1f - retract) * 0.78f),
                        topLeft = Offset(silkX, topInsetPx),
                        size = Size(step, stubLen),
                    )
                }
            }
            drawSpiderRuns(runs, palette, step, origin = Offset(curLeft, curTop))
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun DrawScope.drawSpiderRuns(
    runs: IntArray,
    palette: Array<Color>,
    step: Float,
    origin: Offset = Offset.Zero,
    mirrorX: Boolean = false,
) {
    for (packed in runs) {
        val x = SpiderSpriteData.unpackX(packed)
        val y = SpiderSpriteData.unpackY(packed)
        val len = SpiderSpriteData.unpackLen(packed)
        val colIdx = SpiderSpriteData.unpackColorOrdinal(packed)
        val drawX = if (mirrorX) SpiderSpriteData.GRID_WIDTH - (x + len) else x
        drawRect(
            color = palette[colIdx],
            topLeft = Offset(origin.x + drawX * step, origin.y + y * step),
            size = Size(len * step, step),
        )
    }
}

@Composable
private fun rememberSpiderPalette(
    dark: Boolean,
    anim: SpiderAnim,
    accentColor: Color,
    inkColor: Color,
    errorColor: Color,
): Array<Color> {
    val bodyA = if (dark) Color(0xFF424864) else Color(0xFF373C54)
    val shadowD = if (dark) Color(0xFF282C3F) else Color(0xFF212536)
    val sheenH = if (dark) Color(0xFF6A749C) else Color(0xFF5B6488)
    val eyeE = Color(0xFFF8FAFC)
    val shutK = Color(0xFF141620)
    val silkW = Color(0xFFCBD5E1)
    val dynamicInk = when (anim) {
        SpiderAnim.ERROR -> errorColor
        SpiderAnim.THINKING,
        SpiderAnim.TYPING,
        SpiderAnim.SEARCHING,
        SpiderAnim.CONDUCTING,
        SpiderAnim.MUSIC,
        SpiderAnim.BUILDING,
        SpiderAnim.COMPACTING,
        SpiderAnim.NOTIFICATION,
        SpiderAnim.ASKING,
        SpiderAnim.HAPPY,
        SpiderAnim.WAKING,
        SpiderAnim.TICKLE,
        -> accentColor
        else -> inkColor
    }
    return remember(bodyA, shadowD, sheenH, dynamicInk) {
        arrayOf(bodyA, shadowD, sheenH, eyeE, shutK, silkW, dynamicInk)
    }
}
