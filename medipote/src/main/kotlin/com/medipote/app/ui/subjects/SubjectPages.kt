package com.medipote.app.ui.subjects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.domain.Water
import com.medipote.app.ui.home.WaterCard
import java.time.LocalDateTime

/** Water, drink by drink: the one place where it is detailed (home only shows the day's total). */
@Composable
fun WaterPanel(state: AppState, now: LocalDateTime, onAddDrink: (Int, Boolean) -> Unit, onRemoveDrink: (Int) -> Unit, onFollowMore: (() -> Unit)? = null) {
    val water = state.settings.water
    val entry = Water.normalized(state.entryFor(now.toLocalDate()), water)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WaterCard(Water.ml(entry, water), Water.goalMl(water), entry.drinks, water, onAddDrink, onRemoveDrink)
        // Discreet: following other habits (alcohol, tobacco…) is there for whoever wants it, hidden until turned on.
        onFollowMore?.let { TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("Suivre aussi d'autres habitudes ?") } }
    }
}

/** A row that opens another screen: the way the Esprit page leads to what already exists. */
@Composable
fun LinkRow(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** « Ressenti et soutien » of the Esprit page: what helps on a hard day, one tap away. */
@Composable
fun MindLinks(
    onFeel: () -> Unit,
    onRituals: () -> Unit,
    onMine: () -> Unit,
    onSupport: () -> Unit,
    mineSubtitle: String,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LinkRow("💭", "Ce que je ressens", "Anxiété, angoisse, moral bas : ce qui peut aider", onFeel)
        LinkRow("✨", "Rituels du matin et du soir", "Deux petits moments pour commencer et finir la journée", onRituals)
        LinkRow("🌿", "Ce qui m'accompagne", mineSubtitle, onMine)
        LinkRow("🤍", "Ça ne va pas", "Respirer, se poser, appeler quelqu'un : toujours là", onSupport)
    }
}

/** « Aide » of the Sommeil page: a short way to the night-help page. */
@Composable
fun SleepHelpLink(onOpen: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LinkRow("🌌", "Nuit difficile ?", "Ce qui aide quand le sommeil ne vient pas, et ta recette du soir", onOpen)
    }
}

/** When « Ce qui m'accompagne » is not set up yet: a gentle invitation instead of an empty page. */
@Composable
fun WellbeingInvite(onClick: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        androidx.compose.material3.Surface(
            onClick = onClick,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("💛  Pour les jours où ça pèse", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Ajoute ce que tu vis : tu auras le suivi de tes symptômes, des petites missions et des conseils adaptés à toi.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
