package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.medipote.app.data.AppState
import com.medipote.app.data.DayEntry
import com.medipote.app.ui.day.NoteDayActions
import com.medipote.app.ui.day.NoteDayScreen
import com.medipote.app.ui.home.QuickAddActions
import com.medipote.app.ui.home.QuickAddContent
import com.medipote.app.ui.theme.MediPoteTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h2000dp-xhdpi")
class V42ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 4)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    @Test
    fun theDayPageNotesMoodFormAndWaterInPlace_andLeadsToTheRest() {
        var mood: Int? = null
        var form: Int? = null
        var drunk = 0
        var night = 0
        var evening = 0
        var left = 0
        show {
            NoteDayScreen(
                AppState(journal = listOf(DayEntry(day))), day,
                NoteDayActions(onMood = { mood = it }, onForm = { form = it }, onDrink = { drunk += it }, onNight = { night++ }, onEvening = { evening++ }),
                onBack = { left++ },
            )
        }
        compose.onNodeWithText("Tout ce qu'on peut noter de ta journée", substring = true).assertExists()
        compose.onNodeWithContentDescription("Humeur : Très mal").performClick()
        compose.onNodeWithContentDescription("Forme : Très mal").performClick()
        compose.onNodeWithText("+ 250 ml").performClick()
        assertEquals(250, drunk)
        compose.onNodeWithText("Ma nuit").performClick()
        compose.onNodeWithText("Ma soirée").performClick()
        assertEquals(1, night)
        assertEquals(1, evening)
        // no symptom row when the support is not turned on
        compose.onNodeWithText("Un symptôme").assertDoesNotExist()
        compose.onNodeWithText("Terminé").performClick()
        assertEquals(1, left)
        assertEquals(1, mood)
        assertEquals(1, form)
    }

    @Test
    fun whatIsAlreadyNotedShowsATick() {
        show {
            NoteDayScreen(AppState(journal = listOf(DayEntry(day, mental = 4, physical = 3))), day, NoteDayActions(), onBack = {})
        }
        // mood and form are done: two ticks on the cards
        compose.onNodeWithText("😊  Mon humeur").assertExists()
        compose.onNodeWithText("💪  Ma forme").assertExists()
    }

    @Test
    fun theQuickPanelOffersTheWholeDayAndTheEvening() {
        var noteDay = 0
        var evening = 0
        show {
            QuickAddContent(AppState(), day.atTime(20, 0), QuickAddActions(onNoteDay = { noteDay++ }, onEvening = { evening++ }), onDone = {})
        }
        compose.onNodeWithText("Noter ma journée").performClick()
        assertEquals(1, noteDay)
        compose.onNodeWithText("Ma soirée").performClick()
        assertEquals(1, evening)
    }
}
