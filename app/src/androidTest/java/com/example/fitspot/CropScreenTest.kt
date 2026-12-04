package com.example.fitspot

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.fitspot.ui.screens.CropScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.min

@RunWith(AndroidJUnit4::class)
class CropScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun str(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private val photo: Bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)

    /** Drags the top-left corner of the crop box toward the middle of the image. */
    private fun dragTopLeftCornerToCenter() {
        rule.onNodeWithContentDescription(str(R.string.crop_area_description)).performTouchInput {
            // The square photo is letterboxed to the largest square in the canvas.
            val side = min(width, height).toFloat()
            val left = (width - side) / 2f
            val top = (height - side) / 2f
            swipe(
                start = Offset(left + 4f, top + 4f),
                end = Offset(left + side * 0.5f, top + side * 0.5f),
                durationMillis = 300
            )
        }
    }

    @Test
    fun dontCrop_keepsTheWholeImage() {
        var skipped = 0
        var cropped: Bitmap? = null
        rule.setContent {
            CropScreen(bitmap = photo, onCropped = { cropped = it }, onSkip = { skipped++ })
        }

        rule.onNodeWithText(str(R.string.crop_skip)).performClick()

        assertEquals(1, skipped)
        assertNull(cropped)
    }

    @Test
    fun cropWithoutTouchingTheBox_returnsTheFullImage() {
        var cropped: Bitmap? = null
        rule.setContent { CropScreen(bitmap = photo, onCropped = { cropped = it }, onSkip = {}) }

        rule.onNodeWithText(str(R.string.crop_confirm)).performClick()

        assertNotNull(cropped)
        assertEquals(400, cropped!!.width)
        assertEquals(400, cropped!!.height)
    }

    @Test
    fun draggingACorner_shrinksTheCroppedImage() {
        var cropped: Bitmap? = null
        rule.setContent { CropScreen(bitmap = photo, onCropped = { cropped = it }, onSkip = {}) }

        dragTopLeftCornerToCenter()
        rule.onNodeWithText(str(R.string.crop_confirm)).performClick()

        assertNotNull(cropped)
        assertTrue("width was ${cropped!!.width}", cropped!!.width in 100..300)
        assertTrue("height was ${cropped!!.height}", cropped!!.height in 100..300)
    }

    @Test
    fun cropSelection_survivesRotation() {
        var cropped: Bitmap? = null
        val tester = StateRestorationTester(rule)
        tester.setContent { CropScreen(bitmap = photo, onCropped = { cropped = it }, onSkip = {}) }

        dragTopLeftCornerToCenter()
        tester.emulateSavedInstanceStateRestore() // what a rotation does to remembered state
        rule.onNodeWithText(str(R.string.crop_confirm)).performClick()

        assertNotNull(cropped)
        assertTrue("selection was reset: width ${cropped!!.width}", cropped!!.width < 400)
    }
}
