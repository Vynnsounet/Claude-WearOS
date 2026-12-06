package com.medipote.app.ui.pain

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.medipote.app.domain.BodyView
import com.medipote.app.domain.PainGroup
import com.medipote.app.domain.PainPlaces
import com.medipote.app.domain.PainZone

/** Where each zone sits on a 100 × 220 drawing seen from the front; the back view mirrors the right and left ones. */
private fun frontRect(zone: PainZone, view: BodyView): Rect? = when (zone) {
    PainZone.HEAD -> if (view == BodyView.FRONT) Rect(38f, 2f, 62f, 13f) else Rect(38f, 2f, 62f, 26f)
    PainZone.FACE -> Rect(40f, 14f, 60f, 26f)
    PainZone.NECK_FRONT -> Rect(44f, 27f, 56f, 36f)
    PainZone.CERVICAL -> Rect(44f, 27f, 56f, 38f)
    PainZone.SHOULDER_R -> Rect(24f, 37f, 38f, 50f)
    PainZone.SHOULDER_L -> Rect(62f, 37f, 76f, 50f)
    PainZone.UPPER_ARM_R -> Rect(12f, 40f, 24f, 64f)
    PainZone.UPPER_ARM_L -> Rect(76f, 40f, 88f, 64f)
    PainZone.ELBOW_R -> Rect(12f, 65f, 24f, 73f)
    PainZone.ELBOW_L -> Rect(76f, 65f, 88f, 73f)
    PainZone.FOREARM_R -> Rect(12f, 74f, 24f, 94f)
    PainZone.FOREARM_L -> Rect(76f, 74f, 88f, 94f)
    PainZone.WRIST_R -> Rect(12f, 95f, 24f, 101f)
    PainZone.WRIST_L -> Rect(76f, 95f, 88f, 101f)
    PainZone.HAND_R -> Rect(12f, 102f, 24f, 116f)
    PainZone.HAND_L -> Rect(76f, 102f, 88f, 116f)
    PainZone.CHEST -> Rect(38f, 38f, 62f, 62f)
    PainZone.UPPER_ABDOMEN -> Rect(38f, 63f, 62f, 80f)
    PainZone.LOWER_ABDOMEN -> Rect(38f, 81f, 62f, 98f)
    PainZone.PELVIS_FRONT -> Rect(38f, 99f, 62f, 114f)
    PainZone.UPPER_BACK -> Rect(38f, 38f, 62f, 52f)
    PainZone.MID_BACK -> Rect(38f, 53f, 62f, 70f)
    PainZone.LUMBAR -> Rect(38f, 71f, 62f, 88f)
    PainZone.SACRUM -> Rect(42f, 89f, 58f, 100f)
    PainZone.GLUTE_R -> Rect(36f, 101f, 49f, 116f)
    PainZone.GLUTE_L -> Rect(51f, 101f, 64f, 116f)
    PainZone.HIP_R -> Rect(27f, 99f, 37f, 114f)
    PainZone.HIP_L -> Rect(63f, 99f, 73f, 114f)
    PainZone.THIGH_R -> Rect(36f, 117f, 49f, 150f)
    PainZone.THIGH_L -> Rect(51f, 117f, 64f, 150f)
    PainZone.KNEE_R -> Rect(36f, 151f, 49f, 162f)
    PainZone.KNEE_L -> Rect(51f, 151f, 64f, 162f)
    PainZone.CALF_R -> Rect(36f, 163f, 49f, 192f)
    PainZone.CALF_L -> Rect(51f, 163f, 64f, 192f)
    PainZone.ANKLE_R -> Rect(36f, 193f, 49f, 200f)
    PainZone.ANKLE_L -> Rect(51f, 193f, 64f, 200f)
    PainZone.FOOT_R -> Rect(34f, 201f, 49f, 216f)
    PainZone.FOOT_L -> Rect(51f, 201f, 66f, 216f)
    PainZone.WHOLE -> null
}

/**
 * Seen from the front, the person's right is on the viewer's left; from the back it is on the right, so « droite » is always the person's own side.
 * The zones that are right or left in the front drawing keep their place; in the back view they swap sides.
 */
