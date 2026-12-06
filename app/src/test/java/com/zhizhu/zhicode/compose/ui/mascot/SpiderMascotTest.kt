package com.zhizhu.zhicode.compose.ui.mascot

import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ChoiceIntent
import com.zhizhu.zhicode.compose.model.ChoiceOption
import com.zhizhu.zhicode.compose.model.ChoicePickerState
import com.zhizhu.zhicode.compose.model.PermissionRequest
import com.zhizhu.zhicode.compose.model.PlanApproval
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpiderMascotTest {

    @Test
    fun `全部动画帧库边界与元信息合法`() {
        for (anim in SpiderAnim.entries) {
            assertTrue("${anim.name} frameCount > 0", anim.frameCount > 0)
            assertTrue("${anim.name} frameMs > 0", anim.frameMs > 0)
            for (idx in 0 until anim.frameCount) {
                val runs = anim.runsAt(idx)
                assertTrue("${anim.name}[$idx] 非空", runs.isNotEmpty())
                for (packed in runs) {
                    val x = SpiderSpriteData.unpackX(packed)
                    val y = SpiderSpriteData.unpackY(packed)
                    val len = SpiderSpriteData.unpackLen(packed)
                    val col = SpiderSpriteData.unpackColorOrdinal(packed)
                    assertTrue(x >= 0 && x + len <= SpiderSpriteData.GRID_WIDTH)
                    assertTrue(y in 0 until SpiderSpriteData.GRID_HEIGHT)
                    assertTrue(len >= 1)
                    assertTrue(col in SpiderColor.entries.indices)
                }
            }
        }
        assertTrue(SpiderAnim.HAPPY.loop)
        assertTrue(SpiderAnim.ASKING.loop)
        assertTrue(SpiderAnim.ERROR.loop)
        for (step in 0..3) {
            val climbRuns = SpiderSpriteData.climbingRuns(step)
            assertTrue(climbRuns.isNotEmpty())
            val ceilRuns = SpiderSpriteData.ceilingCrawlRuns(step)
            assertTrue(ceilRuns.isNotEmpty())
            for (packed in climbRuns + ceilRuns) {
                val x = SpiderSpriteData.unpackX(packed)
                val y = SpiderSpriteData.unpackY(packed)
                val len = SpiderSpriteData.unpackLen(packed)
                assertTrue(x >= 0 && x + len <= SpiderSpriteData.GRID_WIDTH)
                assertTrue(y in 0 until SpiderSpriteData.GRID_HEIGHT)
            }
        }
        val sleepRuns = SpiderAnim.SLEEPING.runsAt(0)
        assertTrue(
            sleepRuns.any {
                SpiderSpriteData.unpackX(it) == SpiderSpriteData.SLEEP_SILK_COL &&
                    SpiderSpriteData.unpackY(it) == 0 &&
                    SpiderSpriteData.unpackColorOrdinal(it) == SpiderColor.W.ordinal
            },
        )
    }

    @Test
    fun `状态解析覆盖待确认 压缩 并发 写码 构建 搜索 思考与待机`() {
        assertEquals(SpiderAnim.IDLE, resolveSpiderLevel(WorkspaceUiState()).anim)

        assertEquals(
            SpiderAnim.THINKING,
            resolveSpiderLevel(WorkspaceUiState(composerBusy = true, modelWaitLabel = "正在连接…")).anim,
        )

        val thinkingBlockState = WorkspaceUiState(
            composerBusy = true,
            workingStatus = null,
            transcript = listOf(
                ChatItem(
                    id = "a1",
                    kind = ChatKind.ASSISTANT,
                    streaming = true,
                    blocks = listOf(ChatBlock.Thinking(id = "tb1", text = "分析中", streaming = true)),
                ),
            ),
        )
        assertEquals(SpiderAnim.THINKING, resolveSpiderLevel(thinkingBlockState).anim)

        val typingState = WorkspaceUiState(
            composerBusy = true,
            workingStatus = "正在回复…",
            transcript = listOf(
                ChatItem(
                    id = "a1",
                    kind = ChatKind.ASSISTANT,
                    streaming = true,
                    blocks = listOf(ChatBlock.Text(id = "t1", text = "hello", streaming = true)),
                ),
            ),
        )
        assertEquals(SpiderAnim.TYPING, resolveSpiderLevel(typingState).anim)

        val buildingState = WorkspaceUiState(
            composerBusy = true,
            transcript = listOf(
                ChatItem(
                    id = "a1",
                    kind = ChatKind.ASSISTANT,
                    blocks = listOf(
                        ChatBlock.Tool(
                            id = "tool1",
                            activity = ToolActivity(
                                id = "tool1",
                                toolName = "Bash",
                                displayName = "终端命令",
                                kind = ToolKind.COMMAND,
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(SpiderAnim.BUILDING, resolveSpiderLevel(buildingState).anim)

        val editingState = WorkspaceUiState(
            composerBusy = true,
            transcript = listOf(
                ChatItem(
                    id = "a1",
                    kind = ChatKind.ASSISTANT,
                    blocks = listOf(
                        ChatBlock.Tool(
                            id = "toolEdit",
                            activity = ToolActivity(
                                id = "toolEdit",
                                toolName = "Edit",
                                displayName = "编辑文件",
                                kind = ToolKind.EDIT,
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(SpiderAnim.TYPING, resolveSpiderLevel(editingState).anim)

        val searchingState = WorkspaceUiState(
            composerBusy = true,
            transcript = listOf(
                ChatItem(
                    id = "a1",
                    kind = ChatKind.ASSISTANT,
                    blocks = listOf(
                        ChatBlock.Tool(
                            id = "tool2",
                            activity = ToolActivity(
                                id = "tool2",
                                toolName = "Grep",
                                displayName = "搜索",
                                kind = ToolKind.SEARCH,
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(SpiderAnim.SEARCHING, resolveSpiderLevel(searchingState).anim)

        val multiTaskState = buildingState.copy(
            tasks = listOf(
                AgentTask(title = "A", state = TaskState.RUNNING),
                AgentTask(title = "B", state = TaskState.RUNNING),
            ),
        )
        assertEquals(SpiderAnim.CONDUCTING, resolveSpiderLevel(multiTaskState).anim)

        val compactingState = multiTaskState.copy(workingStatus = "正在整理项目说明…")
        assertEquals(SpiderAnim.COMPACTING, resolveSpiderLevel(compactingState).anim)

        val askingState = compactingState.copy(
            choicePicker = ChoicePickerState(
                title = "请确认实现方式",
                options = listOf(ChoiceOption(label = "方案 A")),
                intent = ChoiceIntent.QUESTION,
            ),
        )
        assertEquals(SpiderAnim.ASKING, resolveSpiderLevel(askingState).anim)

        val planState = compactingState.copy(
            planApproval = PlanApproval(
                id = "pa1",
                title = "计划",
                body = "ok",
                revision = 1,
            ),
        )
        assertEquals(SpiderAnim.ASKING, resolveSpiderLevel(planState).anim)

        val permissionState = askingState.copy(
            permissionRequest = PermissionRequest(
                id = "p1",
                tool = "Bash",
                subtitle = "run",
                detail = "ls",
            ),
        )
        assertEquals(SpiderAnim.NOTIFICATION, resolveSpiderLevel(permissionState).anim)
    }

    @Test
    fun `事件跟踪器识别完成开心 出错惊吓并忽略切会话历史`() {
        val tracker = SpiderEventTracker()
        val oldError = ChatItem(id = "e0", kind = ChatKind.ERROR, body = "old")

        // 首次载入含历史错误不误触发
        assertNull(tracker.observe(WorkspaceUiState(activeSessionId = "s1", transcript = listOf(oldError))))

        // 运行中 -> 正常结束触发 HAPPY
        assertNull(tracker.observe(WorkspaceUiState(activeSessionId = "s1", composerBusy = true)))
        assertEquals(
            SpiderMoment.HAPPY,
            tracker.observe(WorkspaceUiState(activeSessionId = "s1", composerBusy = false)),
        )

        // 手动停止取消不触发 HAPPY
        assertNull(tracker.observe(WorkspaceUiState(activeSessionId = "s1", composerBusy = true)))
        assertNull(tracker.observe(WorkspaceUiState(activeSessionId = "s1", composerBusy = true, stopping = true)))
        assertNull(tracker.observe(WorkspaceUiState(activeSessionId = "s1", composerBusy = false, stopping = false)))

        // 新错误消息触发 ERROR
        val newError = ChatItem(id = "e1", kind = ChatKind.ERROR, body = "boom")
        assertEquals(
            SpiderMoment.ERROR,
            tracker.observe(WorkspaceUiState(activeSessionId = "s1", transcript = listOf(oldError, newError))),
        )

        // 新建会话（activeSessionId 从 "" 落盘为正式 ID）首轮完成仍触发 HAPPY
        val freshTracker = SpiderEventTracker()
        assertNull(freshTracker.observe(WorkspaceUiState(activeSessionId = "")))
        assertNull(freshTracker.observe(WorkspaceUiState(activeSessionId = "", composerBusy = true)))
        assertEquals(
            SpiderMoment.HAPPY,
            freshTracker.observe(WorkspaceUiState(activeSessionId = "s-new", composerBusy = false)),
        )
    }

    @Test
    fun `15秒无操作进入睡觉 点击屏幕立刻惊醒`() {
        val stage = SpiderStage(nowMs = 0L, random = { 0.9 })
        val idle = SpiderLevel(SpiderState.IDLE, SpiderAnim.IDLE, 1)

        // 14.999 秒仍保持清醒
        val beforeSleep = stage.decide(14_999L, idle, extrasAllowed = false)
        assertEquals(SpiderAnim.IDLE, beforeSleep.anim)
        assertFalse(stage.asleep)

        // 满 15 秒进入睡觉
        val sleeping = stage.decide(15_000L, idle, extrasAllowed = false)
        assertEquals(SpiderAnim.SLEEPING, sleeping.anim)
        assertTrue(stage.asleep)
        stage.commitShown(sleeping, 15_000L)

        // 用户操作屏幕 -> 惊醒，且紧跟的抬手 poke 不会盖掉惊醒动画
        assertTrue(stage.onUserActivity(20_000L))
        stage.onPoke(isLeftSide = true, nowMs = 20_050L)
        val waking = stage.decide(20_050L, idle, extrasAllowed = false)
        assertEquals(SpiderAnim.WAKING, waking.anim)
        assertTrue(stage.waking)
        stage.commitShown(waking, 20_050L)

        // 惊醒动作结束后回到待机，再过 15 秒重新休眠
        stage.onOneShotFinished(SpiderAnim.WAKING, 21_000L)
        val backToIdle = stage.decide(21_000L, idle, extrasAllowed = false)
        assertEquals(SpiderAnim.IDLE, backToIdle.anim)
        assertFalse(stage.waking)
        assertEquals(SpiderAnim.IDLE, stage.decide(34_999L, idle, extrasAllowed = false).anim)
        assertEquals(SpiderAnim.SLEEPING, stage.decide(35_050L, idle, extrasAllowed = false).anim)
    }

    @Test
    fun `点击挠痒 拖拽与错误完成优先级排队正确`() {
        val stage = SpiderStage(nowMs = 0L, random = { 0.5 })
        val idle = SpiderLevel(SpiderState.IDLE, SpiderAnim.IDLE, 1)

        // 轻戳左边
        stage.onPoke(isLeftSide = true, nowMs = 100L)
        assertEquals(SpiderAnim.POKE_LEFT, stage.decide(100L, idle, extrasAllowed = false).anim)

        // 400ms 内连续 4 次触发挠痒
        stage.onPoke(isLeftSide = false, nowMs = 200L)
        stage.onPoke(isLeftSide = false, nowMs = 300L)
        stage.onPoke(isLeftSide = false, nowMs = 400L)
        assertEquals(SpiderAnim.TICKLE, stage.decide(400L, idle, extrasAllowed = false).anim)
        stage.onOneShotFinished(SpiderAnim.TICKLE, 900L)

        // 拖拽优先于一切，松手恢复
        stage.onDragStart(1_000L)
        assertEquals(SpiderAnim.DRAG, stage.decide(1_000L, idle, extrasAllowed = false).anim)
        stage.onDragEnd(1_200L)
        assertEquals(SpiderAnim.IDLE, stage.decide(1_200L, idle, extrasAllowed = false).anim)

        // 待机、闲逛与思考脚底基准与顶层卡片边距对齐
        val idleMaxY = SpiderAnim.IDLE.runsAt(0).maxOf { SpiderSpriteData.unpackY(it) }
        val walkMaxY = SpiderAnim.IDLE_WALK.runsAt(0).maxOf { SpiderSpriteData.unpackY(it) }
        val thinkingMaxY = SpiderAnim.THINKING.runsAt(0).maxOf { SpiderSpriteData.unpackY(it) }
        assertEquals(SpiderSpriteData.GROUND_ROW_BOTTOM - 1, idleMaxY)
        assertEquals(SpiderSpriteData.GROUND_ROW_BOTTOM - 1, walkMaxY)
        assertEquals(SpiderSpriteData.GROUND_ROW_BOTTOM - 1, thinkingMaxY)
        for (idx in 0 until SpiderAnim.TYPING.frameCount) {
            assertEquals(
                SpiderSpriteData.GROUND_ROW_BOTTOM - 1,
                SpiderAnim.TYPING.runsAt(idx).maxOf { SpiderSpriteData.unpackY(it) },
            )
        }
        for (idx in 0 until SpiderAnim.ASKING.frameCount) {
            assertEquals(
                SpiderSpriteData.GROUND_ROW_BOTTOM - 1,
                SpiderAnim.ASKING.runsAt(idx).maxOf { SpiderSpriteData.unpackY(it) },
            )
        }
        for (idx in 0 until SpiderAnim.HAPPY.frameCount) {
            assertTrue(
                SpiderAnim.HAPPY.runsAt(idx).maxOf { SpiderSpriteData.unpackY(it) } <=
                    SpiderSpriteData.GROUND_ROW_BOTTOM - 1,
            )
        }
        assertEquals(4, topDockCardTopMargin(WorkspaceUiState()).value.toInt())
        assertEquals(
            8,
            topDockCardTopMargin(WorkspaceUiState(tasks = listOf(AgentTask("t")))).value.toInt(),
        )

        // ERROR 期间来 HAPPY 会排队，ERROR 结束后继续播放 HAPPY
        stage.onMoment(SpiderMoment.ERROR, 2_000L)
        assertFalse(stage.onMoment(SpiderMoment.HAPPY, 2_500L))
        assertEquals(SpiderAnim.ERROR, stage.decide(3_000L, idle, extrasAllowed = false).anim)
        assertEquals(SpiderAnim.HAPPY, stage.decide(6_200L, idle, extrasAllowed = false).anim)
    }

    @Test
    fun `控制器全流程从休眠到等待思考回复再到交付开心不退回打盹`() {
        var nowMs = 0L
        val controller = SpiderMascotController(clockMs = { nowMs })

        controller.onUiState(WorkspaceUiState(activeSessionId = ""))
        assertEquals(SpiderAnim.IDLE, controller.currentAnim)

        nowMs = 15_000L
        controller.stepNow()
        assertEquals(SpiderAnim.SLEEPING, controller.currentAnim)

        // 用户发出请求后即使等待超过 15 秒仍保持 THINKING，不回退到 SLEEPING
        nowMs = 16_000L
        controller.onUiState(
            WorkspaceUiState(
                activeSessionId = "",
                composerBusy = true,
                modelWaitLabel = "等待模型响应…",
                workingStatus = "等待模型响应…",
            ),
        )
        assertEquals(SpiderAnim.THINKING, controller.currentAnim)

        nowMs = 40_000L
        controller.onUiState(
            WorkspaceUiState(
                activeSessionId = "",
                composerBusy = true,
                workingStatus = "正在思考…",
                transcript = listOf(
                    ChatItem(
                        id = "a1",
                        kind = ChatKind.ASSISTANT,
                        streaming = true,
                        blocks = listOf(ChatBlock.Thinking(id = "tb1", text = "推理", streaming = true)),
                    ),
                ),
            ),
        )
        assertEquals(SpiderAnim.THINKING, controller.currentAnim)

        // 流式文本回复 -> TYPING
        nowMs = 42_000L
        controller.onUiState(
            WorkspaceUiState(
                activeSessionId = "",
                composerBusy = true,
                workingStatus = "正在回复…",
                transcript = listOf(
                    ChatItem(
                        id = "a1",
                        kind = ChatKind.ASSISTANT,
                        streaming = true,
                        blocks = listOf(ChatBlock.Text(id = "tx1", text = "你好", streaming = true)),
                    ),
                ),
            ),
        )
        assertEquals(SpiderAnim.TYPING, controller.currentAnim)

        // 回合交付完成且会话落盘分配新 ID -> 播放 HAPPY 并在 4.5s 后恢复 IDLE
        nowMs = 43_000L
        controller.onUiState(
            WorkspaceUiState(
                activeSessionId = "s-first",
                composerBusy = false,
                transcript = listOf(
                    ChatItem(
                        id = "a1",
                        kind = ChatKind.ASSISTANT,
                        streaming = false,
                        blocks = listOf(ChatBlock.Text(id = "tx1", text = "完成", streaming = false)),
                    ),
                ),
            ),
        )
        assertEquals(SpiderAnim.HAPPY, controller.currentAnim)

        nowMs = 47_600L
        controller.stepNow()
        assertEquals(SpiderAnim.IDLE, controller.currentAnim)
    }

    @Test
    fun `陀螺仪开关默认关闭且小幅晃动不触发滑动大倾角向低侧滑`() {
        assertFalse(ThemeSettings().mascotGyroEnabled)

        // 零向量或前后俯仰（仅 YZ 分量变化）及 20° 以内轻微晃动均忽略
        assertEquals(0f, resolveSpiderTiltRate(0f, 0f, 0f), 0.0001f)
        assertEquals(0f, resolveSpiderTiltRate(0f, 9.8f, 0f), 0.0001f)
        assertEquals(0f, resolveSpiderTiltRate(0f, 4.9f, 8.5f), 0.0001f)
        assertEquals(0f, resolveSpiderTiltRate(3.0f, 9.3f, 0f), 0.0001f) // ~17.9°
        assertEquals(0f, resolveSpiderTiltRate(-3.0f, 9.3f, 0f), 0.0001f)

        // 轻微倾角（~24°）滑行较慢且低于惊讶阈值
        val gentleRate = resolveSpiderTiltRate(-3.99f, 8.96f, 0f)
        val gentleSpeed = kotlin.math.abs(gentleRate) * MAX_TILT_SLIDE_DP_PER_SEC
        assertTrue("轻度倾斜应缓慢右滑: $gentleRate", gentleRate > 0f)
        assertTrue("轻度倾斜不应触发惊讶: $gentleSpeed", gentleSpeed < TILT_SURPRISE_SPEED_DP_THRESHOLD)

        // 中等倾角（~30.5°）比轻度更快
        val mediumRate = resolveSpiderTiltRate(-5.0f, 8.5f, 0f)
        assertTrue("中等倾角应比轻度更快: $mediumRate <= $gentleRate", mediumRate > gentleRate)

        // 左倾（gx > 0）向左侧滑（< 0）
        val leftRate = resolveSpiderTiltRate(5.0f, 8.5f, 0f)
        assertTrue("左倾应向左滑: $leftRate", leftRate < 0f)

        // 大倾角（~42° / ~52°）随角度继续加速并超过惊讶阈值
        val fastRate = resolveSpiderTiltRate(-6.56f, 7.29f, 0f)
        val fastSpeed = kotlin.math.abs(fastRate) * MAX_TILT_SLIDE_DP_PER_SEC
        assertTrue("大倾角速度应超过中等倾角: $fastRate <= $mediumRate", fastRate > mediumRate)
        assertTrue("高速滑行应达到惊讶阈值: $fastSpeed", fastSpeed >= TILT_SURPRISE_SPEED_DP_THRESHOLD)
        assertEquals(1f, resolveSpiderTiltRate(-7.8f, 6.0f, 0f), 0.0001f)
    }

    @Test
    fun `横屏静止不滑而横握倾斜才滑`() {
        // JVM 桩里 Surface.ROTATION_* 全是 0，这里按真实取值用 0/1/2/3。
        val r0 = 0
        val r90 = 1
        val r180 = 2
        val r270 = 3
        // 横屏静止：设备 X 轴朝下，屏幕左右方向没有分量。
        assertEquals(0f, resolveSpiderTiltRate(floatArrayOf(9.8f, 0f, 0f), r90), 0.0001f)
        assertEquals(0f, resolveSpiderTiltRate(floatArrayOf(-9.8f, 0f, 0f), r270), 0.0001f)
        assertEquals(0f, resolveSpiderTiltRate(floatArrayOf(0f, 9.8f, 0f), r0), 0.0001f)
        val rightIn0 = resolveSpiderTiltRate(floatArrayOf(-5f, 0f, 8.5f), r0)
        assertTrue("竖屏右倾应产生滑动: $rightIn0", rightIn0 > 0f)
        // 横屏下绕屏幕竖直方向倾斜才滑动，且方向与竖屏一致。
        val rightIn90 = resolveSpiderTiltRate(floatArrayOf(0f, 5f, 8.5f), r90)
        assertEquals(rightIn0, rightIn90, 0.0001f)
        // 各旋转角必须先把重力换到屏幕坐标，再得到与竖屏同一物理倾斜一致的结果。
        val screenRate = resolveSpiderTiltRate(-5f, 3f, 8.5f)
        assertEquals(screenRate, resolveSpiderTiltRate(floatArrayOf(3f, 5f, 8.5f), r90), 0.0001f)
        assertEquals(screenRate, resolveSpiderTiltRate(floatArrayOf(5f, -3f, 8.5f), r180), 0.0001f)
        assertEquals(screenRate, resolveSpiderTiltRate(floatArrayOf(-3f, -5f, 8.5f), r270), 0.0001f)
    }
}
