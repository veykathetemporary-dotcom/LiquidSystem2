package com.liquidsystem.nowbar

import java.io.ByteArrayInputStream
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowBarLogicTest {
    @Test
    fun settingsSurviveSavingAndLoading() {
        val changed = NowBarConfig(
            enabled = true, refraction = 1.3f, thickness = 31f, style = "Spring", trackTransition = false,
            customGeometry = true, offsetX = -40f, cornerRadius = 12f, collapsedWidth = 300f
        )
        assertEquals(changed, NowBarConfig.decode(changed.encode()))
    }

    @Test
    fun damagedSettingsFallBackToDefaults() {
        assertEquals(NowBarConfig(), NowBarConfig.decode(null))
        assertEquals(NowBarConfig(), NowBarConfig.decode("not base64 at all!"))
        val odd = Base64.getEncoder().encodeToString("thickness=NaN\nrefraction=900\nstyle=Wild".toByteArray())
        val loaded = NowBarConfig.decode(odd)
        assertEquals(18f, loaded.thickness, 0f)
        assertEquals(1.5f, loaded.refraction, 0f)
        assertEquals("Fluid", loaded.style)
    }

    @Test
    fun encodedSettingsAreSafeInAShellCommand() {
        assertTrue(NowBarConfig().encode().matches(Regex("[A-Za-z0-9+/=]+")))
    }

    @Test
    fun limitsApplyToChosenSizesWithoutForgettingThem() {
        val narrow = NowBarConfig(collapsedWidth = 420f, maxWidth = 300f).sanitized()
        assertEquals(420f, narrow.collapsedWidth, 0f)
        assertEquals(300f, NowBarGeometry.targetWidth(narrow, false), 0f)
        val crossed = NowBarConfig(minWidth = 320f, maxWidth = 240f).sanitized()
        assertTrue(crossed.maxWidth >= crossed.minWidth)
    }

    @Test
    fun springOvershootStaysWithinTheStretchAllowance() {
        val spring = Spring()
        spring.snap(100f)
        spring.aim(400f)
        var highest = 0f
        var frames = 0
        while (spring.step(.016f, 120f, .18f, 14f) && frames++ < 2000) highest = maxOf(highest, spring.value)
        assertTrue("overshoot $highest", highest <= 414.01f)
        assertEquals(400f, spring.value, .001f)
    }

    @Test
    fun skippingSongsQuicklyNeverStacksAnimations() {
        val queue = TrackTransition<String>()
        queue.offer("one", 0)
        queue.offer("two", 100) // before any title is shown: simply retargets
        assertEquals("two", queue.current)
        assertEquals(TrackTransition.Mode.FULL, queue.mode)
        queue.offer("three", 1800) // title is morphing: wait
        queue.offer("four", 1900) // replaces "three"
        assertEquals("two", queue.current)
        queue.advance(2200)
        assertEquals("four", queue.current)
        assertEquals("two", queue.previous)
        assertEquals(TrackTransition.Mode.RETITLE, queue.mode)
        assertEquals(-1f, queue.advance(4000), 0f)
        assertEquals(TrackTransition.Mode.IDLE, queue.mode)
    }

    @Test
    fun cancelStopsTheTransition() {
        val queue = TrackTransition<String>()
        assertNull(queue.current)
        queue.offer("one", 0)
        queue.cancel()
        assertEquals(-1f, queue.advance(10), 0f)
    }

    @Test
    fun distanceFieldIsBelowHalfInsideAndAboveHalfOutside() {
        val inside = BooleanArray(32 * 32) { it % 32 in 10..21 && it / 32 in 10..21 }
        val field = DistanceField.encode(inside, 32, 32, 8f)
        assertTrue(field[16 * 32 + 16] < 128)
        assertTrue(field[0] > 128)
        assertEquals(128f, field[16 * 32 + 10].toFloat(), 10f)
    }

    @Test
    fun scannerFindsClassNamesAcrossChunks() {
        fun entry(name: String) = byteArrayOf(name.length.toByte()) + name.toByteArray() + byteArrayOf(0)
        val filler = ByteArray((1 shl 20) - 20) { 1 }
        val data = entry("Lcom/android/systemui/facewidget/NowBarMediaCardView;") + filler +
            entry("Lcom/samsung/NowBarCardStackView;") + entry("just a NowBar sentence")
        val names = ClassNameScanner.scan(ByteArrayInputStream(data), "NowBar")
        assertEquals(
            setOf("com.android.systemui.facewidget.NowBarMediaCardView", "com.samsung.NowBarCardStackView"),
            names
        )
    }
}
