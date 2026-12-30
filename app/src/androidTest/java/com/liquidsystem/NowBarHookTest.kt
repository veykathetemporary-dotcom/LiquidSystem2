package com.liquidsystem

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.NowBarKeys
import com.liquidsystem.xposed.NowBarController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Stands in for Samsung's card: the controller finds cards by this kind of class name. */
class StandInNowBarMediaCardView(context: Context) : FrameLayout(context)

/**
 * Drives the System UI code against a stand-in card. This cannot show that Samsung's real views
 * behave the same way; that needs the phone.
 */
@RunWith(AndroidJUnit4::class)
class NowBarHookTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Float) = (dp * density).toInt()

    private fun put(key: String, value: String) {
        Settings.Global.putString(context.contentResolver, key, value)
    }

    @Test
    fun replacesGlassAppliesGeometryReactsToSongsAndRestores() {
        instrumentation.uiAutomation.adoptShellPermissionIdentity()
        var session: MediaSession? = null
        try {
            put(NowBarKeys.OFF, "0")
            put(NowBarKeys.STARTS, "")
            put(NowBarKeys.CONFIG, NowBarConfig(
                enabled = true, customGeometry = true, collapsedWidth = 300f, collapsedHeight = 96f,
                contentPadding = 8f, offsetY = -20f, dropletEntrance = false
            ).encode())

            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var card: StandInNowBarMediaCardView
                lateinit var title: TextView
                val original = ColorDrawable(Color.RED)
                var clicks = 0
                lateinit var button: Button
                scenario.onActivity { activity ->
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
                    activity.addContentView(host, FrameLayout.LayoutParams(-1, -1))
                }
                instrumentation.waitForIdleSync()
                val controller = NowBarController { _, _, _ -> }
                scenario.onActivity { controller.onViewAttached(card) }
                Thread.sleep(1800)

                scenario.onActivity {
                    assertNotSame("Samsung's background is still there", original, card.background)
                    assertEquals(px(300f).toFloat(), card.width.toFloat(), 3f)
                    assertEquals(px(96f).toFloat(), card.height.toFloat(), 3f)
                    assertEquals(-20f * density, card.translationY, 2f)
                    button.performClick()
                    assertEquals("buttons must keep working", 1, clicks)
                }
                val status = Settings.Global.getString(context.contentResolver, NowBarKeys.STATUS)
                assertTrue("status was $status", status.contains("|active|StandInNowBarMediaCardView"))
                Shots.screen("hook-standin-card")

                scenario.onActivity { activity ->
                    session = MediaSession(activity, "liquid-test").apply {
                        setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
                        setMetadata(song("First Song"))
                        isActive = true
                    }
                }
                Thread.sleep(1200)
                scenario.onActivity { session!!.setMetadata(song("Second Song")) }
                Thread.sleep(900)
                scenario.onActivity { assertEquals("the song change was not noticed", 0f, title.alpha, 0f) }
                Shots.screen("hook-standin-track")
                Thread.sleep(3200)
                scenario.onActivity { assertEquals(1f, title.alpha, .01f) }

                put(NowBarKeys.OFF, "1")
                Thread.sleep(1500)
                scenario.onActivity {
                    assertSame("the original background was not restored", original, card.background)
                    assertEquals(px(360f).toFloat(), card.width.toFloat(), 1f)
                    assertEquals(px(80f).toFloat(), card.height.toFloat(), 1f)
                    assertEquals(0f, card.translationY, .1f)
                    assertEquals(px(6f), card.paddingTop)
                }
            }
        } finally {
            session?.release()
            put(NowBarKeys.OFF, "0")
            put(NowBarKeys.CONFIG, NowBarConfig().encode())
            instrumentation.uiAutomation.dropShellPermissionIdentity()
        }
    }

    private fun song(name: String) =
        MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, name).build()
}
