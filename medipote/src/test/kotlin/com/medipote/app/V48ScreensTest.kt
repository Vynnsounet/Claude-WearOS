package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.medipote.app.data.AppState
import com.medipote.app.data.PainEntry
import com.medipote.app.domain.Pain
import com.medipote.app.ui.home.QuickAddActions
import com.medipote.app.ui.home.QuickAddContent
import com.medipote.app.ui.pain.PainEntryScreen
import com.medipote.app.ui.pain.PainPanel
import com.medipote.app.ui.theme.MediPoteTheme
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h4000dp-xhdpi")
class V48ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val now: LocalDateTime = LocalDate.of(2027, 7, 20).atTime(16, 30)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    @Test
    fun aNoteNeedsAPlaceAndAnIntensity() {
        var saved: PainEntry? = null
        show { PainEntryScreen(null, now, { saved = it }, {}, {}) }
        compose.onNodeWithText("Enregistrer").assertIsNotEnabled()
        compose.onNodeWithText("Cervicales, nuque").performClick()
        compose.onNodeWithText("Enregistrer").assertIsNotEnabled()
        compose.onNodeWithText("8").performClick()
        compose.onNodeWithText("8/10 : forte").assertExists()
        compose.onNodeWithText("Enregistrer").assertIsEnabled().performClick()
        val n = saved!!
        assertEquals(listOf("p_cervical"), n.zones)
        assertEquals(8, n.intensity)
        assertEquals(now.withSecond(0).withNano(0), n.at)
    }

    @Test
    fun severalPlaces_eachWithItsOwnIntensity_andTheKindAndWhatItMadeHard() {
        var saved: PainEntry? = null
        show { PainEntryScreen(null, now, { saved = it }, {}, {}) }
        compose.onNodeWithText("Bas du dos (lombaires)").performClick()
        compose.onNodeWithText("Genou gauche").performClick()
        // « same everywhere » first, then one row of 0 to 10 for each place: the lumbar at 6, the knee at 9
        compose.onNodeWithText("Même intensité partout").assertExists()
        compose.onAllNodesWithText("6")[1].performClick()
        compose.onAllNodesWithText("9")[2].performClick()
        compose.onNodeWithText("6/10 : modérée").assertExists()
        compose.onNodeWithText("9/10 : très forte").assertExists()
        compose.onNodeWithText("Comment c'est ? (facultatif)").performClick()
        compose.onNodeWithText("Brûlure").performClick()
        compose.onNodeWithText("Qu'est-ce que ça rend difficile ? (facultatif)").performClick()
        compose.onNodeWithText("Marcher").performClick()
        compose.onNodeWithText("Enregistrer").performClick()
        val n = saved!!
        assertEquals(setOf("p_lumbar", "p_knee_l"), n.zones.toSet())
        assertEquals(mapOf("p_lumbar" to 6, "p_knee_l" to 9), n.levels)
        assertEquals("the note is worth its strongest place", 9, n.intensity)
        assertEquals(listOf("burning"), n.kinds)
        assertEquals(listOf("walk"), n.impacts)
    }

    @Test
    fun everyPlaceNeedsItsIntensity_orTheSameForAll() {
        var saved: PainEntry? = null
        show { PainEntryScreen(null, now, { saved = it }, {}, {}) }
        compose.onNodeWithText("Cervicales, nuque").performClick()
        compose.onNodeWithText("Bas du dos (lombaires)").performClick()
        compose.onNodeWithText("Enregistrer").assertIsNotEnabled()
        compose.onAllNodesWithText("4")[1].performClick()
        // one place still has none
        compose.onNodeWithText("Enregistrer").assertIsNotEnabled()
        compose.onAllNodesWithText("7")[0].performClick() // the same for all
        compose.onNodeWithText("Enregistrer").assertIsEnabled().performClick()
        assertEquals(mapOf("p_cervical" to 7, "p_lumbar" to 7), saved!!.levels)
    }

    @Test
    fun aPlaceOffersItsFinerPlaces_andASearchFindsAnyPlace() {
        var saved: PainEntry? = null
        show { PainEntryScreen(null, now, { saved = it }, {}, {}) }
        compose.onNodeWithText("Pouce droit").assertDoesNotExist()
        compose.onNodeWithText("Main droite").performClick()
        compose.onNodeWithText("Préciser : Main droite").assertExists()
        compose.onNodeWithText("Pouce droit").performClick()
        // by name
        compose.onNodeWithText("Chercher un endroit (genou, pouce, lombaires…)").performTextInput("achille")
        compose.onNodeWithText("Tendon d'Achille gauche").assertExists()
        compose.onNodeWithText("Tendon d'Achille gauche").performClick()
        compose.onAllNodesWithText("5")[0].performClick()
        compose.onNodeWithText("Enregistrer").performClick()
        assertEquals(setOf("p_hand_r", "p_hand_r:thumb", "p_ankle_l:achilles"), saved!!.zones.toSet())
    }

    @Test
    fun anExistingNoteCanBeChangedOrDeleted() {
        val existing = PainEntry("x", now.minusHours(2), listOf("p_lumbar"), 5)
        var saved: PainEntry? = null
        var deleted = 0
        show { PainEntryScreen(existing, now, { saved = it }, { deleted++ }, {}) }
        compose.onNodeWithText("Modifier la note").assertExists()
        compose.onNodeWithText("9").performClick()
        compose.onNodeWithText("Enregistrer").performClick()
        assertEquals("x", saved!!.id)
        assertEquals(9, saved!!.intensity)
        compose.onNodeWithContentDescription("Supprimer").performClick()
        compose.onNodeWithText("Supprimer cette note ?").assertExists()
        compose.onNodeWithText("Supprimer").performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun theDiaryShowsTheFiguresTheListAndTheWayToTheReport() {
        var s = AppState()
        s = Pain.save(s, PainEntry("1", now.minusHours(2), listOf("p_cervical"), 8, emptyMap(), listOf("stabbing"), listOf("work")))
        s = Pain.save(s, PainEntry("2", now.minusDays(1), listOf("p_lumbar"), 6))
        var opened: String? = null
        var report = 0
        var new = 0
        show { PainPanel(s, now, { new++ }, { opened = it }, { report++ }) }
        compose.onNodeWithText("🩹  Noter une douleur").performClick()
        assertEquals(1, new)
        compose.onNodeWithText("2 notes sur 2 jours avec douleur", substring = true).assertExists()
        compose.onNodeWithText("Cervicales, nuque").assertExists()
        compose.onNodeWithText("Cervicales, nuque").performClick()
        assertEquals("1", opened)
        compose.onNodeWithText("Pour un dossier MDPH").assertExists()
        compose.onNodeWithText("📄  Préparer mon journal de douleur (PDF)").performClick()
        assertEquals(1, report)
        assertTrue(true)
    }

    @Test
    fun withoutNotes_itInvites() {
        show { PainPanel(AppState(), now, {}, {}, {}) }
        compose.onNodeWithText("Rien de noté sur cette période.").assertExists()
        compose.onNodeWithText("Mes dernières notes").assertDoesNotExist()
    }

    @Test
    fun theQuickPanelOffersIt() {
        var pain = 0
        show { QuickAddContent(AppState(), now, QuickAddActions(onPain = { pain++ }), onDone = {}) }
        compose.onNodeWithText("Une douleur").performClick()
        assertEquals(1, pain)
    }
}
