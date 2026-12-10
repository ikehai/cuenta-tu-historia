package org.cuentatuhistoria

import android.content.pm.ActivityInfo
import android.graphics.Matrix
import android.util.Size
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.*

@RunWith(AndroidJUnit4::class)
class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private fun open(question: Int) {
        ui.runOnUiThread { AppModel.get(ui.activity.application).journal.move(question) }
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Pregunta $question").assertIsDisplayed()
    }
    @Test fun unansweredPositionResumesAfterActivityRecreation() {
        open(1)
        repeat(6) { ui.onNodeWithText("Siguiente").performClick() }
        ui.onNodeWithText("Pregunta 7").assertIsDisplayed()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Pregunta 7").assertIsDisplayed()
        ui.onNodeWithText("Grabar").assertIsDisplayed()
    }
    @Test fun finishingKeepsQuestion120AndBackStillWorks() {
        open(120)
        ui.onNodeWithText("Terminar").performClick()
        ui.onNodeWithText("Seguir donde ibas").performClick()
        ui.onNodeWithText("Pregunta 120").assertIsDisplayed()
        ui.onNodeWithText("Atrás").performClick()
        ui.onNodeWithText("Pregunta 119").assertIsDisplayed()
    }
    @Test fun activityIsPortraitOnly() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ui.activity.requestedOrientation)
    }
    @Test fun welcomeRetainsSaveFeedback() {
        open(1)
        val feedback = "Video pendiente de guardar. Conservamos sus partes en este teléfono."
        ui.runOnUiThread { AppModel.get(ui.activity.application).status = feedback }
        ui.onNodeWithText("Atrás").performClick()
        ui.onNodeWithText(feedback).performScrollTo().assertIsDisplayed()
    }
    @Test fun portraitPreviewPreservesUprightAxesAndCameraProportions() {
        for(sensor in listOf(90, 270)) {
            val values = FloatArray(9)
            portraitPreviewTransform(360, 480, Size(1280, 720), sensor).getValues(values)
            // Sensor rotation belongs to TextureView. A second rotation makes an upright subject sideways.
            assertEquals(0f, values[Matrix.MSKEW_X], .001f)
            assertEquals(0f, values[Matrix.MSKEW_Y], .001f)
            assertTrue(values[Matrix.MSCALE_X] > 0f && values[Matrix.MSCALE_Y] > 0f)
            val imageWidth = 360 * values[Matrix.MSCALE_X]
            val imageHeight = 480 * values[Matrix.MSCALE_Y]
            assertEquals(720f / 1280, imageWidth / imageHeight, .001f)
            assertTrue(imageWidth >= 360 && imageHeight >= 480)
            val center = floatArrayOf(180f, 240f)
            portraitPreviewTransform(360, 480, Size(1280, 720), sensor).mapPoints(center)
            assertEquals(180f, center[0], .001f)
            assertEquals(240f, center[1], .001f)
        }
    }
    @Test fun largeFontRecordingKeepsCameraAndStopVisible() {
        ui.activity.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                MaterialTheme {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp)) {
                        RecordingContent(120, true, 3661, "Queda espacio para unos 20 minutos") { Box(Modifier.fillMaxSize().testTag("camera")) }
                        RecordButton(true, true) {}
                    }
                }
            }
        }
        ui.onNodeWithText("Detener").assertIsDisplayed().assertHasClickAction()
        ui.onNodeWithText("1:01:01").assertIsDisplayed()
        ui.onNodeWithTag("camera").assertIsDisplayed().assertHeightIsAtLeast(120.dp)
    }
}
