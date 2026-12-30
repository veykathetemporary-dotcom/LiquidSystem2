package com.liquidsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.liquidsystem.nowbar.LiquidGlassRenderer
import com.liquidsystem.nowbar.Marks
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.Track
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Draws the real renderer on the GPU at chosen moments, so every phase can be looked at. */
@RunWith(AndroidJUnit4::class)
class RendererTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val width = 1080
    private val height = 600

    @Test
    fun everyAnimationPhaseDraws() {
        val source = BitmapFactory.decodeResource(context.resources, R.drawable.christmas_background,
            BitmapFactory.Options().apply { inScaled = false })
        val wallpaper = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val cropHeight = source.width * height / width
        val top = (source.height - cropHeight) / 2
        Canvas(wallpaper).drawBitmap(source, Rect(0, top, source.width, top + cropHeight), Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))

        val renderer = LiquidGlassRenderer(3f)
        renderer.config = NowBarConfig()
        renderer.setBackdrop(wallpaper, width, height)
        renderer.setSize(960f, 204f, 0)

        val frames = mutableListOf<Pair<String, Bitmap>>()
        fun shoot(label: String, now: Long) {
            renderer.step(now)
            frames += label to render(wallpaper) { canvas -> renderer.draw(canvas, width / 2f, 420f, 0f, 0f, now) }
        }

        shoot("resting", 100)
        renderer.startEntrance(1000)
        for (t in listOf(150, 420, 580, 700, 1150)) shoot("droplet ${t}ms", 1000L + t)

        val logo = Marks.logo(context.packageManager.getApplicationIcon(context.packageName))
        renderer.showTrack(Track("one", logo, Marks.title("Glass Ocean")), 5000)
        for (t in listOf(150, 450, 640, 820, 1100, 1300, 1850, 2000, 2600)) shoot("track ${t}ms", 5000L + t)

        renderer.setSize(1080f, 540f, 9000)
        shoot("expanding", 9090)
        shoot("expanded", 10500)

        assertNotEquals("the glass changed nothing", wallpaper.getPixel(width / 2, 420), frames[0].second.getPixel(width / 2, 420))

        val columns = 3
        val rows = (frames.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(width * columns, height * rows, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 46f }
        frames.forEachIndexed { index, (label, bitmap) ->
            val x = (index % columns) * width.toFloat()
            val y = (index / columns) * height.toFloat()
            canvas.drawBitmap(bitmap, x, y, null)
            canvas.drawText(label, x + 30f, y + 60f, text)
        }
        Shots.save("animation-frames", sheet, 1200)
    }

    private fun render(wallpaper: Bitmap, draw: (Canvas) -> Unit): Bitmap {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        val node = RenderNode("nowbar").apply { setPosition(0, 0, width, height) }
        val canvas = node.beginRecording()
        canvas.drawBitmap(wallpaper, 0f, 0f, null)
        draw(canvas)
        node.endRecording()
        val renderer = HardwareRenderer()
        renderer.setSurface(reader.surface)
        renderer.setContentRoot(node)
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val image = reader.acquireNextImage()
        val buffer = image.hardwareBuffer!!
        val result = Bitmap.wrapHardwareBuffer(buffer, null)!!.copy(Bitmap.Config.ARGB_8888, false)
        buffer.close()
        image.close()
        renderer.destroy()
        reader.close()
        return result
    }
}
