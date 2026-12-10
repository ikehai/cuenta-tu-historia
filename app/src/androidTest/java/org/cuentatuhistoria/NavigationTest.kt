package org.cuentatuhistoria

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
}
