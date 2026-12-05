package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.medipote.app.data.AppState
import com.medipote.app.data.DoseTime
import com.medipote.app.data.PillPack
import com.medipote.app.data.PillType
import com.medipote.app.data.Treatment
import com.medipote.app.ui.pill.PillMissedScreen
import com.medipote.app.ui.theme.MediPoteTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h3200dp-xhdpi")
class V46ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2027, 5, 10)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private fun state(type: PillType? = null, start: LocalDate = day.minusDays(2), minute: Int = 8 * 60) = AppState(
        onboarded = true,
        treatments = listOf(Treatment("p", name = "Ma pilule", doses = listOf(DoseTime(minute)), startDate = start.minusDays(30), pill = PillPack(21, 7, false, start, type))),
    )

    @Test
    fun withoutAnAnswer_itAsksAndSaysNothingYet() {
        show { PillMissedScreen(state(), day.atTime(7, 0), {}, {}, {}) }
        compose.onNodeWithText("Ça arrive à tout le monde", substring = true).assertExists()
        compose.onNodeWithText("Choisis le retard", substring = true).assertExists()
        compose.onNodeWithText("Moins de 12 h").assertExists()
        compose.onNodeWithText("Plus de 12 h").assertExists()
    }

    @Test
    fun withinTheTimeLeft_itReassures() {
        show { PillMissedScreen(state(), day.atTime(7, 0), {}, {}, {}) }
        compose.onNodeWithText("Moins de 12 h").performClick()
        compose.onNodeWithText("Non").performClick()
        compose.onNodeWithText("Tu es dans le délai : ta protection est maintenue").assertExists()
        compose.onNodeWithText("La contraception d'urgence").assertDoesNotExist()
    }

    @Test
    fun pastTheTimeAtTheStart_withUnprotectedSex_itSaysWhatToDoQuickly() {
        var called: String? = null
        // day 2 of the pack: the start
        show { PillMissedScreen(state(), day.atTime(7, 0), {}, { called = it }, {}) }
        compose.onNodeWithText("Plus de 12 h").performClick()
        compose.onNodeWithText("Oui").performClick()
        compose.onNodeWithText("Il y a une solution à faire vite : la contraception d'urgence").assertExists()
        compose.onNodeWithText("Utilise un préservatif", substring = true).assertExists()
        compose.onNodeWithText("La contraception d'urgence").assertExists()
        compose.onNodeWithText("sans ordonnance", substring = true).assertExists()
        compose.onNodeWithText("📞  0 800 08 11 11").performClick()
        assertEquals("0800081111", called)
    }

    @Test
    fun theTypeChangesTheTimeLeft() {
        show { PillMissedScreen(state(), day.atTime(7, 0), {}, {}, {}) }
        compose.onNodeWithText("Lévonorgestrel seul").performClick()
        compose.onNodeWithText("Moins de 3 h").assertExists()
        compose.onNodeWithText("Plus de 3 h").assertExists()
        compose.onNodeWithText("Drospirénone seule").performClick()
        compose.onNodeWithText("Moins de 24 h").assertExists()
    }

    @Test
    fun whenThePillIsLate_thePillCanBeTakenFromHere() {
        var taken = 0
        // 8:00 pill, now 14:00: still giveable
        show { PillMissedScreen(state(), day.atTime(14, 0), { taken++ }, {}, {}) }
        compose.onNodeWithText("Moins de 12 h").performClick()
        compose.onNodeWithText("Non").performClick()
        compose.onNodeWithText("💊  Je la prends maintenant").performClick()
        assertEquals(1, taken)
    }

    @Test
    fun theSourcesAreOneTapAway() {
        show { PillMissedScreen(state(), day.atTime(7, 0), {}, {}, {}) }
        compose.onNodeWithText("Moins de 12 h").performClick()
        compose.onNodeWithText("Non").performClick()
        compose.onNodeWithContentDescription("En savoir plus : D'où viennent ces conseils ?").performClick()
        compose.onNodeWithText("à faire relire par un professionnel", substring = true).assertExists()
        assertNotNull(PillType.COMBINED)
    }
}
