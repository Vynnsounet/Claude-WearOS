package com.medipote.app.ui.breathing

import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.medipote.app.domain.BreathGoal
import com.medipote.app.domain.BreathPhase
import com.medipote.app.domain.Breathing
import com.medipote.app.domain.Technique
import com.medipote.app.ui.support.SupportFrame

private enum class Stage { CHOOSE, READY, RUN, DONE }

/**
 * The breathing page: pick what you look for, then a circle that swells and empties at the rhythm of the chosen way of breathing.
 * [startWith] opens a technique at once ([autoStart]: the session begins, for the hard moments); the rest is one tap away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreatheScreen(
    vibrate: Boolean,
    startWith: String?,
    autoStart: Boolean,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    animate: Boolean = true,
) {
    val first = Breathing.technique(startWith)
    var techniqueId by rememberSaveable { mutableStateOf(first?.id) }
    var stage by rememberSaveable { mutableStateOf(if (first == null) Stage.CHOOSE else if (autoStart) Stage.RUN else Stage.READY) }
    val technique = Breathing.technique(techniqueId)
    var minutes by rememberSaveable { mutableStateOf(first?.defaultMinutes ?: 3) }

    when {
        stage == Stage.CHOOSE || technique == null -> Choose(onBack) { t -> techniqueId = t.id; minutes = t.defaultMinutes; stage = Stage.READY }
        stage == Stage.READY -> Ready(
            technique, minutes, onMinutes = { minutes = it },
            onStart = { stage = Stage.RUN }, onOther = { stage = Stage.CHOOSE }, onBack = onBack,
        )
        stage == Stage.RUN -> Run(technique, minutes, vibrate, animate, onStop = { stage = Stage.READY }, onDone = { stage = Stage.DONE })
        else -> Done(technique, onAgain = { stage = Stage.RUN }, onOther = { stage = Stage.CHOOSE }, onSupport = onSupport, onBack = onBack)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choose(onBack: () -> Unit, onPick: (Technique) -> Unit) {
    SupportFrame("Respirer", onBack) {
        Text(
            "Choisis ce que tu cherches. Un cercle te guide, à ton rythme.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BreathGoal.entries.forEach { goal ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(goal.emoji, style = MaterialTheme.typography.headlineSmall)
                    Column {
                        Text(goal.label, style = MaterialTheme.typography.titleMedium)
                        Text(goal.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Breathing.forGoal(goal).forEach { t ->
                    Card(
                        onClick = { onPick(t) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(t.title, style = MaterialTheme.typography.titleSmall)
                            Text(t.pattern.detail, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(t.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Text(Breathing.GENERAL_CAUTION, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ready(technique: Technique, minutes: Int, onMinutes: (Int) -> Unit, onStart: () -> Unit, onOther: () -> Unit, onBack: () -> Unit) {
    SupportFrame(technique.title, onBack) {
        Text("${technique.goal.emoji}  ${technique.goal.label}", style = MaterialTheme.typography.titleMedium)
        Text(technique.pattern.detail, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(technique.how, style = MaterialTheme.typography.bodyLarge)
        Text("Pose tes épaules, installe-toi confortablement.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Combien de temps ?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Breathing.MINUTES.forEach { m ->
                    FilterChip(selected = m == minutes, onClick = { onMinutes(m) }, label = { Text(if (m == 1) "1 minute" else "$m minutes") })
                }
            }
        }
        technique.caution?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Commencer") }
        TextButton(onClick = onOther, modifier = Modifier.fillMaxWidth()) { Text("Choisir une autre façon") }
    }
}

/** The session: the circle, the phase, the seconds, and a thin ring for the time left. */
@Composable
private fun Run(technique: Technique, minutes: Int, vibrate: Boolean, animate: Boolean, onStop: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val pattern = technique.pattern
    val total = Breathing.sessionMillis(minutes)
    var elapsed by remember { mutableLongStateOf(0L) }
    // With the system animations switched off, nothing swells: the words and the seconds carry the rhythm.
    val reduced = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }

    BackHandler(onBack = onStop)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(technique.id, minutes, animate) {
        elapsed = 0L
        if (!animate) return@LaunchedEffect
        var last = 0L
        while (elapsed < total) {
            androidx.compose.runtime.withFrameMillis { t ->
                if (last == 0L) last = t
                elapsed += t - last
                last = t
            }
        }
        if (vibrate) buzz(context, longArrayOf(0, 60, 140, 60))
        onDone()
    }
    val state = pattern.at(elapsed)
    // A soft tick at the start of each phase that moves.
    LaunchedEffect(state.phase) {
        if (!animate || !vibrate) return@LaunchedEffect
        when (state.phase) {
            BreathPhase.INHALE -> buzz(context, 40)
            BreathPhase.TOP_UP -> buzz(context, 25)
            BreathPhase.EXHALE -> buzz(context, 70)
            else -> Unit
        }
    }

    // For sleep: dark and dim, nothing bright to wake up.
    val dim = technique.goal == BreathGoal.SLEEP
    val background = if (dim) Color(0xFF0B1020) else MaterialTheme.colorScheme.background
    val ink = if (dim) Color(0xFFB9C4E8) else MaterialTheme.colorScheme.onBackground
    val orb = if (dim) Color(0xFF3C4A85) else MaterialTheme.colorScheme.primaryContainer
    val halo = if (dim) Color(0xFF5C70C8) else MaterialTheme.colorScheme.primary
    val fill = if (reduced) 0.8f else Breathing.fill(pattern, state)
    val left = ((total - elapsed).coerceAtLeast(0L) / 1000L).toInt()

    Box(Modifier.fillMaxSize().background(background).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Text(technique.title, style = MaterialTheme.typography.titleMedium, color = ink.copy(alpha = 0.8f))
            Box(Modifier.fillMaxWidth().height(340.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier.size(320.dp).semantics { contentDescription = "${state.phase.label}, encore ${state.secondsLeft} secondes" },
                ) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val max = size.minDimension / 2 * 0.8f
                    val r = max * fill
                    // Soft halos around the circle, then the circle itself.
                    drawCircle(halo.copy(alpha = 0.10f), r * 1.28f, center)
                    drawCircle(halo.copy(alpha = 0.18f), r * 1.12f, center)
                    drawCircle(orb, r, center)
                    // The ring of the whole session.
                    val ring = size.minDimension / 2 - 4.dp.toPx()
                    val stroke = Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(ink.copy(alpha = 0.12f), ring, center, style = Stroke(width = 4.dp.toPx()))
                    drawArc(
                        ink.copy(alpha = 0.55f), -90f, 360f * (elapsed.toFloat() / total).coerceIn(0f, 1f), false,
                        topLeft = Offset(center.x - ring, center.y - ring), size = Size(ring * 2, ring * 2), style = stroke,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.phase.label, style = MaterialTheme.typography.headlineMedium, color = ink)
                    Text("${state.secondsLeft}", style = MaterialTheme.typography.displaySmall, color = ink)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    technique.how, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center, maxLines = 3,
                )
                Text("%d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.titleMedium, color = ink.copy(alpha = 0.75f))
                OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Arrêter", color = ink) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Done(technique: Technique, onAgain: () -> Unit, onOther: () -> Unit, onSupport: () -> Unit, onBack: () -> Unit) {
    var feeling by rememberSaveable { mutableStateOf<Breathing.Feeling?>(null) }
    SupportFrame("C'est fini", onBack) {
        Text("Bravo, c'était doux 🌿", style = MaterialTheme.typography.headlineSmall)
        Text("Comment te sens-tu ?", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Breathing.Feeling.entries.forEach { f ->
                FilterChip(selected = feeling == f, onClick = { feeling = f }, label = { Text(f.label) })
            }
        }
        feeling?.let {
            Text(Breathing.afterWords(technique, it), style = MaterialTheme.typography.bodyLarge)
            if (it == Breathing.Feeling.NOT_YET) {
                TextButton(onClick = onSupport) { Text("Ça ne va pas : de l'aide") }
            }
        }
        FilledTonalButton(onClick = onAgain, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Recommencer") }
        OutlinedButton(onClick = onOther, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Une autre façon de respirer") }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Terminer") }
    }
}

private fun buzz(context: android.content.Context, millis: Long) {
    runCatching { context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(millis, 60)) }
}

private fun buzz(context: android.content.Context, pattern: LongArray) {
    runCatching { context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
}
