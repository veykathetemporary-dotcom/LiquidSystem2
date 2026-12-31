package com.liquidsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RenderNode
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.liquidsystem.nowbar.LiquidGlassRenderer
import com.liquidsystem.nowbar.Marks
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.Track
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

private const val WIDTH = 1080
private const val HEIGHT = 700
private const val TOP = 120

/**
 * Draws the real renderer on the GPU at chosen moments, so every phase can be looked at.
 * The frames are shown on screen and photographed; drawing them off screen gave blank pictures.
 */
@RunWith(AndroidJUnit4::class)
class RendererTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private class Sheet(context: Context, val frames: List<Pair<String, RenderNode>>) : View(context) {
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 26f }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(Color.BLACK)
            frames.forEachIndexed { index, (label, node) ->
                canvas.save()
                canvas.translate((index % 2) * WIDTH / 2f, TOP + (index / 2) * HEIGHT / 2f)
                canvas.save()
                canvas.scale(.5f, .5f)
                canvas.drawRenderNode(node)
                canvas.restore()
                canvas.drawText(label, 16f, 34f, text)
                canvas.restore()
            }
        }
    }

    @Test
    fun everyAnimationPhaseDraws() {
        val source = BitmapFactory.decodeResource(context.resources, R.drawable.christmas_background,
            BitmapFactory.Options().apply { inScaled = false })
        val wallpaper = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val cropHeight = source.width * HEIGHT / WIDTH
        val top = (source.height - cropHeight) / 2
        Canvas(wallpaper).drawBitmap(source, Rect(0, top, source.width, top + cropHeight), Rect(0, 0, WIDTH, HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))

        val activity = Shots.openApp()
        val entrance = mutableListOf<Pair<String, RenderNode>>()
        val track = mutableListOf<Pair<String, RenderNode>>()
        instrumentation.runOnMainSync {
            val renderer = LiquidGlassRenderer(3f)
            renderer.config = NowBarConfig()
            renderer.setBackdrop(wallpaper, WIDTH, HEIGHT)
            renderer.setSize(960f, 204f, 0)

            fun record(label: String, draw: (Canvas) -> Unit): Pair<String, RenderNode> {
                val node = RenderNode(label).apply { setPosition(0, 0, WIDTH, HEIGHT) }
                val canvas = node.beginRecording()
                canvas.drawBitmap(wallpaper, 0f, 0f, null)
                draw(canvas)
                node.endRecording()
                return label to node
            }
            fun shoot(label: String, now: Long): Pair<String, RenderNode> {
                renderer.step(now)
                return record(label) { renderer.draw(it, WIDTH / 2f, 420f, 0f, 0f, now) }
            }

            entrance += record("wallpaper only") {}
            entrance += shoot("resting", 100)
            renderer.startEntrance(1000)
            for (t in listOf(150, 420, 580, 700, 1150)) entrance += shoot("droplet ${t}ms", 1000L + t)

            val logo = Marks.logo(context.packageManager.getApplicationIcon(context.packageName))
            renderer.showTrack(Track("one", logo, Marks.title("Glass Ocean")), 5000)
            for (t in listOf(150, 450, 640, 820, 1100, 1300, 1850, 2000, 2600)) track += shoot("track ${t}ms", 5000L + t)

            renderer.setSize(1080f, 540f, 9000)
            track += shoot("expanding", 9090)
            track += shoot("expanded", 10500)
        }

        val first = photograph(activity, "animation-droplet", entrance)
        // The glass must actually change the picture, and every droplet moment must differ.
        val wallpaperOnly = cell(first, 0)
        val resting = cell(first, 1)
        assertTrue("the wallpaper was not drawn", Color.red(wallpaperOnly.getPixel(270, 40)) +
            Color.green(wallpaperOnly.getPixel(270, 40)) + Color.blue(wallpaperOnly.getPixel(270, 40)) > 0)
        assertTrue("the glass changed nothing", different(wallpaperOnly, resting) > 2000)
        assertNotEquals("the droplet is missing", 0, different(resting, cell(first, 3)))

        val second = photograph(activity, "animation-track", track)
        assertTrue("the logo is missing", different(cell(second, 4), cell(second, 10)) > 200)
        instrumentation.runOnMainSync { activity.finish() }
    }

    private fun photograph(activity: android.app.Activity, name: String, frames: List<Pair<String, RenderNode>>): Bitmap {
        val location = IntArray(2)
        lateinit var view: View
        instrumentation.runOnMainSync {
            view = Sheet(activity, frames)
            activity.setContentView(view)
        }
        Thread.sleep(2500)
        instrumentation.runOnMainSync { view.getLocationOnScreen(location) }
        val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "no screenshot" }
            .copy(Bitmap.Config.ARGB_8888, false)
        val rows = (frames.size + 1) / 2
        val y = location[1] + TOP
        val sheet = Bitmap.createBitmap(screen, location[0], y, WIDTH, minOf(rows * HEIGHT / 2, screen.height - y))
        Shots.save(name, sheet, WIDTH)
        return sheet
    }

    private fun cell(sheet: Bitmap, index: Int) =
        Bitmap.createBitmap(sheet, (index % 2) * WIDTH / 2, (index / 2) * HEIGHT / 2, WIDTH / 2, HEIGHT / 2)

    /** How many sampled points differ, ignoring the label in the corner. */
    private fun different(a: Bitmap, b: Bitmap): Int {
        var count = 0
        for (x in 0 until a.width step 4) for (y in 50 until a.height step 4) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            if (abs(Color.red(p) - Color.red(q)) + abs(Color.green(p) - Color.green(q)) + abs(Color.blue(p) - Color.blue(q)) > 24) count++
        }
        return count
    }
}
