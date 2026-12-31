package com.liquidsystem.nowbar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.view.View
import com.liquidsystem.R
import kotlin.math.max
import kotlin.math.min

/** Live preview on the Now bar page. Draws with the same renderer the System UI hook uses. */
class NowBarPreviewView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val wallpaper: Bitmap = BitmapFactory.decodeResource(
        resources,
        R.drawable.christmas_background,
        BitmapFactory.Options().apply { inSampleSize = 2; inScaled = false }
    )
    private var failure: String? = null
    private val renderer: LiquidGlassRenderer? = if (Build.VERSION.SDK_INT >= 33) {
        runCatching { LiquidGlassRenderer(density) }
            .onFailure { failure = "Glass shader failed: ${it.message?.take(160)}" }
            .getOrNull()
    } else {
        failure = "Liquid glass needs Android 13 or newer."
        null
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrixForWallpaper = Matrix()

    private var config = NowBarConfig()
    private var expanded = false
    private var song = -1
    private var tracks: List<Track>? = null

    fun apply(next: NowBarConfig) {
        config = next
        if (Build.VERSION.SDK_INT >= 33) renderer?.config = next
        invalidate()
    }

    fun playDroplet() {
        if (Build.VERSION.SDK_INT >= 33) renderer?.startEntrance(SystemClock.uptimeMillis())
        invalidate()
    }

    fun toggleExpanded() {
        expanded = !expanded
        invalidate()
    }

    fun nextTrack() {
        if (Build.VERSION.SDK_INT < 33) return
        val list = tracks ?: demoTracks().also { tracks = it }
        song = (song + 1) % list.size
        renderer?.showTrack(list[song], SystemClock.uptimeMillis())
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (Build.VERSION.SDK_INT >= 33 && w > 0 && h > 0) renderer?.setBackdrop(wallpaper, w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val scale = max(width.toFloat() / wallpaper.width, height.toFloat() / wallpaper.height)
        matrixForWallpaper.setScale(scale, scale)
        matrixForWallpaper.postTranslate((width - wallpaper.width * scale) / 2f, (height - wallpaper.height * scale) / 2f)
        canvas.drawBitmap(wallpaper, matrixForWallpaper, null)

        val glass = renderer
        if (Build.VERSION.SDK_INT < 33 || glass == null) {
            drawMessage(canvas, failure ?: "Preview unavailable")
            return
        }
        val now = SystemClock.uptimeMillis()
        val custom = config.customGeometry
        val barWidth = if (custom) NowBarGeometry.targetWidth(config, expanded) else if (expanded) 360f else 320f
        val barHeight = if (custom) NowBarGeometry.targetHeight(config, expanded) else if (expanded) 180f else 68f
        // Shrink very large settings so the whole bar stays visible in the preview card.
        val fit = min(1f, min((width - 24f * density) / (barWidth * density), (height - 40f * density) / (barHeight * density)))
        glass.setSize(barWidth * density, barHeight * density, now)
        val moving = glass.step(now)

        val offsetX = if (custom) config.offsetX * density * .5f else 0f
        val offsetY = if (custom) config.offsetY * density * .25f else 0f
        val centerX = width / 2f + offsetX
        val centerY = height - 20f * density - barHeight * density * fit / 2f + offsetY
        canvas.save()
        canvas.scale(fit, fit, centerX, centerY)
        // Screen position is zero: the preview's own picture sits directly behind the glass.
        glass.draw(canvas, centerX, centerY, 0f, 0f, now)
        if (!glass.showingTrack(now)) drawContent(canvas, centerX, centerY, glass.layoutWidth, glass.layoutHeight)
        canvas.restore()

        // Resting liquid motion runs at about 30 frames a second, the same as in System UI.
        if (moving) postInvalidateOnAnimation() else if (config.liquidMovement > 0f) postInvalidateDelayed(33)
    }

    /** Sample artwork, text and controls, shrunk together when the bar is too small for them. */
    private fun drawContent(canvas: Canvas, centerX: Float, centerY: Float, barWidth: Float, barHeight: Float) {
        val title = if (song >= 0) DEMO_TITLES[song] else "Liquid Now Bar"
        val large = barHeight > 110f * density
        val spacing = if (config.customGeometry) config.expandedSpacing else 8f
        val padding = 10f + if (config.customGeometry) config.contentPadding else 0f
        val needWidth = if (large) 250f else 190f
        val needHeight = if (large) 104f + spacing * 2f else 40f
        val k = min(1f, min(
            (barWidth - 2f * padding * density) / (needWidth * density),
            (barHeight - padding * density) / (needHeight * density)
        )).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.scale(k * density, k * density)
        val art = if (large) 56f else 40f
        val left = -needWidth / 2f
        val top = -needHeight / 2f
        fill.color = Color.argb(215, 190, 220, 255)
        canvas.drawRoundRect(left, top, left + art, top + art, 12f, 12f, fill)
        drawLabel(canvas, "♪", left + art / 2f, top + art / 2f + 6f, 18f, Paint.Align.CENTER, Color.rgb(32, 52, 90))
        drawLabel(canvas, title, left + art + 12f, top + art / 2f - 2f, 15f, Paint.Align.LEFT, Color.WHITE)
        drawLabel(canvas, "Preview", left + art + 12f, top + art / 2f + 14f, 11f, Paint.Align.LEFT, Color.argb(190, 255, 255, 255))
        if (large) {
            val barTop = top + art + spacing
            fill.color = Color.argb(70, 255, 255, 255)
            canvas.drawRoundRect(left, barTop, -left, barTop + 4f, 2f, 2f, fill)
            fill.color = Color.WHITE
            canvas.drawRoundRect(left, barTop, left + needWidth * .42f, barTop + 4f, 2f, 2f, fill)
            val controls = barTop + 4f + spacing + 26f
            drawLabel(canvas, "⏮", -64f, controls, 20f, Paint.Align.CENTER, Color.WHITE)
            drawLabel(canvas, "⏸", 0f, controls, 24f, Paint.Align.CENTER, Color.WHITE)
            drawLabel(canvas, "⏭", 64f, controls, 20f, Paint.Align.CENTER, Color.WHITE)
        }
        canvas.restore()
    }

    private fun drawLabel(canvas: Canvas, value: String, x: Float, y: Float, size: Float, align: Paint.Align, color: Int) {
        text.textSize = size
        text.textAlign = align
        text.color = color
        text.setShadowLayer(3f, 0f, 1f, Color.argb(130, 0, 0, 0))
        canvas.drawText(value, x, y, text)
    }

    private fun drawMessage(canvas: Canvas, value: String) {
        drawLabel(canvas, value, width / 2f, height / 2f, 12f * density, Paint.Align.CENTER, Color.WHITE)
    }

    private fun demoTracks(): List<Track> {
        val icon = MUSIC_APPS.firstNotNullOfOrNull { name ->
            runCatching { context.packageManager.getApplicationIcon(name) }.getOrNull()
        }
        // Without a known music app installed, a music note stands in for the logo.
        val logo = icon?.let { Marks.logo(it) } ?: Marks.title("♫")
        return DEMO_TITLES.map { Track(it, logo, Marks.title(it)) }
    }

    private companion object {
        val DEMO_TITLES = listOf("Glass Ocean", "Winter Light", "Slow Tide")
        val MUSIC_APPS = listOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.sec.android.app.music",
            "com.apple.android.music"
        )
    }
}
