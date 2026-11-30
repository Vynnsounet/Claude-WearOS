package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.data.ConsumptionSettings
import com.medipote.app.data.Settings
import com.medipote.app.data.VapeSettings
import com.medipote.app.domain.Consumptions
import com.medipote.app.ui.habits.ConsumptionPanel
import com.medipote.app.ui.stats.SubjectStats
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
@Config(sdk = [35], qualifiers = "w400dp-h3200dp-xhdpi")
class V44ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2027, 3, 20)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private fun on(kinds: List<ConsumptionKind> = listOf(ConsumptionKind.TOBACCO, ConsumptionKind.VAPE)) =
        AppState(onboarded = true, settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = kinds, since = today.minusDays(30))))

    @Test
    fun theVapeHasItsOwnCard_withPuffsLiquidAndNicotine() {
        val puffs = mutableListOf<Pair<Int, Double>>()
        val state = Consumptions.addVape(on(), today, 50, 0.0)
        show { ConsumptionPanel(state, today, { _, _, _ -> }, {}, {}, onVape = { p, m -> puffs += p to m }) }
        compose.onNodeWithText("🚬  Cigarettes").assertExists()
        compose.onNodeWithText("💨  Vape").assertExists()
        compose.onNodeWithText("Aujourd'hui : ≈ 12 mg de nicotine, soit ≈ 6 à 12 cigarettes").assertExists()
        compose.onNodeWithText("+10").performClick()
        compose.onNodeWithContentDescription("Une bouffée de moins").performClick()
        compose.onNodeWithContentDescription("Un demi-millilitre de plus").performClick()
        assertEquals(listOf(10 to 0.0, -1 to 0.0, 0 to 0.5), puffs)
    }

    @Test
    fun theLiquidAndTheDeviceAreSetInTheCard() {
        var applied = VapeSettings()
        show { ConsumptionPanel(on(), today, { _, _, _ -> }, {}, {}, onVapeSettings = { f -> applied = f(applied) }) }
        compose.onNodeWithText("⚙️  Mon liquide : 12 mg/ml · 0,02 ml par bouffée").performClick()
        compose.onNodeWithText("20").performClick()
        assertEquals(20.0, applied.mgMl, 0.0)
        compose.onNodeWithText("0,03").performClick()
        assertEquals(0.03, applied.mlPerPuff, 0.0)
        compose.onNodeWithContentDescription("Un mg/ml de moins").performClick()
        assertEquals(19.0, applied.mgMl, 0.0)
    }

    @Test
    fun theEstimateIsSaidAsAnEstimate() {
        show { ConsumptionPanel(on(), today, { _, _, _ -> }, {}, {}) }
        compose.onNodeWithText("fourchette", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("En savoir plus : Nicotine de la vape").performClick()
        compose.onNodeWithText("une fourchette, pas une mesure", substring = true).assertExists()
    }

    @Test
    fun theFiguresPageComparesTheHabits() {
        val state = Consumptions.addVape(Consumptions.set(on(listOf(ConsumptionKind.ALCOHOL, ConsumptionKind.VAPE)), today, ConsumptionKind.ALCOHOL, "", 2), today, 40, 0.0)
        show { SubjectStats("habits", state, today.atTime(12, 0)) }
        compose.onNodeWithText("Mes consommations").assertExists()
        compose.onNodeWithText("Mes habitudes selon ma consommation").assertExists()
        compose.onNodeWithText("Semaine après semaine").assertExists()
        compose.onNodeWithText("Rien de net pour l'instant. Il faut quelques semaines", substring = true).assertExists()
    }
}
