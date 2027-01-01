package com.liquidsystem

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.NowBarKeys
import com.liquidsystem.xposed.NowBarController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.concurrent.thread

/** Stands in for Samsung's card: the controller finds cards by this kind of class name. */
class StandInNowBarMediaCardView(context: Context) : FrameLayout(context)

/** A card that puts its own height back whenever anything else changes it. */
class StandInNowBarStubbornCardView(context: Context) : FrameLayout(context) {
    var ownHeight = 0

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (ownHeight > 0 && layoutParams.height != ownHeight) {
            post { layoutParams = layoutParams.also { it.height = ownHeight } }
        }
    }
}

/**
 * Drives the System UI code against a stand-in card. This cannot show that Samsung's real views
 * behave the same way; that needs the phone.
 *
 * It never waits for the main thread to go idle: the glass keeps moving, so it may not.
 */
@RunWith(AndroidJUnit4::class)
class NowBarHookTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Float) = (dp * density).toInt()
    private lateinit var activity: Activity
    private lateinit var watchdog: Thread

    private fun put(key: String, value: String) {
        Settings.Global.putString(context.contentResolver, key, value)
    }

    private fun onMain(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { runCatching(block).onFailure { failure = it } }
        failure?.let { throw it }
    }

    private fun step(name: String) = Log.i("LiquidSystem", "test step: $name")

    private fun status() = Settings.Global.getString(context.contentResolver, NowBarKeys.STATUS).orEmpty()

    @Before
    fun openABlankScreen() {
        watchdog = thread(isDaemon = true) {
            try {
                Thread.sleep(120_000)
                Log.e("LiquidSystem", "test stuck; main thread:\n" + Looper.getMainLooper().thread.stackTrace.joinToString("\n"))
            } catch (_: InterruptedException) {
            }
        }
        instrumentation.uiAutomation.adoptShellPermissionIdentity()
        put(NowBarKeys.OFF, "0")
        put(NowBarKeys.STARTS, "")
        activity = Shots.openApp()
    }

    @After
    fun tidyUp() {
        put(NowBarKeys.OFF, "0")
        put(NowBarKeys.CONFIG, NowBarConfig().encode())
        onMain { activity.finish() }
        instrumentation.uiAutomation.dropShellPermissionIdentity()
        watchdog.interrupt()
    }

    /** Layout passes and drawn frames over two quiet seconds. */
    private fun quietActivity(view: android.view.View): Pair<Int, Int> {
        var layouts = 0
        var frames = 0
        val layout = ViewTreeObserver.OnGlobalLayoutListener { layouts++ }
        val draw = ViewTreeObserver.OnDrawListener { frames++ }
        onMain {
            view.viewTreeObserver.addOnGlobalLayoutListener(layout)
            view.viewTreeObserver.addOnDrawListener(draw)
        }
        Thread.sleep(2000)
        onMain {
            view.viewTreeObserver.removeOnGlobalLayoutListener(layout)
            view.viewTreeObserver.removeOnDrawListener(draw)
        }
        Log.i("LiquidSystem", "quiet two seconds: $layouts layouts, $frames frames")
        return layouts to frames
    }

    @Test
    fun replacesGlassAppliesGeometryReactsToSongsAndRestores() {
        var session: MediaSession? = null
        try {
            put(NowBarKeys.CONFIG, NowBarConfig(
                enabled = true, customGeometry = true, collapsedWidth = 300f, collapsedHeight = 96f,
                contentPadding = 8f, offsetY = -20f, dropletEntrance = false
            ).encode())

            lateinit var card: StandInNowBarMediaCardView
            lateinit var title: TextView
            val original = ColorDrawable(Color.RED)
            var clicks = 0
            lateinit var button: Button
            val controller = NowBarController { _, message, error -> Log.w("LiquidSystem", message, error) }
            step("build the card")
            onMain {
                card = StandInNowBarMediaCardView(activity).apply {
                    background = original
                    setPadding(px(6f), px(6f), px(6f), px(6f))
                }
                title = TextView(activity).apply { text = "First Song"; setTextColor(Color.WHITE) }
                button = Button(activity).apply { text = "Play"; setOnClickListener { clicks++ } }
                card.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL or Gravity.START))
                card.addView(button, FrameLayout.LayoutParams(px(80f), px(48f), Gravity.CENTER_VERTICAL or Gravity.END))
                val host = FrameLayout(activity).apply { setBackgroundColor(Color.rgb(16, 24, 48)) }
                host.addView(card, FrameLayout.LayoutParams(px(360f), px(80f), Gravity.CENTER))
                // Replaces the app's page, so only the card under test is animating.
                activity.setContentView(host)
            }
            Thread.sleep(500)
            step("attach")
            onMain { controller.onViewAttached(card) }
            Thread.sleep(4000)

            step("check the glass and size")
            onMain {
                assertNotSame("Samsung's background is still there", original, card.background)
                assertEquals(px(300f).toFloat(), card.width.toFloat(), 3f)
                assertEquals(px(96f).toFloat(), card.height.toFloat(), 3f)
                assertEquals(-20f * density, card.translationY, 2f)
                button.performClick()
                assertEquals("buttons must keep working", 1, clicks)
            }
            assertTrue("status was ${status()}", status().endsWith("|active|StandInNowBarMediaCardView"))
            val layout = Settings.Global.getString(context.contentResolver, NowBarKeys.LAYOUT).orEmpty()
            assertTrue("no layout snapshot: $layout", layout.contains("StandInNowBarMediaCardView "))
            assertTrue("the snapshot must not hold what is on screen", !layout.contains("First Song"))
            val (layouts, frames) = quietActivity(card)
            assertTrue("the card is being laid out over and over: $layouts", layouts <= 2)
            assertTrue("resting glass redraws too often: $frames", frames <= 75)
            Shots.screen("hook-standin-card")

            step("play a song")
            onMain {
                session = MediaSession(activity, "liquid-test").apply {
                    setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
                    setMetadata(song("First Song"))
                    isActive = true
                }
            }
            Thread.sleep(1200)
            step("skip to the next song")
            onMain { session!!.setMetadata(song("Second Song")) }
            Thread.sleep(900)
            onMain { assertEquals("the song change was not noticed", 0f, title.alpha, 0f) }
            Shots.screen("hook-standin-track")
            Thread.sleep(3200)
            onMain { assertEquals(1f, title.alpha, .01f) }

            step("Samsung expands the card")
            onMain { card.layoutParams = card.layoutParams.also { it.height = px(200f) } }
            Thread.sleep(4000)
            onMain { assertEquals(px(180f).toFloat(), card.height.toFloat(), 3f) }

            step("switch off")
            onMain { card.layoutParams = card.layoutParams.also { it.height = px(80f) } }
            Thread.sleep(1500)
            put(NowBarKeys.OFF, "1")
            Thread.sleep(1500)
            onMain {
                assertSame("the original background was not restored", original, card.background)
                assertEquals(px(360f).toFloat(), card.width.toFloat(), 1f)
                assertEquals(px(80f).toFloat(), card.height.toFloat(), 1f)
                assertEquals(0f, card.translationY, .1f)
                assertEquals(px(6f), card.paddingTop)
            }
        } finally {
            session?.release()
        }
    }

    @Test
    fun stopsResizingACardThatKeepsPuttingItsSizeBack() {
        put(NowBarKeys.CONFIG, NowBarConfig(
            enabled = true, customGeometry = true, collapsedHeight = 96f, dropletEntrance = false, liquidMovement = 0f
        ).encode())
        lateinit var card: StandInNowBarStubbornCardView
        onMain {
            card = StandInNowBarStubbornCardView(activity).apply { ownHeight = px(80f) }
            card.addView(TextView(activity).apply { text = "Timer" })
            val host = FrameLayout(activity)
            host.addView(card, FrameLayout.LayoutParams(px(360f), px(80f), Gravity.CENTER))
            activity.setContentView(host)
        }
        Thread.sleep(500)
        onMain { NowBarController { _, message, error -> Log.w("LiquidSystem", message, error) }.onViewAttached(card) }
        Thread.sleep(3000)
        val (layouts, frames) = quietActivity(card)
        assertTrue("still fighting over the size: $layouts layouts", layouts <= 2)
        assertTrue("with liquid movement off nothing should redraw: $frames", frames <= 3)
        assertTrue("status was ${status()}", status().contains("size controls paused"))
    }

    @Test
    fun putsSamsungsViewsBackAfterItAnimatesACardAndTwoCardsShareAContainer() {
        put(NowBarKeys.CONFIG, NowBarConfig(
            enabled = true, customGeometry = true, collapsedWidth = 300f, collapsedHeight = 96f,
            dropletEntrance = false, liquidMovement = 0f
        ).encode())
        lateinit var first: StandInNowBarMediaCardView
        lateinit var second: StandInNowBarMediaCardView
        lateinit var shared: LinearLayout
        onMain {
            shared = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            first = StandInNowBarMediaCardView(activity).apply { addView(TextView(activity).apply { text = "Timer" }) }
            second = StandInNowBarMediaCardView(activity).apply { addView(TextView(activity).apply { text = "Battery" }) }
            shared.addView(first, LinearLayout.LayoutParams(px(200f), px(80f)))
            shared.addView(second, LinearLayout.LayoutParams(px(200f), px(80f)))
            val host = FrameLayout(activity)
            host.addView(shared, FrameLayout.LayoutParams(px(200f), px(260f), Gravity.CENTER))
            activity.setContentView(host)
        }
        Thread.sleep(500)
        onMain {
            val controller = NowBarController { _, message, error -> Log.w("LiquidSystem", message, error) }
            controller.onViewAttached(first)
            controller.onViewAttached(second)
        }
        Thread.sleep(4000)
        onMain {
            // At least the card's width; the springy overshoot can leave it a little wider.
            assertTrue("the container was not widened: ${shared.layoutParams.width}", shared.layoutParams.width >= px(300f))
            assertEquals(false, shared.clipChildren)
        }

        step("Samsung animates the first card")
        for (dp in 84..104 step 4) {
            onMain { first.layoutParams = first.layoutParams.also { it.height = px(dp.toFloat()) } }
            Thread.sleep(16)
        }
        onMain { first.layoutParams = first.layoutParams.also { it.height = px(105f) } }
        Thread.sleep(3000)
        put(NowBarKeys.OFF, "1")
        Thread.sleep(2000)
        onMain {
            assertEquals("Samsung's final height was lost", px(105f), first.layoutParams.height)
            assertEquals(px(80f), second.layoutParams.height)
            assertEquals(px(200f), first.layoutParams.width)
            assertEquals(px(200f), second.layoutParams.width)
            assertEquals("the container kept our width", px(200f), shared.layoutParams.width)
            assertEquals(px(260f), shared.layoutParams.height)
            assertEquals("the container kept our clipping", true, shared.clipChildren)
        }
    }

    @Test
    fun reportsTheStatusBarWhenAskedAndKeepsTheAlwaysOnDisplayReportApart() {
        put(NowBarKeys.CONFIG, NowBarConfig(enabled = true, dropletEntrance = false, liquidMovement = 0f).encode())
        put(NowBarKeys.STATUS, "untouched")
        put(NowBarKeys.TOP, "")
        lateinit var bar: FrameLayout
        lateinit var card: StandInNowBarMediaCardView
        onMain {
            bar = FrameLayout(activity).apply { id = R.id.status_bar }
            bar.addView(TextView(activity).apply { text = "Private words" })
            card = StandInNowBarMediaCardView(activity)
            val host = FrameLayout(activity)
            host.addView(bar, FrameLayout.LayoutParams(px(300f), px(30f), Gravity.TOP))
            host.addView(card, FrameLayout.LayoutParams(px(300f), px(80f), Gravity.CENTER))
            activity.setContentView(host)
        }
        Thread.sleep(500)
        onMain {
            NowBarController { _, message, error -> Log.w("LiquidSystem", message, error) }.onViewAttached(bar)
        }
        put(NowBarKeys.ASK, System.currentTimeMillis().toString())
        Thread.sleep(1500)
        val top = Settings.Global.getString(context.contentResolver, NowBarKeys.TOP).orEmpty()
        assertTrue("no status bar outline: $top", top.contains("status_bar") && top.contains("TextView"))
        assertTrue("the outline must not hold what is on screen", !top.contains("Private words"))

        put(NowBarKeys.STATUS, "untouched")
        onMain {
            NowBarController(NowBarKeys.AOD_SUFFIX) { _, message, error -> Log.w("LiquidSystem", message, error) }
                .onViewAttached(card)
        }
        Thread.sleep(2000)
        assertEquals("untouched", status())
        val aod = Settings.Global.getString(context.contentResolver, NowBarKeys.STATUS + NowBarKeys.AOD_SUFFIX).orEmpty()
        assertTrue("status was $aod", aod.endsWith("|active|StandInNowBarMediaCardView"))
    }

    /** Built like the media card on a Galaxy S25: painted layers stacked on top of each other. */
    @Test
    fun glassReplacesTheCardSamsungPaintsAndIsNotBuriedUnderIt() {
        put(NowBarKeys.CONFIG, NowBarConfig(enabled = true, dropletEntrance = false, liquidMovement = 0f).encode())
        fun paint() = GradientDrawable().apply { setColor(Color.RED); cornerRadius = px(32f).toFloat() }
        lateinit var card: StandInNowBarMediaCardView
        lateinit var pill: FrameLayout
        val layers = mutableListOf<Pair<View, Drawable>>()
        onMain {
            fun layer(viewId: Int) = FrameLayout(activity).apply {
                id = viewId
                background = paint()
                layers += this to background
            }
            card = StandInNowBarMediaCardView(activity)
            pill = layer(R.id.nowbar_cardview_background).apply { clipToOutline = true }
            val content = FrameLayout(activity).apply { id = R.id.normal_content_rootview }
            content.addView(layer(R.id.stack_background_cardview), FrameLayout.LayoutParams(-1, -1))
            content.addView(layer(R.id.nowbar_card_border_stroke_view), FrameLayout.LayoutParams(-1, -1))
            content.addView(TextView(activity).apply { text = "Song"; setTextColor(Color.WHITE) })
            pill.addView(content, FrameLayout.LayoutParams(-1, -1))
            card.addView(pill, FrameLayout.LayoutParams(-1, -1))
            val opened = layer(R.id.expand_content_rootview).apply { alpha = 0f }
            card.addView(opened, FrameLayout.LayoutParams(px(360f), px(300f), Gravity.CENTER))
            val host = FrameLayout(activity).apply { setBackgroundColor(Color.rgb(16, 24, 48)) }
            host.addView(card, FrameLayout.LayoutParams(px(240f), px(64f), Gravity.CENTER))
            activity.setContentView(host)
        }
        Thread.sleep(500)
        onMain { NowBarController { _, message, error -> Log.w("LiquidSystem", message, error) }.onViewAttached(card) }
        Thread.sleep(3000)

        fun redness(): Int {
            val at = IntArray(2)
            onMain { pill.getLocationOnScreen(at) }
            val screen = instrumentation.uiAutomation.takeScreenshot()
            val pixel = screen.getPixel(at[0] + pill.width * 3 / 4, at[1] + pill.height / 2)
            return Color.red(pixel) - Color.blue(pixel)
        }
        Shots.screen("hook-standin-layers")
        assertTrue("Samsung's paint still shows over the glass: ${redness()}", redness() < 60)
        onMain {
            assertTrue("the glass is not on the visible card", pill.background.javaClass.simpleName == "GlassDrawable")
            layers.forEach { (view, original) -> assertNotSame(original, view.background) }
        }

        put(NowBarKeys.OFF, "1")
        Thread.sleep(1500)
        onMain { layers.forEach { (view, original) -> assertSame("a layer was not restored", original, view.background) } }
        assertTrue("Samsung's card did not come back", redness() > 150)
    }

    private fun song(name: String) =
        MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, name).build()
}
