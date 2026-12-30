package com.liquidsystem.nowbar

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Size rules. Every animated size goes through [limit], so springs can never break min/max. */
object NowBarGeometry {
    fun targetWidth(c: NowBarConfig, expanded: Boolean) =
        limitWidth(c, if (expanded) c.expandedWidth else c.collapsedWidth)

    fun targetHeight(c: NowBarConfig, expanded: Boolean) =
        limitHeight(c, if (expanded) c.expandedHeight else c.collapsedHeight)

    fun limitWidth(c: NowBarConfig, width: Float) = width.coerceIn(c.minWidth, max(c.minWidth, c.maxWidth))
    fun limitHeight(c: NowBarConfig, height: Float) = height.coerceIn(c.minHeight, max(c.minHeight, c.maxHeight))

    fun corner(radius: Float, width: Float, height: Float) = min(radius, min(width, height) / 2f).coerceAtLeast(0f)
}

/** Damped spring integrated in small steps so long frames cannot make it explode. */
class Spring {
    var value = 0f
        private set
    var target = 0f
        private set
    private var velocity = 0f
    private var direction = 0f // which way the target lies; past it on that side is overshoot

    fun snap(to: Float) {
        value = to
        target = to
        velocity = 0f
        direction = 0f
    }

    fun aim(to: Float) {
        direction = if (to >= value) 1f else -1f
        target = to
    }

    /** @return true while still moving. */
    fun step(seconds: Float, stiffness: Float, dampingRatio: Float, maxOvershoot: Float): Boolean {
        val damping = 2f * dampingRatio * kotlin.math.sqrt(stiffness)
        var left = seconds.coerceIn(0f, .064f)
        while (left > 0f) {
            val dt = min(left, .004f)
            velocity += (-stiffness * (value - target) - damping * velocity) * dt
            value += velocity * dt
            // Only overshoot past the target is capped; the approach itself is untouched.
            if ((value - target) * direction > maxOvershoot) {
                value = target + maxOvershoot * direction
                velocity = 0f
            }
            left -= dt
        }
        if (abs(value - target) < .5f && abs(velocity) < 4f) {
            snap(target)
            return false
        }
        return true
    }
}

object Ease {
    /** 0..1 progress of [t] between [start] and [end]. */
    fun segment(t: Float, start: Float, end: Float) = ((t - start) / (end - start)).coerceIn(0f, 1f)
    fun inQuad(t: Float) = t * t
    fun outCubic(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
    fun inOut(t: Float) = t * t * (3f - 2f * t)

    /** A wobble that starts at zero and dies away. [age] is in seconds. */
    fun wobble(age: Float, frequency: Float = 18f, decay: Float = 5f) =
        if (age < 0f) 0f else sin(age * frequency) * exp(-age * decay)

    fun bezier(t: Float, a: Float, b: Float, c: Float, d: Float): Float {
        val u = 1f - t
        return u * u * u * a + 3f * u * u * t * b + 3f * u * t * t * c + t * t * t * d
    }
}

/**
 * Order of play for track changes. Only one transition runs at a time: songs skipped during it
 * replace each other, so the newest one wins and animations never stack.
 */
class TrackTransition<T : Any> {
    enum class Mode { IDLE, FULL, RETITLE }

    var mode = Mode.IDLE
        private set
    var current: T? = null
        private set
    var previous: T? = null
        private set
    private var pending: T? = null
    private var startedAt = 0L

    fun offer(item: T, now: Long) {
        advance(now)
        when {
            mode == Mode.IDLE -> begin(item, Mode.FULL, now)
            // The title has not appeared yet, so simply aim for the newest song.
            mode == Mode.FULL && now - startedAt < SHAKE_END -> {
                current = item
                pending = null
            }
            else -> pending = item
        }
    }

    /** @return milliseconds into the running transition, or -1 when nothing is playing. */
    fun advance(now: Long): Float {
        if (mode == Mode.IDLE) return -1f
        val elapsed = now - startedAt
        val length = when {
            mode == Mode.RETITLE -> RETITLE_END
            pending != null -> TITLE_END
            else -> END
        }
        if (elapsed < length) return elapsed.toFloat()
        val next = pending
        if (next != null) {
            begin(next, Mode.RETITLE, now)
            return 0f
        }
        mode = Mode.IDLE
        return -1f
    }

    fun cancel() {
        mode = Mode.IDLE
        pending = null
    }

    private fun begin(item: T, newMode: Mode, now: Long) {
        previous = current
        current = item
        pending = null
        mode = newMode
        startedAt = now
    }

    companion object {
        const val STRETCH_END = 260L
        const val FLY_END = 720L
        const val SMASH_END = 900L
        const val LOGO_END = 1180L
        const val SHAKE_END = 1600L
        const val TITLE_END = 2150L
        const val END = 3000L
        const val RETITLE_END = 900L
    }
}
