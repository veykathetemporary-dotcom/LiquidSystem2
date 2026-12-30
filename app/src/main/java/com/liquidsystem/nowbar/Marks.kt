package com.liquidsystem.nowbar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils

/**
 * A shape the glass can morph into, stored as a distance field, plus the colour to fill it.
 * [span] is how much of the field's width the shape covers, used to stretch one into another.
 */
class Mark(val field: Bitmap, val color: Int, val span: Float)

/** One song: the music app's logo and the song title. [key] tells songs apart. */
class Track(val key: String, val logo: Mark, val title: Mark)

object Marks {
    const val WIDTH = 512
    const val HEIGHT = 128
    const val RANGE = 24f

    fun disc(color: Int = Color.WHITE): Mark = mark(color) { canvas, paint ->
        canvas.drawCircle(WIDTH / 2f, HEIGHT / 2f, HEIGHT * .28f, paint)
    }

    fun title(text: String): Mark = mark(Color.WHITE) { canvas, paint ->
        val words = TextPaint(paint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 54f
            textAlign = Paint.Align.CENTER
        }
        val shown = TextUtils.ellipsize(text.ifBlank { "♪" }, words, WIDTH - 2 * RANGE, TextUtils.TruncateAt.END)
        val baseline = HEIGHT / 2f - (words.ascent() + words.descent()) / 2f
        canvas.drawText(shown.toString(), WIDTH / 2f, baseline, words)
    }

    /**
     * The app's own logo. Uses the single-colour "themed icon" layer when the app ships one,
     * then the adaptive foreground, then the whole icon.
     */
    fun logo(icon: Drawable): Mark {
        val monochrome = if (Build.VERSION.SDK_INT >= 33) (icon as? AdaptiveIconDrawable)?.monochrome else null
        val layer = monochrome ?: (icon as? AdaptiveIconDrawable)?.foreground
        val color = brandColor(icon)
        return mark(color) { canvas, _ ->
            val size = 104
            val left = (WIDTH - size) / 2
            val top = (HEIGHT - size) / 2
            // Adaptive layers are 1.5x larger than the part that is normally visible.
            val grow = if (layer != null) size / 4 else 0
            val drawable = layer ?: icon
            val previous = drawable.copyBounds()
            drawable.setBounds(left - grow, top - grow, left + size + grow, top + size + grow)
            drawable.draw(canvas)
            drawable.bounds = previous
        }
    }

    private fun brandColor(icon: Drawable): Int {
        val size = 48
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val previous = icon.copyBounds()
        icon.setBounds(0, 0, size, size)
        icon.draw(Canvas(bitmap))
        icon.bounds = previous
        val pixels = IntArray(size * size).also { bitmap.getPixels(it, 0, size, 0, 0, size, size) }
        bitmap.recycle()
        val hsv = FloatArray(3)
        var r = 0f
        var g = 0f
        var b = 0f
        var total = 0f
        for (p in pixels) {
            if (Color.alpha(p) < 200) continue
            Color.colorToHSV(p, hsv)
            val weight = hsv[1] * hsv[1] * hsv[2]
            r += Color.red(p) * weight
            g += Color.green(p) * weight
            b += Color.blue(p) * weight
            total += weight
        }
        if (total < 4f) return Color.WHITE
        return Color.rgb((r / total).toInt(), (g / total).toInt(), (b / total).toInt())
    }

    private fun mark(color: Int, draw: (Canvas, Paint) -> Unit): Mark {
        val source = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        draw(Canvas(source), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
        val pixels = IntArray(WIDTH * HEIGHT).also { source.getPixels(it, 0, WIDTH, 0, 0, WIDTH, HEIGHT) }
        source.recycle()
        val inside = BooleanArray(pixels.size) { Color.alpha(pixels[it]) > 127 }
        val field = DistanceField.encode(inside, WIDTH, HEIGHT, RANGE)
        var first = WIDTH
        var last = 0
        for (i in inside.indices) {
            if (!inside[i]) continue
            val x = i % WIDTH
            if (x < first) first = x
            if (x > last) last = x
        }
        val span = if (last > first) (last - first) / WIDTH.toFloat() else 1f
        for (i in pixels.indices) pixels[i] = Color.rgb(field[i], field[i], field[i])
        return Mark(Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888), color, span)
    }
}
