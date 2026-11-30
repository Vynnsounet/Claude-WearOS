package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.data.ConsumptionSettings
import com.medipote.app.data.Settings
import com.medipote.app.domain.Consumptions
import com.medipote.app.ui.habits.ConsumptionPanel
import com.medipote.app.ui.home.QuickAddActions
import com.medipote.app.ui.home.QuickAddContent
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
@Config(sdk = [35], qualifiers = "w400dp-h2400dp-xhdpi")
class V43ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2027, 1, 20)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private fun on(kinds: List<ConsumptionKind> = ConsumptionKind.entries) =
        AppState(onboarded = true, settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = kinds, since = today.minusDays(30))))

    @Test
    fun theCardsOfWhatIsFollowedCountUpAndDown_withoutAnyScore() {
        val sets = mutableListOf<Triple<ConsumptionKind, String, Int>>()
        show { ConsumptionPanel(on(listOf(ConsumptionKind.ALCOHOL, ConsumptionKind.TOBACCO)), today, { k, n, c -> sets += Triple(k, n, c) }, {}, {}) }
        compose.onNodeWithText("🍷  Alcool").assertExists()
        compose.onNodeWithText("🚬  Tabac, vape").assertExists()
        compose.onNodeWithText("🌿  Cannabis").assertDoesNotExist()
        compose.onNodeWithContentDescription("Un de plus : Alcool").performClick()
        assertEquals(Triple(ConsumptionKind.ALCOHOL, "", 1), sets.single())
        compose.onAllNodesWithText("7 jours : Rien noté · 7 jours sans").assertCountEquals(2)
        // no « points », no « série », no verdict anywhere
        listOf("point", "série", "bravo", "trop").forEach { compose.onNodeWithText(it, substring = true, ignoreCase = true).assertDoesNotExist() }
    }

    @Test
    fun theHelpNumbersStayHiddenUntilAsked() {
        var called: String? = null
        show { ConsumptionPanel(on(), today, { _, _, _ -> }, { called = it }, {}) }
        compose.onNodeWithText("Tabac Info Service").assertDoesNotExist()
        compose.onNodeWithText("💬  Besoin d'en parler ?").performClick()
        compose.onNodeWithText("Tabac Info Service").assertExists()
        compose.onNodeWithText("Alcool Info Service").assertExists()
        compose.onNodeWithText("Drogues Info Service").assertExists()
        compose.onNodeWithText("📞  39 89").performClick()
        assertEquals("3989", called)
    }

    @Test
    fun theNotesWithATreatmentComeWithTheirCaution() {
        val pill = com.medipote.app.data.Treatment(
            "p", name = "Pilule", doses = listOf(com.medipote.app.data.DoseTime(8 * 60)), startDate = today.minusDays(100),
            pill = com.medipote.app.data.PillPack(packStart = today.minusDays(10)),
        )
        show { ConsumptionPanel(on().copy(treatments = listOf(pill)), today, { _, _, _ -> }, {}, {}) }
        compose.onNodeWithText("À savoir avec tes traitements").assertExists()
        compose.onNodeWithText("🚬  Pilule").assertExists()
        // the review caution is behind the (i)
        compose.onNodeWithText("à faire relire par un pharmacien", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("En savoir plus : À savoir avec tes traitements").performClick()
        compose.onNodeWithText("à faire relire par un pharmacien", substring = true).assertExists()
    }

    @Test
    fun theQuickPanelOffersItOnlyWhenFollowed() {
        val added = mutableListOf<ConsumptionKind>()
        show { QuickAddContent(AppState(), today.atTime(20, 0), QuickAddActions(), onDone = {}) }
        compose.onNodeWithText("Une consommation").assertDoesNotExist()
    }

    @Test
    fun theQuickPanelNotesOneInTwoTaps() {
        val added = mutableListOf<ConsumptionKind>()
        show { QuickAddContent(on(), today.atTime(20, 0), QuickAddActions(onConsumption = { added += it }), onDone = {}) }
        compose.onNodeWithText("Une consommation").performClick()
        compose.onNodeWithText("+1 alcool").performClick()
        assertEquals(listOf(ConsumptionKind.ALCOHOL), added)
        assertTrue(Consumptions.enabled(on()))
    }
}
