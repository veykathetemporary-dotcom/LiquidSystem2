package com.liquidsystem.nowbar

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.RequiresApi
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the Liquid Now Bar onto any hardware canvas. Used by both the in-app preview and the
 * System UI hook, so what the preview shows is what the hook draws.
 *
 * All positions and sizes passed in are pixels. [now] is a monotonic time in milliseconds.
 */
@RequiresApi(33)
class LiquidGlassRenderer(private val density: Float) {
    private val shader = RuntimeShader(NOW_BAR_AGSL)
    private val paint = Paint().also { it.shader = shader }
    private val disc = Marks.disc()

    var config = NowBarConfig()

    private val width = Spring()
    private val height = Spring()
    private var sized = false
    private var lastStep = 0L
    private var entranceAt = NEVER
    private var resizedAt = NEVER
    private val transition = TrackTransition<Track>()

    private var boundA: Bitmap? = null
    private var boundB: Bitmap? = null

    init {
        setBackdrop(null, 1, 1)
        bindShapes(disc.field, disc.field)
    }

    /**
     * @param wallpaper the picture behind the bar, shown center-cropped over a surface of
     *   [surfaceWidth] x [surfaceHeight]. With null the glass becomes see-through instead.
     */
    fun setBackdrop(wallpaper: Bitmap?, surfaceWidth: Int, surfaceHeight: Int) {
        val bitmap = wallpaper ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(70, 84, 112))
        }
        val input = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        input.filterMode = BitmapShader.FILTER_MODE_LINEAR
        shader.setInputShader("backdrop", input)
        // Halving repeatedly gives a smooth blur once, instead of many samples every frame.
        var soft = bitmap
        while (soft.width > 150 && soft.height > 2) {
            soft = Bitmap.createScaledBitmap(soft, soft.width / 2, soft.height / 2, true)
        }
        val frost = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        frost.filterMode = BitmapShader.FILTER_MODE_LINEAR
        shader.setInputShader("frost", frost)
        shader.setFloatUniform("frostScale", soft.width.toFloat() / bitmap.width)
        val scale = max(surfaceWidth.toFloat() / bitmap.width, surfaceHeight.toFloat() / bitmap.height)
        shader.setFloatUniform("bgScale", 1f / scale)
        shader.setFloatUniform(
            "bgOffset",
            (bitmap.width * scale - surfaceWidth) / 2f / scale,
            (bitmap.height * scale - surfaceHeight) / 2f / scale
        )
        shader.setFloatUniform("opacity", if (wallpaper != null) 1f else .42f)
        val average = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
        shader.setFloatUniform("tint", Color.red(average) / 255f, Color.green(average) / 255f, Color.blue(average) / 255f)
    }

    fun setSize(targetWidth: Float, targetHeight: Float, now: Long) {
        if (!sized || !config.fluidResize) {
            width.snap(targetWidth)
            height.snap(targetHeight)
            sized = true
            return
        }
        if (abs(targetWidth - width.target) < 1f && abs(targetHeight - height.target) < 1f) return
        if (!isAnimating(now)) lastStep = now
        width.aim(targetWidth)
        height.aim(targetHeight)
        resizedAt = now
    }

    val isSized get() = sized

    fun debugState(now: Long) = "w=${width.value}/${width.target} h=${height.value}/${height.target} anim=${isAnimating(now)} resizedAgo=${if (resizedAt == NEVER) -1 else now - resizedAt}"

    /** Size to give the real view: spring motion only, always inside the user's limits. */
    val layoutWidth get() = limitWidth(width.value)
    val layoutHeight get() = limitHeight(height.value)

    fun startEntrance(now: Long) {
        if (config.dropletEntrance) {
            entranceAt = now
            lastStep = now
        }
    }

    fun showTrack(track: Track, now: Long) {
        if (!config.trackTransition) return
        if (!isAnimating(now)) lastStep = now
        transition.offer(track, now)
    }

    /** True while something is drawn outside the resting shape (droplet, flying piece, morph). */
    fun isPlaying(now: Long) = entranceRunning(now) || showingTrack(now)

    fun cancelAnimations() {
        transition.cancel()
        entranceAt = NEVER
        resizedAt = NEVER
    }

    /** True while the logo/title morph is playing, so the bar's own content should step aside. */
    fun showingTrack(now: Long) = transition.advance(now) >= 0f

    /** Advances springs. @return true while anything is still moving. */
    fun step(now: Long): Boolean {
        val seconds = (now - lastStep).coerceAtLeast(0L) / 1000f
        lastStep = now
        val omega = 6000f / config.durationMs
        val damping = when (config.style) {
            "Smooth" -> 1f
            "Spring" -> 1f - .78f * config.elasticity
            else -> 1f - .52f * config.elasticity
        }.coerceAtLeast(.18f)
        val stretch = config.maxStretch * density
        val movingW = width.step(seconds, omega * omega, damping, stretch)
        val movingH = height.step(seconds, omega * omega, damping, stretch)
        return movingW || movingH || isAnimating(now)
    }

    fun draw(canvas: Canvas, centerX: Float, centerY: Float, screenX: Float, screenY: Float, now: Long) {
        val c = config
        val intensity = c.animationIntensity
        val entrance = if (entranceRunning(now)) (now - entranceAt).toFloat() else -1f
        val track = transition.advance(now)
        val full = track >= 0f && transition.mode == TrackTransition.Mode.FULL

        // Squash and stretch after something lands, or while the size is changing.
        var impactAge = -1f
        if (entrance >= FALL_END) impactAge = (entrance - FALL_END) / 1000f
        if (full && track >= TrackTransition.FLY_END) impactAge = (track - TrackTransition.FLY_END) / 1000f
        val resizeAge = if (resizedAt != NEVER && now - resizedAt < 900L) (now - resizedAt) / 1000f else -1f
        val stretch = c.maxStretch * density
        val wobble = (Ease.wobble(impactAge) * stretch * intensity * (.4f + .6f * c.elasticity))
            .coerceIn(-stretch, stretch)
        val w = limitWidth(width.value + wobble)
        val h = limitHeight(height.value - wobble * .6f)
        val halfW = w / 2f
        val halfH = h / 2f
        val top = centerY - halfH

        var dropX = 0f
        var dropY = 0f
        var dropRx = 0f
        var dropRy = 0f
        var chunkX = 0f
        var chunkY = 0f
        var chunkR = 0f
        var tailX = 0f
        var tailY = 0f
        var tailR = 0f
        var rippleX = centerX
        var rippleY = top
        var rippleStrength = 0f
        var rippleAge = 0f
        var shimmer = -1f
        var markAlpha = 0f
        var markScaleX = 1f
        var markScaleY = 1f
        var markShiftX = 0f
        var markShiftY = 0f
        var morph = 0f
        var from = disc
        var to = disc
        var markColor = Color.WHITE

        if (entrance >= 0f) {
            val radius = 11f * density * c.dropletIntensity
            val grow = Ease.outCubic(Ease.segment(entrance, 0f, APPEAR_END))
            val fall = Ease.inQuad(Ease.segment(entrance, APPEAR_END, FALL_END))
            val sink = Ease.outCubic(Ease.segment(entrance, FALL_END, MERGE_END))
            val start = top - 74f * density
            dropX = centerX
            dropY = start + (top - radius * .5f - start) * fall + sink * radius * 2.2f
            val size = radius * grow * (1f - sink)
            dropRx = size * (1f - .25f * fall)
            dropRy = size * (1f + .55f * fall)
            if (entrance >= FALL_END) {
                rippleAge = (entrance - FALL_END) / 1000f
                rippleStrength = 7f * density * c.dropletIntensity * intensity
            }
            val sweep = Ease.segment(entrance, SHIMMER_START, ENTRANCE_END)
            if (sweep > 0f) shimmer = Ease.inOut(sweep)
        } else if (resizeAge >= 0f) {
            rippleAge = resizeAge
            rippleY = centerY
            rippleStrength = 4f * density * c.elasticity * intensity
        }

        if (track >= 0f) {
            val next = transition.current!!
            if (transition.mode == TrackTransition.Mode.RETITLE) {
                from = transition.previous?.title ?: next.title
                to = next.title
                morph = Ease.inOut(Ease.segment(track, 0f, 520f))
                markAlpha = 1f
                markColor = to.color
            } else {
                val stretchT = Ease.segment(track, 0f, TrackTransition.STRETCH_END.toFloat())
                val flyT = Ease.segment(track, TrackTransition.STRETCH_END.toFloat(), TrackTransition.FLY_END.toFloat())
                val smashT = Ease.segment(track, TrackTransition.FLY_END.toFloat(), TrackTransition.SMASH_END.toFloat())
                val outX = centerX + halfW + 22f * density
                val outY = top - 22f * density
                val hitX = centerX
                val hitY = top + 6f * density
                val piece = 13f * density * min(1.2f, .5f + intensity * .5f)
                if (track < TrackTransition.STRETCH_END) {
                    val pull = Ease.inOut(stretchT)
                    chunkX = centerX + halfW * .72f + (outX - centerX - halfW * .72f) * pull
                    chunkY = top + 14f * density + (outY - top - 14f * density) * pull
                    chunkR = piece * (.55f + .45f * pull)
                    // A thinning neck between the bar and the piece being pulled away.
                    tailX = (chunkX + centerX + halfW * .72f) / 2f
                    tailY = (chunkY + top + 14f * density) / 2f
                    tailR = piece * .55f * (1f - .6f * pull)
                } else if (track < TrackTransition.FLY_END) {
                    val u = flyT * (.55f + .45f * flyT) // speeds up towards the hit
                    chunkX = Ease.bezier(u, outX, centerX + halfW + 40f * density, centerX + halfW * .25f, hitX)
                    chunkY = Ease.bezier(u, outY, top - 100f * density, top - 92f * density, hitY)
                    chunkR = piece
                    val behind = (u - .06f).coerceAtLeast(0f)
                    tailX = Ease.bezier(behind, outX, centerX + halfW + 40f * density, centerX + halfW * .25f, hitX)
                    tailY = Ease.bezier(behind, outY, top - 100f * density, top - 92f * density, hitY)
                    tailR = piece * .6f
                } else if (track < TrackTransition.SMASH_END) {
                    chunkX = hitX
                    chunkY = hitY + smashT * 16f * density
                    chunkR = piece * (1f - smashT)
                }
                if (track >= TrackTransition.FLY_END) {
                    rippleAge = (track - TrackTransition.FLY_END) / 1000f
                    rippleX = hitX
                    rippleY = hitY
                    rippleStrength = 9f * density * intensity
                }
                if (track >= TrackTransition.FLY_END) {
                    val appear = Ease.outCubic(Ease.segment(track, TrackTransition.FLY_END.toFloat(), TrackTransition.SMASH_END.toFloat()))
                    markAlpha = appear
                    markShiftY = -(1f - appear) * halfH * .7f
                    // The dent spreads wide and flat, then gathers itself into the logo.
                    markScaleX = 1f + (1f - appear) * .9f
                    markScaleY = .35f + .65f * appear
                }
                if (track < TrackTransition.SHAKE_END) {
                    from = disc
                    to = next.logo
                    morph = Ease.inOut(Ease.segment(track, TrackTransition.SMASH_END.toFloat() - 80f, TrackTransition.LOGO_END.toFloat()))
                    markColor = mix(Color.WHITE, to.color, morph)
                    val age = (track - TrackTransition.LOGO_END) / 1000f
                    if (age > 0f) {
                        val shake = Ease.wobble(age, 34f, 8f) * intensity
                        markShiftX = shake * 9f * density
                        markScaleX *= 1f + shake * .10f
                        markScaleY *= 1f - shake * .10f
                    }
                } else {
                    from = next.logo
                    to = next.title
                    val t = Ease.segment(track, TrackTransition.SHAKE_END.toFloat(), TrackTransition.TITLE_END.toFloat())
                    morph = Ease.inOut(Ease.segment(t, .2f, 1f))
                    markColor = mix(from.color, to.color, morph)
                    val squeeze = sin(Math.PI.toFloat() * Ease.segment(t, 0f, .55f))
                    markScaleX = 1f - .28f * squeeze * intensity.coerceAtMost(1.2f)
                    markScaleY = 1f + .20f * squeeze * intensity.coerceAtMost(1.2f)
                    val settle = (track - TrackTransition.TITLE_END) / 1000f
                    if (settle > 0f) markShiftY = Ease.wobble(settle, 22f, 9f) * 5f * density
                }
            }
        }

        // The logo/title box keeps a 4:1 shape and always fits inside the bar.
        val padding = max(8f, c.contentPadding) * density
        val markWidth = max(0f, min(w - 2f * padding, (h - 2f * padding) * 4f))
        val markHeight = markWidth / 4f
        bindShapes(from.field, to.field)
        // Stretch both shapes toward each other's width, so one visibly flows into the next.
        val ratio = (to.span / from.span).coerceIn(.25f, 4f)
        val swell = sin(Math.PI.toFloat() * morph)
        shader.setFloatUniform("scaleA", 1f + (ratio - 1f) * morph, 1f - .2f * morph)
        shader.setFloatUniform("scaleB", 1f / ratio + (1f - 1f / ratio) * morph, .8f + .2f * morph)
        shader.setFloatUniform("goo", .11f * swell)

        val thickness = min(c.thickness * density * (1f + .35f * exp(-max(impactAge, 0f) * 4f) * if (impactAge >= 0f) 1f else 0f), halfH)
        shader.setFloatUniform("pill", centerX, centerY, halfW, halfH)
        shader.setFloatUniform("corner", NowBarGeometry.corner(c.cornerRadius * density, w, h))
        shader.setFloatUniform("drop", dropX, dropY, dropRx, dropRy)
        shader.setFloatUniform("chunk", chunkX, chunkY, chunkR)
        shader.setFloatUniform("tail", tailX, tailY, tailR)
        shader.setFloatUniform("merge", (10f + 18f * c.elasticity) * density)
        shader.setFloatUniform("ripple", rippleX, rippleY, rippleStrength, rippleAge)
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("thickness", thickness)
        shader.setFloatUniform("refraction", c.refraction)
        shader.setFloatUniform("gloss", c.gloss)
        shader.setFloatUniform("movement", c.liquidMovement)
        shader.setFloatUniform("time", (now % 600_000L) / 1000f)
        shader.setFloatUniform("shimmer", shimmer)
        shader.setFloatUniform("bgOrigin", screenX, screenY)
        shader.setFloatUniform(
            "mark",
            centerX + markShiftX, centerY + markShiftY,
            markWidth / 2f * markScaleX, markHeight / 2f * markScaleY
        )
        shader.setFloatUniform("shapeSize", Marks.WIDTH.toFloat(), Marks.HEIGHT.toFloat())
        shader.setFloatUniform("sdfRange", Marks.RANGE)
        shader.setFloatUniform("morph", morph)
        shader.setFloatUniform("markAlpha", markAlpha)
        shader.setFloatUniform("markColor", Color.red(markColor) / 255f, Color.green(markColor) / 255f, Color.blue(markColor) / 255f)

        val side = 64f * density
        canvas.drawRect(
            centerX - halfW - side, top - 120f * density,
            centerX + halfW + side, centerY + halfH + 40f * density,
            paint
        )
    }

    private fun entranceRunning(now: Long) = entranceAt != NEVER && now - entranceAt < ENTRANCE_END

    private fun isAnimating(now: Long) =
        entranceRunning(now) || showingTrack(now) || (resizedAt != NEVER && now - resizedAt < 900L)

    private fun limitWidth(px: Float) =
        if (config.customGeometry) NowBarGeometry.limitWidth(config, px / density) * density else px

    private fun limitHeight(px: Float) =
        if (config.customGeometry) NowBarGeometry.limitHeight(config, px / density) * density else px

    private fun bindShapes(a: Bitmap, b: Bitmap) {
        if (a !== boundA) {
            shader.setInputShader("shapeA", fieldShader(a))
            boundA = a
        }
        if (b !== boundB) {
            shader.setInputShader("shapeB", fieldShader(b))
            boundB = b
        }
    }

    private fun fieldShader(bitmap: Bitmap) =
        BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }

    private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    private companion object {
        const val NEVER = Long.MIN_VALUE
        const val APPEAR_END = 170f
        const val FALL_END = 520f
        const val MERGE_END = 760f
        const val SHIMMER_START = 800f
        const val ENTRANCE_END = 1500f
    }
}
