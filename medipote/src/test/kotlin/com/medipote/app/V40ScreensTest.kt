package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.medipote.app.ui.CardHub
import com.medipote.app.ui.HubCard
import com.medipote.app.ui.HubSection
import com.medipote.app.ui.HubTools
import com.medipote.app.ui.theme.MediPoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h1200dp-xhdpi")
class V40ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private var linked = 0
    private val remembered = mutableListOf<Pair<String, String?>>()

    private fun hub(initialOpen: String? = null, initialSection: String? = null, before: Map<String, String> = emptyMap()) = show {
        val cards = listOf(
            HubCard("suivi:sleep", "🌙", "Sommeil", "Nuit pas encore notée", sections = listOf(
                HubSection("suivi:sleep", "✍️", "Noter"), HubSection("stats:sleep", "📊", "Mes chiffres"), HubSection("link:help", "💡", "Aide") { linked++ },
            )),
            HubCard("suivi:journal", "📖", "Journal", "Pas encore noté"),
        )
        CardHub(
            "Suivi", cards, emptySet(), {}, {}, {}, initialOpen = initialOpen, initialSection = initialSection,
            tools = HubTools(remembered = before, onRemember = { hub, place -> remembered += hub to place }),
        ) { key -> Text("contenu de $key") }
    }

    @Test
    fun aSubjectShowsItsSections_andALinkChipLeavesInsteadOfSwitching() {
        hub()
        compose.onNodeWithText("Sommeil").performClick()
        compose.onNodeWithText("contenu de suivi:sleep").assertExists()
        compose.onNodeWithText("📊  Mes chiffres").performClick()
        compose.onNodeWithText("contenu de stats:sleep").assertExists()
        compose.onNodeWithText("💡  Aide").performClick()
        assertEquals(1, linked)
        // the content stays where it was
        compose.onNodeWithText("contenu de stats:sleep").assertExists()
    }

    @Test
    fun aCardWithoutSectionsHasNoChips() {
        hub()
        compose.onNodeWithText("Journal").performClick()
        compose.onNodeWithText("contenu de suivi:journal").assertExists()
        compose.onNodeWithText("📊  Mes chiffres").assertDoesNotExist()
    }

    @Test
    fun anOldShortcutOpensTheRightSectionAtOnce() {
        hub(initialOpen = "suivi:sleep", initialSection = "stats:sleep")
        compose.onNodeWithText("contenu de stats:sleep").assertExists()
    }

    @Test
    fun theTabReopensWhereThePersonWas() {
        hub(before = mapOf("Suivi" to "suivi:sleep|stats:sleep"))
        compose.onNodeWithText("contenu de stats:sleep").assertExists()
        // and it tells where it is, so the next visit finds it there
        assertEquals("Suivi" to "suivi:sleep|stats:sleep", remembered.last())
    }

    @Test
    fun goingBackToTheListForgetsThePlace() {
        hub(before = mapOf("Suivi" to "suivi:journal|"))
        compose.onNodeWithText("contenu de suivi:journal").assertExists()
        compose.onNodeWithContentDescription("Retour").performClick()
        compose.waitForIdle()
        assertEquals("Suivi" to null, remembered.last())
        compose.onNodeWithText("Sommeil").assertExists()
    }
}
