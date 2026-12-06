package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.medipote.app.data.AppState
import com.medipote.app.data.MdphFile
import com.medipote.app.data.MdphPro
import com.medipote.app.data.MdphStage
import com.medipote.app.domain.Mdph
import com.medipote.app.ui.mdph.MdphActions
import com.medipote.app.ui.mdph.MdphInfo
import com.medipote.app.ui.mdph.MdphLog
import com.medipote.app.ui.mdph.MdphProgress
import com.medipote.app.ui.mdph.MdphPros
import com.medipote.app.ui.mdph.MdphTasks
import com.medipote.app.ui.theme.MediPoteTheme
import java.time.LocalDate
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
class V50ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2027, 9, 14)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private fun state(requests: List<String> = listOf("rqth", "aah")) = Mdph.start(AppState(onboarded = true), today, requests)

    /** Applies what a screen asks to the file, as the app does. */
    private class Recorder(var file: MdphFile) {
        val actions = MdphActions(onChange = { f -> file = f(file) })
    }

    @Test
    fun beforeAFile_itInvitesAndStartsWithWhatIsAskedFor() {
        var started: List<String>? = null
        show { MdphProgress(AppState(), today, MdphActions(onStart = { started = it })) }
        compose.onNodeWithText("Suivre mon dossier MDPH").assertExists()
        compose.onNodeWithText("RQTH").performClick()
        compose.onNodeWithText("AAH").performClick()
        compose.onNodeWithText("Commencer mon suivi").performClick()
        assertEquals(listOf("rqth", "aah"), started)
    }

    @Test
    fun theProgressShowsTheStepsAndMovesToTheNext() {
        val r = Recorder(state().mdph!!)
        show { MdphProgress(state(), today, r.actions) }
        compose.onNodeWithText("Où j'en suis").assertExists()
        compose.onNodeWithText("▶️  📝 Je prépare mon dossier").assertExists()
        compose.onNodeWithText("📮  J'ai envoyé mon dossier").performClick()
        assertEquals(MdphStage.SENT, r.file.stage)
        assertEquals(today, r.file.sentOn)
        compose.onNodeWithText("À faire en premier").assertExists()
        compose.onNodeWithText("Ce que je demande").assertExists()
    }

    @Test
    fun aStageAfterSending_saysTheWait() {
        val sent = Mdph.setStage(state().mdph!!, MdphStage.SENT, today, today)
        show { MdphProgress(AppState(onboarded = true, mdph = sent), today.plusDays(10), MdphActions()) }
        compose.onNodeWithText("Réponse attendue en principe", substring = true).assertExists()
        compose.onNodeWithText("La MDPH a bien reçu mon dossier", substring = true).assertExists()
        compose.onNodeWithText("Revenir à l'étape d'avant", substring = true).assertExists()
    }

    @Test
    fun tasksAreTickedAndOwnOnesAdded() {
        val r = Recorder(state().mdph!!)
        show { MdphTasks(AppState(onboarded = true, mdph = r.file), today, r.actions) }
        compose.onAllNodesWithText("📝  Je prépare")[0].assertExists()
        compose.onAllNodesWithText("📎  Les papiers")[0].assertExists()
        compose.onNodeWithText("Remplir le formulaire de demande").assertExists()
        compose.onNodeWithText("Ajouter ma propre tâche").assertExists()
        compose.onNodeWithText("Ce que j'ai à faire").performTextInput("Appeler ma mutuelle")
        compose.onNodeWithText("Ajouter").performClick()
        assertTrue(r.file.tasks.any { it.text == "Appeler ma mutuelle" && it.key == null })
    }

    @Test
    fun theProfessionalsCanBeEditedAndPutAway() {
        val file = Mdph.savePro(state().mdph!!, MdphPro("p1", "gp", name = "Dr Martin", note = "certificat"))
        val r = Recorder(file)
        var deleted: String? = null
        show { MdphPros(AppState(onboarded = true, mdph = file), MdphActions(onChange = { f -> r.file = f(r.file) }, onDeleteAppointment = { deleted = it })) }
        compose.onNodeWithText("Dr Martin").assertExists()
        compose.onNodeWithText("Modifier").performClick()
        compose.onNodeWithText("Nom (facultatif)").performTextReplacement("Dr Martin Senior")
        compose.onNodeWithText("Enregistrer").performClick()
        assertEquals("Dr Martin Senior", r.file.pros.single().name)
        assertEquals(null, deleted)
    }

    @Test
    fun theDiaryKeepsWhatHappened() {
        val r = Recorder(state().mdph!!)
        show { MdphLog(AppState(onboarded = true, mdph = r.file), today, r.actions) }
        compose.onNodeWithText("Ce qui s'est passé").performTextInput("J'ai appelé la MDPH")
        compose.onNodeWithText("Ajouter à mon suivi").performClick()
        assertEquals(listOf("J'ai appelé la MDPH"), r.file.events.map { it.text })
        compose.onNodeWithText("Numéro de dossier (quand je l'ai)").assertExists()
    }

    @Test
    fun theInfoSaysWhoDecides() {
        show { MdphInfo(state(), MdphActions()) }
        compose.onNodeWithText("Comment ça se passe").assertExists()
        compose.onNodeWithText("C'est la MDPH qui décide", substring = true).assertExists()
    }
}
