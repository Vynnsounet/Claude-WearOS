package com.medipote.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.medipote.app.data.Settings
import com.medipote.app.ui.components.Fold
import com.medipote.app.ui.components.Folds
import com.medipote.app.ui.components.LocalFolds
import com.medipote.app.ui.settings.SettingsScreen
import com.medipote.app.ui.stats.StatCard
import com.medipote.app.ui.theme.MediPoteTheme
import com.medipote.app.ui.treatments.SwitchRow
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
@Config(sdk = [35], qualifiers = "w400dp-h1600dp-xhdpi")
class V41ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MediPoteTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    @Test
    fun aStatCardFoldsAndTheChoiceGoesToTheApp() {
        val toggled = mutableListOf<String>()
        var closed by mutableStateOf(emptySet<String>())
        show {
            CompositionLocalProvider(LocalFolds provides Folds(closed) { k -> toggled += k; closed = if (k in closed) closed - k else closed + k }) {
                StatCard("Durée de sommeil") { Text("contenu de la carte") }
            }
        }
        compose.onNodeWithText("contenu de la carte").assertExists()
        compose.onNodeWithText("Durée de sommeil").performClick()
        assertEquals(listOf("stat:Durée de sommeil"), toggled)
        compose.onNodeWithText("contenu de la carte").assertDoesNotExist()
        compose.onNodeWithText("Durée de sommeil").performClick()
        compose.onNodeWithText("contenu de la carte").assertExists()
    }

    @Test
    fun aCardThatWasFoldedStaysFoldedNextTime() {
        show { CompositionLocalProvider(LocalFolds provides Folds(setOf("stat:Eau")) {}) { StatCard("Eau") { Text("détail de l'eau") } } }
        compose.onNodeWithText("Eau").assertExists()
        compose.onNodeWithText("détail de l'eau").assertDoesNotExist()
    }

    @Test
    fun aLongSubtitleBecomesAnInfoButton() {
        show { StatCard("Siestes", subtitle = "Comptées à part : elles ne changent pas les chiffres de ta nuit") { Text("x") } }
        compose.onNodeWithText("Comptées à part", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("En savoir plus : Siestes").performClick()
        compose.onNodeWithText("Comptées à part", substring = true).assertExists()
    }

    @Test
    fun aSettingKeepsOneLine_theExplanationIsBehindTheInfo_aWarningStays() {
        show {
            SwitchRow("Rappels pour boire de l'eau", true, supporting = "Une notification régulière tant que l'objectif du jour n'est pas atteint") {}
            SwitchRow("Aussi les rappels de prises", false, supporting = "⚠️ Pendant la pause, tu ne seras pas prévenu·e des prises : à n'utiliser que si tu es sûr·e de toi.") {}
        }
        compose.onNodeWithText("Une notification régulière", substring = true).assertDoesNotExist()
        compose.onNodeWithText("⚠️ Pendant la pause", substring = true).assertExists()
        compose.onNodeWithContentDescription("En savoir plus : Rappels pour boire de l'eau").performClick()
        compose.onNodeWithText("Une notification régulière", substring = true).assertExists()
    }

    @Test
    fun aFoldComposable_defaultsOpenAndFolds() {
        show { Fold("k", "Ma section") { Text("dedans") } }
        compose.onNodeWithText("dedans").assertExists()
        compose.onNodeWithText("Ma section").performClick()
        compose.onNodeWithText("dedans").assertDoesNotExist()
    }

    @Test
    fun theSettingsSearchOpensTheRightGroup() {
        show {
            SettingsScreen(
                settings = Settings(), petName = "Pote", notificationsAllowed = true, exactAlarmsAllowed = true, dynamicColorAvailable = false,
                onBack = {}, onChange = {}, onRequestNotifications = {}, onRequestExactAlarms = {}, onRenamePet = {}, onOpenProfile = {}, onReset = {},
            )
        }
        compose.onNode(hasSetTextAction()).performTextInput("batterie")
        compose.onNodeWithText("Batterie et alarmes exactes").assertExists()
        compose.onNodeWithText("Batterie et alarmes exactes").performClick()
        // the group opens (its title now offers to fold it) and the search is cleared
        compose.onNodeWithContentDescription("Replier Rappels et notifications").assertExists()
        compose.onAllNodesWithText("Batterie et alarmes exactes").assertCountEquals(0)
    }

    @Test
    fun theSettingsSearchSaysWhenNothingMatches() {
        show {
            SettingsScreen(
                settings = Settings(), petName = "Pote", notificationsAllowed = true, exactAlarmsAllowed = true, dynamicColorAvailable = false,
                onBack = {}, onChange = {}, onRequestNotifications = {}, onRequestExactAlarms = {}, onRenamePet = {}, onOpenProfile = {}, onReset = {},
            )
        }
        compose.onNode(hasSetTextAction()).performTextInput("zzzzzz")
        compose.onNodeWithText("Aucun réglage ne correspond", substring = true).assertExists()
        assertTrue(true)
    }
}