internal fun painRect(zone: PainZone, view: BodyView): Rect? {
    val r = frontRect(zone, view) ?: return null
    val side = zone.id.endsWith("_r") || zone.id.endsWith("_l")
    return if (view == BodyView.BACK && side) Rect(100f - r.right, r.top, 100f - r.left, r.bottom) else r
}

/** The zone under a touch at ([x], [y]) in drawing units; the smallest one wins when shapes touch. */
internal fun painZoneAt(view: BodyView, x: Float, y: Float): PainZone? =
    PainZone.entries.filter { view in it.views }.mapNotNull { z -> painRect(z, view)?.let { z to it } }
        .filter { (_, r) -> x in r.left..r.right && y in r.top..r.bottom }
        .minByOrNull { (_, r) -> r.width * r.height }?.first

/**
 * The body to touch, front and back, with every place of the arms, the back and the legs: one tap puts the place in, a second one takes it out. The same
 * places are listed below, by region, as buttons: for small places, and for screen readers. A place that is chosen offers its finer places underneath
 * (the thumb under the hand, the lower lumbar under the back), and a search finds any place by its name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PainMap(selected: List<String>, onChange: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    var view by remember { mutableStateOf(BodyView.BACK) }
    var query by remember { mutableStateOf("") }
    val toggle = { id: String -> onChange(if (id in selected) selected - id else selected + id) }
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    val picked = MaterialTheme.colorScheme.primary
    val edge = MaterialTheme.colorScheme.outlineVariant
    // A zone of the figure is lit when it, or a finer place inside it, is chosen.
    val lit = remember(selected) { selected.mapNotNull { PainPlaces.zoneIdOf(it) }.toSet() }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(selected = view == BodyView.FRONT, onClick = { view = BodyView.FRONT }, label = { Text("De face") })
            FilterChip(selected = view == BodyView.BACK, onClick = { view = BodyView.BACK }, label = { Text("De dos") })
        }
        Canvas(
            Modifier.width(240.dp).height(528.dp)
                .semantics { contentDescription = "Schéma du corps, vue ${if (view == BodyView.FRONT) "de face" else "de dos"}. Touche l'endroit qui te fait mal, ou choisis-le dans la liste plus bas." }
                .pointerInput(view) {
                    detectTapGestures { p ->
                        val unit = size.width / 100f
                        painZoneAt(view, p.x / unit, p.y / unit)?.let { toggle(it.id) }
                    }
                },
        ) {
            val unit = size.width / 100f
            PainZone.entries.filter { view in it.views }.forEach { zone ->
                val r = painRect(zone, view) ?: return@forEach
                val tl = Offset(r.left * unit, r.top * unit)
                val sz = Size(r.width * unit, r.height * unit)
                val corner = CornerRadius(minOf(sz.width, sz.height) / 2.4f)
                drawRoundRect(if (zone.id in lit) picked else base, tl, sz, corner)
                drawRoundRect(edge, tl, sz, corner, style = Stroke(width = 1.5f))
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it.take(30) }, singleLine = true,
            label = { Text("Chercher un endroit (genou, pouce, lombaires…)") }, modifier = Modifier.fillMaxWidth(),
        )
        val found = remember(query) { PainPlaces.search(query).take(30) }
        if (query.isNotBlank()) {
            if (found.isEmpty()) Text("Aucun endroit ne correspond.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                found.forEach { p -> FilterChip(selected = p.id in selected, onClick = { toggle(p.id) }, label = { Text(p.label) }) }
            }
        }
        // Every place, by region: the sure way to reach a small place.
        PainGroup.entries.forEach { group ->
            val zones = PainZone.entries.filter { it.group == group }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${group.emoji}  ${group.label}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    zones.forEach { zone -> FilterChip(selected = zone.id in selected, onClick = { toggle(zone.id) }, label = { Text(zone.label) }) }
                }
                // The finer places of the zones chosen (or having a finer place chosen).
                zones.filter { it.id in lit }.forEach { zone ->
                    val children = PainPlaces.childrenOf(zone.id)
                    if (children.isNotEmpty()) {
                        Text("Préciser : ${zone.label}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            children.forEach { c -> FilterChip(selected = c.id in selected, onClick = { toggle(c.id) }, label = { Text(c.label) }) }
                        }
                    }
                }
            }
        }
    }
}
