package com.zhizhu.zhicode.compose.ui.mascot

internal data class SpiderPick(
    val anim: SpiderAnim,
    val priority: Int,
)

internal data class SpiderMomentSpec(
    val state: SpiderState,
    val anim: SpiderAnim,
    val priority: Int,
    val holdMs: Long,
)

private data class HeldMoment(
    val spec: SpiderMomentSpec,
    val untilMs: Long,
)

private data class ActiveReaction(
    val anim: SpiderAnim,
    var fresh: Boolean,
)

/** 小织（Weavy）纯状态机：管理动画优先级、闲置彩蛋、15 秒睡眠与惊醒。 */
internal class SpiderStage(
    nowMs: Long,
    private val random: () -> Double = { Math.random() },
) {
    var level: SpiderLevel? = null
    private var moment: HeldMoment? = null
    private var queued: SpiderMoment? = null
    private var reaction: ActiveReaction? = null
    private var extra: SpiderAnim? = null
    var waking: Boolean = false
        private set
    var asleep: Boolean = false
        private set
    var quietSinceMs: Long = nowMs
        private set
    private var nextExtraAtMs: Long = 0L
    private var currentAnim: SpiderAnim? = null
    private var currentPriority: Int = 0
    private var currentStartMs: Long = 0L
    private var currentDone: Boolean = false
    private val clickTimes = ArrayList<Long>(TICKLE_CLICKS)
    private var dragging: Boolean = false

    fun onMoment(name: SpiderMoment, nowMs: Long): Boolean {
        val next = MOMENTS.getValue(name)
        val active = moment
        if (active != null && nowMs < active.untilMs && active.spec.priority > next.priority) {
            queued = name
            return false
        }
        moment = HeldMoment(next, nowMs + next.holdMs)
        return true
    }

    fun onUserActivity(nowMs: Long): Boolean {
        quietSinceMs = nowMs
        if (!asleep) return false
        asleep = false
        waking = true
        extra = null
        nextExtraAtMs = 0L
        return true
    }

    fun onPoke(isLeftSide: Boolean, nowMs: Long) {
        quietSinceMs = nowMs
        if (asleep) {
            onUserActivity(nowMs)
            return
        }
        if (waking) return
        clickTimes.removeAll { nowMs - it > TICKLE_GAP_MS }
        clickTimes.add(nowMs)
        val target = if (clickTimes.size >= TICKLE_CLICKS) {
            clickTimes.clear()
            SpiderAnim.TICKLE
        } else {
            if (isLeftSide) SpiderAnim.POKE_LEFT else SpiderAnim.POKE_RIGHT
        }
        reaction = ActiveReaction(target, fresh = true)
    }

    fun onDragStart(nowMs: Long) {
        quietSinceMs = nowMs
        asleep = false
        waking = false
        dragging = true
        clickTimes.clear()
        reaction = ActiveReaction(SpiderAnim.DRAG, fresh = true)
    }

    fun onDragEnd(nowMs: Long) {
        quietSinceMs = nowMs
        if (!dragging) return
        dragging = false
        if (reaction?.anim == SpiderAnim.DRAG) {
            reaction = null
        }
    }

    fun decide(nowMs: Long, nextLevel: SpiderLevel, extrasAllowed: Boolean): SpiderPick {
        level = nextLevel
        val expired = moment?.let { nowMs >= it.untilMs } == true
        if (expired) {
            moment = null
            queued?.let { q ->
                val spec = MOMENTS.getValue(q)
                moment = HeldMoment(spec, nowMs + spec.holdMs)
            }
            queued = null
        }

        reaction?.let { act ->
            return SpiderPick(act.anim, REACTION_PRIORITY)
        }

        val held = moment
        val pick = if (held != null && held.spec.priority >= nextLevel.priority) {
            SpiderLevel(held.spec.state, held.spec.anim, held.spec.priority)
        } else {
            nextLevel
        }

        if (pick.state != SpiderState.IDLE) {
            asleep = false
            waking = false
            extra = null
            nextExtraAtMs = 0L
            quietSinceMs = nowMs
            return SpiderPick(pick.anim, pick.priority)
        }

        if (extra == null && !asleep && nowMs - quietSinceMs >= SLEEP_AFTER_MS) {
            asleep = true
        }
        if (asleep) return SpiderPick(SpiderAnim.SLEEPING, 1)
        if (waking) return SpiderPick(SpiderAnim.WAKING, 1)

        if (extra == null && extrasAllowed) {
            if (nextExtraAtMs == 0L) {
                nextExtraAtMs = nowMs + EXTRA_MIN_MS + (random() * EXTRA_SPAN_MS).toLong()
            } else if (nowMs >= nextExtraAtMs) {
                val idx = (random() * IDLE_EXTRAS.size).toInt().coerceIn(0, IDLE_EXTRAS.lastIndex)
                extra = IDLE_EXTRAS[idx]
            }
        }
        extra?.let { return SpiderPick(it, 1) }

        return SpiderPick(SpiderAnim.IDLE, 1)
    }

    fun switchSettles(next: SpiderPick, nowMs: Long): Boolean {
        val current = currentAnim ?: return true
        if (!current.loop) return true
        if (currentPriority == REACTION_PRIORITY) return true
        if (next.priority > currentPriority) return true
        return nowMs - currentStartMs >= MIN_SHOW_MS
    }

    fun commitShown(pick: SpiderPick, nowMs: Long): Boolean {
        val sameNonFreshReaction = currentAnim == pick.anim &&
            !(pick.priority == REACTION_PRIORITY && reaction?.fresh == true)
        if (sameNonFreshReaction) return false

        if (reaction?.anim == pick.anim) {
            reaction?.fresh = false
        }
        currentAnim = pick.anim
        currentPriority = pick.priority
        currentStartMs = nowMs
        currentDone = false
        return true
    }

    fun onOneShotFinished(anim: SpiderAnim, nowMs: Long) {
        if (currentAnim == anim) currentDone = true
        reaction?.let { act ->
            if (act.anim == anim && !act.fresh) reaction = null
        }
        if (extra == anim) {
            extra = null
            nextExtraAtMs = nowMs + EXTRA_MIN_MS + (random() * EXTRA_SPAN_MS).toLong()
        }
        if (anim == SpiderAnim.WAKING) {
            waking = false
        }
    }

    fun nextDecisionAtMs(nowMs: Long, waitSettle: Boolean): Long {
        var at = Long.MAX_VALUE
        moment?.let { at = minOf(at, it.untilMs) }
        if (waitSettle && currentAnim != null) {
            at = minOf(at, currentStartMs + MIN_SHOW_MS)
        }
        val active = currentAnim
        if (active != null && !active.loop && !currentDone) {
            at = minOf(at, currentStartMs + active.frameCount * active.frameMs + active.frameMs)
        }
        if (!asleep && level?.state == SpiderState.IDLE && !waking) {
            at = minOf(at, quietSinceMs + SLEEP_AFTER_MS)
        }
        if (extra == null && nextExtraAtMs > nowMs) {
            at = minOf(at, nextExtraAtMs)
        }
        return at
    }

    companion object {
        const val SLEEP_AFTER_MS = 15_000L
        const val MIN_SHOW_MS = 800L
        const val EXTRA_MIN_MS = 4_000L
        const val EXTRA_SPAN_MS = 4_500L
        const val TICKLE_GAP_MS = 450L
        const val TICKLE_CLICKS = 4
        const val REACTION_PRIORITY = 10

        val IDLE_EXTRAS = listOf(
            SpiderAnim.IDLE_WALK,
            SpiderAnim.IDLE_LOOK,
            SpiderAnim.IDLE_WALK,
            SpiderAnim.IDLE_WAVE,
            SpiderAnim.IDLE_DANGLE,
            SpiderAnim.IDLE_LAPTOP,
        )

        val MOMENTS: Map<SpiderMoment, SpiderMomentSpec> = mapOf(
            SpiderMoment.ERROR to SpiderMomentSpec(SpiderState.ERROR, SpiderAnim.ERROR, priority = 8, holdMs = 4_200L),
            SpiderMoment.HAPPY to SpiderMomentSpec(SpiderState.HAPPY, SpiderAnim.HAPPY, priority = 5, holdMs = 4_500L),
        )
    }
}
