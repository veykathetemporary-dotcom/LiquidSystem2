package com.liquidsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.NowBarStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the app's own Now bar page the way a person would. */
@RunWith(AndroidJUnit4::class)
class NowBarPageTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun saved() = NowBarStore(compose.activity).load()

    private fun tapSlider(title: String, fraction: Float) {
        compose.onNodeWithTag("slider:$title").performScrollTo()
            .performTouchInput { click(Offset(width * fraction, height - 28.dp.toPx())) }
        compose.waitForIdle()
    }

    @Test
    fun controlsSaveAndDoNotUndoEachOther() {
        NowBarStore(compose.activity).save(NowBarConfig(liquidMovement = 0f))
        compose.onNodeWithText("SYSTEM UI").performScrollTo().performClick()
        compose.onNodeWithText("Now bar").performScrollTo().performClick()
        compose.waitForIdle()
        Thread.sleep(2200)
        Shots.screen("page-system")

        compose.onNodeWithText("Size").performClick()
        tapSlider("Collapsed width", .93f)
        val chosenWidth = saved().collapsedWidth
        assertTrue("width was $chosenWidth", chosenWidth > 390f)
        assertTrue(saved().customGeometry)
        tapSlider("Collapsed height", .5f)
        assertTrue(saved().collapsedHeight > 150f)
        assertEquals("a second slider undid the first", chosenWidth, saved().collapsedWidth, 0f)
        Thread.sleep(900)
        Shots.screen("page-size")

        compose.onNodeWithText("Reset size & position to default").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(NowBarConfig(liquidMovement = 0f), saved())

        compose.onNodeWithText("Position").performClick()
        tapSlider("Corner radius", .2f)
        assertTrue(saved().cornerRadius < 25f)
        Shots.screen("page-position")

        compose.onNodeWithText("Glass").performClick()
        tapSlider("Fluid thickness", .9f)
        assertTrue(saved().thickness > 30f)
        Thread.sleep(600)
        Shots.screen("page-glass")

        compose.onNodeWithText("Motion").performClick()
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))[0]
            .performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(saved().dropletEntrance)
        Shots.screen("page-motion")

        compose.onNodeWithText("Next song").performClick()
        Thread.sleep(1000)
        Shots.screen("preview-track-logo")
        Thread.sleep(2600)
        compose.onNodeWithText("Expand").performClick()
        Thread.sleep(1500)
        Shots.screen("preview-expanded")
    }
}
