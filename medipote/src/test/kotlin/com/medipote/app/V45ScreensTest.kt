package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.medipote.app.data.AppState
import com.medipote.app.data.CustomDrink
import com.medipote.app.data.Settings
import com.medipote.app.data.WaterSettings
import com.medipote.app.domain.Beverages
import com.medipote.app.ui.habits.BeveragesPanel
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
@Config(sdk = [35], qualifiers = "w400dp-h3600dp-xhdpi")
class V45ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2027, 4, 10)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private fun base() = AppState(onboarded = true, settings = Settings(water = WaterSettings(enabled = true)))

    @Test
    fun anEmptyDaySaysSo_andTheBankIsThere() {
        show { BeveragesPanel(base(), today, { _, _ -> }, {}, {}, {}, {}) }
        compose.onNodeWithText("Rien de noté pour l'instant", substring = true).assertExists()
        compose.onNodeWithText("🥤 Soda au cola").assertExists()
        compose.onNodeWithText("🥛 Lait demi-écrémé").assertExists()
        compose.onNodeWithText("🍺 Bière (5 %)").assertExists()
    }

    @Test
    fun aDrinkShowsWhatAServingHolds_beforeItIsAdded() {
        val added = mutableListOf<Pair<String, Int>>()
        show { BeveragesPanel(base(), today, { k, ml -> added += k to ml }, {}, {}, {}, {}) }
        compose.onNodeWithText("🥤 Soda au cola").performClick()
        compose.onNodeWithText("Pour 100 ml : 42 kcal", substring = true).assertExists()
        compose.onNodeWithText("330 ml : 138 kcal", substring = true).assertExists()
        compose.onNodeWithText("≈ 7 morceaux de sucre", substring = true).assertExists()
        compose.onNodeWithText("Ajouter 330 ml").performClick()
        assertEquals(listOf("cola" to 330), added)
    }

    @Test
    fun anotherQuantityCanBeTyped() {
        val added = mutableListOf<Pair<String, Int>>()
        show { BeveragesPanel(base(), today, { k, ml -> added += k to ml }, {}, {}, {}, {}) }
        compose.onNodeWithText("☕ Café allongé ou filtre (sans sucre)").performClick()
        compose.onNodeWithText("Autre quantité (ml)").performTextInput("180")
        compose.onNodeWithText("Ajouter 180 ml").performClick()
        assertEquals(listOf("coffee" to 180), added)
    }

    @Test
    fun theDayShowsWaterContainedAndSugar() {
        val s = Beverages.add(Beverages.add(base(), "cola", 330, today.atTime(12, 0)), "milkhalf", 250, today.atTime(9, 0))
        show { BeveragesPanel(s, today, { _, _ -> }, {}, {}, {}, {}) }
        compose.onNodeWithText("sucres libres", substring = true).assertExists()
        compose.onNodeWithText("35 g de sucres libres", substring = true).assertExists() // the milk's lactose is not counted
        compose.onNodeWithText("d'eau contenue", substring = true).assertExists()
        // the detail is folded; the reference is behind the (i)
        compose.onNodeWithText("Matières grasses").assertDoesNotExist()
        compose.onNodeWithText("Le détail").performClick()
        compose.onNodeWithText("Matières grasses").assertExists()
        compose.onNodeWithText("Sel").assertExists()
        compose.onNodeWithContentDescription("En savoir plus : Mes boissons").performClick()
        compose.onNodeWithText("Repère de l'OMS", substring = true).assertExists()
    }

    @Test
    fun theOwnDrinkIsFilledLikeALabel() {
        val saved = mutableListOf<CustomDrink>()
        show { BeveragesPanel(base(), today, { _, _ -> }, {}, { saved += it }, {}, {}) }
        compose.onNodeWithText("➕  Ma boisson (avec son étiquette)").performClick()
        compose.onNodeWithText("Nom").performTextInput("Mon latte")
        compose.onNodeWithText("Énergie (kcal)").performTextInput("55")
        compose.onNodeWithText("dont sucres (g)").performTextInput("6,5")
        compose.onNodeWithText("Sel (g)").performTextInput("0,1")
        compose.onNodeWithText("Enregistrer").performClick()
        val d = saved.single()
        assertEquals("Mon latte", d.name)
        assertEquals(55.0, d.kcal, 0.0)
        assertEquals(6.5, d.sugars, 0.0)
        assertEquals(0.1, d.salt, 0.0)
        assertEquals(0.0, d.fat, 0.0)
        assertTrue(d.id.startsWith("c:"))
    }

    @Test
    fun aDrinkOfTheirOwnIsInTheBank_andCanBePutAway() {
        val s = Beverages.saveCustom(base(), CustomDrink("c:1", "Ma boisson", sugars = 8.0, carbs = 8.0, kcal = 32.0))
        val archived = mutableListOf<String>()
        show { BeveragesPanel(s, today, { _, _ -> }, {}, {}, { archived += it }, {}) }
        compose.onNodeWithText("🥤 Ma boisson").performClick()
        compose.onNodeWithText("Ranger").performClick()
        assertEquals(listOf("c:1"), archived)
    }

    @Test
    fun theGoalCanCountOnlyWaterAndHerbalTea() {
        var pure: Boolean? = null
        show { BeveragesPanel(base(), today, { _, _ -> }, {}, {}, {}, { pure = it }) }
        compose.onNodeWithText("Ne compter que l'eau et les tisanes").assertExists()
        compose.onNodeWithContentDescription("En savoir plus : Ce qui compte pour l'objectif").performClick()
        compose.onNodeWithText("un soda de 33 cl compte pour environ 29 cl d'eau", substring = true).assertExists()
    }
}
