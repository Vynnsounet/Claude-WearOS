package com.medipote.app.ui.pet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.medipote.app.domain.PetMood
import com.medipote.app.domain.Stage
import com.medipote.app.domain.PetReaction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class BodyPalette(val base: Color, val belly: Color, val shade: Color, val galaxy: Boolean = false, val rainbow: Boolean = false, val gradient: Pair<Color, Color>? = null)

private fun palette(colorId: String?): BodyPalette = when (colorId) {
    "color_peach" -> BodyPalette(Color(0xFFFFB38A), Color(0xFFFFE3D1), Color(0xFFE07B4F))
    "color_sky" -> BodyPalette(Color(0xFF7CC4F2), Color(0xFFD3EEFF), Color(0xFF3D8FC9))
    "color_lavender" -> BodyPalette(Color(0xFFB79CF0), Color(0xFFE9DFFF), Color(0xFF7E5CC4))
    "color_lemon" -> BodyPalette(Color(0xFFF5D547), Color(0xFFFFF4B8), Color(0xFFC29E00))
    "color_coral" -> BodyPalette(Color(0xFFFF8A80), Color(0xFFFFD6D1), Color(0xFFD9534F))
    "color_galaxy" -> BodyPalette(Color(0xFF6A55D6), Color(0xFFC9B8FF), Color(0xFF3A2A8C), galaxy = true)
    "color_choco" -> BodyPalette(Color(0xFFB07A52), Color(0xFFEBD3BC), Color(0xFF6F4428))
    "color_pink" -> BodyPalette(Color(0xFFFF9EC7), Color(0xFFFFE2EF), Color(0xFFD9578F))
    "color_night" -> BodyPalette(Color(0xFF5865B8), Color(0xFFB4BCF0), Color(0xFF2F3878))
    "color_rainbow" -> BodyPalette(Color(0xFFFFB3B3), Color(0xFFFFFFFF), Color(0xFF9C7BD1), rainbow = true)
    "color_ocean" -> BodyPalette(Color(0xFF3FB8C9), Color(0xFFC7F0F5), Color(0xFF1C8798))
    "color_forest" -> BodyPalette(Color(0xFF4E9A63), Color(0xFFCDE8CF), Color(0xFF2B6B40))
    "color_grape" -> BodyPalette(Color(0xFF9A5BD0), Color(0xFFE6D2F6), Color(0xFF65339A))
    "color_cream" -> BodyPalette(Color(0xFFF1DDB8), Color(0xFFFFF6E3), Color(0xFFC9AE7D))
    "color_mango" -> BodyPalette(Color(0xFFFFA928), Color(0xFFFFE2A6), Color(0xFFD97A00))
    "color_ice" -> BodyPalette(Color(0xFFBDE7F5), Color(0xFFF1FBFF), Color(0xFF7DB8D1))
    "color_sunset" -> BodyPalette(Color(0xFFFF9A6B), Color(0xFFFFE6D0), Color(0xFFC25A8A), gradient = Color(0xFFFFB36B) to Color(0xFFE5619C))
    "color_cotton" -> BodyPalette(Color(0xFFF9B7D6), Color(0xFFFFFFFF), Color(0xFF8CB8E8), gradient = Color(0xFFFFC2DE) to Color(0xFF9CCBF4))
    "color_gold" -> BodyPalette(Color(0xFFF3C94B), Color(0xFFFFF1B8), Color(0xFFB98A00), gradient = Color(0xFFFFE27A) to Color(0xFFD9A21A))
    "color_aurora" -> BodyPalette(Color(0xFF58D6A8), Color(0xFFD7F7EA), Color(0xFF5B3FA5), gradient = Color(0xFF5CE0B0) to Color(0xFF9B6BE8))
    else -> BodyPalette(Color(0xFF5CC9A7), Color(0xFFB5ECD9), Color(0xFF2E9E83))
}

private val Ink = Color(0xFF1D2B28)

/** Hats that rise high or wide: the thought bubble of a hungry companion moves aside for them. */
internal val TALL_HATS = setOf("hat_witch", "hat_top", "hat_party", "hat_sombrero", "hat_viking", "hat_antlers", "hat_unicorn", "hat_chef", "hat_graduation")
private val Cheek = Color(0xFFF48FB1)
private val SickTint = Color(0xFFA7B59A)

/**
 * The companion, drawn with Canvas so every mood and accessory is resolution independent.
 *
 * @param feedSignal change this value to play the "swallows a pill" animation.
 */
@Composable
fun PetView(
    mood: PetMood,
    equipped: Map<String, String>,
    modifier: Modifier = Modifier,
    showBackground: Boolean = true,
    animate: Boolean = true,
    feedSignal: Int = 0,
    description: String = "",
    reaction: PetReaction = PetReaction.NONE,
    reactionSignal: Int = 0,
    look: Offset = Offset.Zero,
    stage: Stage = Stage.BUD,
    time: com.medipote.app.domain.TimeOfDay = com.medipote.app.domain.TimeOfDay.DAY,
    ambiance: com.medipote.app.domain.Ambiance? = null,
) {
    val transition = rememberInfiniteTransition(label = "pet")
    val breathe by if (animate) transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (mood == PetMood.SICK) 2600 else 1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    ) else remember { mutableFloat(0.5f) }
    val blink by if (animate) transition.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = 4200
            0f at 0
            0f at 3900
            1f at 4000
            0f at 4150
        }),
        label = "blink",
    ) else remember { mutableFloat(0f) }
    val loop by if (animate) transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "loop",
    ) else remember { mutableFloat(0.3f) }

    // The slow loop of falling leaves, snow and confetti.
    val fall by if (animate && ambiance != null) transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "fall",
    ) else remember { mutableFloat(0.3f) }

    val feed = remember { Animatable(1f) }
    LaunchedEffect(feedSignal) {
        if (feedSignal != 0) {
            feed.snapTo(0f)
            feed.animateTo(1f, tween(1600, easing = LinearEasing))
        }
    }

    val react = remember { Animatable(1f) }
    LaunchedEffect(reactionSignal) {
        if (reactionSignal != 0 && reaction != PetReaction.NONE) {
            react.snapTo(0f)
            react.animateTo(1f, tween(reaction.durationMs, easing = LinearEasing))
        }
    }

    Canvas(modifier.semantics { if (description.isNotEmpty()) contentDescription = description }) {
        if (showBackground) {
            drawBackground(equipped["BACKGROUND"], time)
            ambiance?.let { drawSeasonDecor(it, equipped["BACKGROUND"], time, fall) }
        }
        drawPet(mood, equipped, breathe, blink, loop, feed.value, reaction, react.value, look, stage)
    }
}

private fun mutableFloat(v: Float) = androidx.compose.runtime.mutableFloatStateOf(v)

// ─────────────────────────────── Backgrounds ───────────────────────────────

/** A background, lit for the time of day: the meadow has its own dawn, sunset and night; other scenes get tinted. */
internal fun DrawScope.drawBackground(id: String?, time: com.medipote.app.domain.TimeOfDay = com.medipote.app.domain.TimeOfDay.DAY) {
    if (id == "bg_meadow") {
        drawMeadow(time)
        return
    }
    if (id in EXTRA_SCENES) drawSceneExtra(id) else drawScene(id)
    // Scenes that are already night, space or underwater keep their own light.
    if (id in setOf("bg_night", "bg_space", "bg_city", "bg_ocean") || id in OWN_LIGHT_SCENES) return
    val w = size.width
    val h = size.height
    val outdoor = id in setOf("bg_beach", "bg_autumn", "bg_snow", "bg_rainbow", "bg_dawn", "bg_forest", "bg_desert", "bg_mountain", "bg_garden", "bg_clouds")
    when (time) {
        com.medipote.app.domain.TimeOfDay.DAY -> Unit
        com.medipote.app.domain.TimeOfDay.DAWN ->
            drawRect(Brush.verticalGradient(listOf(Color(0x33B39DDB), Color(0x29FFAB91), Color(0x00FFAB91))))
        com.medipote.app.domain.TimeOfDay.DUSK ->
            drawRect(Brush.verticalGradient(listOf(Color(0x40673AB7), Color(0x38FF7043), Color(0x1AFF7043))))
        com.medipote.app.domain.TimeOfDay.NIGHT -> {
            drawRect(Brush.verticalGradient(listOf(Color(0x990D1440), Color(0x730D1440))))
            if (outdoor) {
                STARS.forEach { (x, y) -> drawStar(Offset(w * x, h * y * 0.6f), w * 0.011f, Color(0xFFFFF3B0), 4, 0.35f) }
                // The moon takes the sun's place.
                val moon = Offset(w * 0.8f, h * 0.17f)
                drawCircle(Color(0xFF2A3264), w * 0.1f, moon)
                drawCircle(Color(0xFFFFF1C1), w * 0.075f, moon)
                drawCircle(Color(0xFF2A3264), w * 0.065f, moon + Offset(-w * 0.035f, -w * 0.02f))
            }
        }
    }
}

private val STARS = listOf(0.08f to 0.1f, 0.22f to 0.28f, 0.35f to 0.08f, 0.5f to 0.22f, 0.62f to 0.06f, 0.7f to 0.3f, 0.9f to 0.12f, 0.15f to 0.45f, 0.95f to 0.4f)

/** The default meadow, with a real sky for each moment of the day. */
private fun DrawScope.drawMeadow(time: com.medipote.app.domain.TimeOfDay) {
    val w = size.width
    val h = size.height
    data class Sky(val sky: List<Color>, val hillBack: Color, val hillFront: Color, val flowers: Float)
    val sky = when (time) {
        com.medipote.app.domain.TimeOfDay.DAWN -> Sky(listOf(Color(0xFF8F86D6), Color(0xFFF6B3C4), Color(0xFFFFDDA6)), Color(0xFF94C47E), Color(0xFF76B061), 0.9f)
        com.medipote.app.domain.TimeOfDay.DAY -> Sky(listOf(Color(0xFF9ED8F5), Color(0xFFDDF3FC)), Color(0xFF9CD67C), Color(0xFF7CC45E), 1f)
        com.medipote.app.domain.TimeOfDay.DUSK -> Sky(listOf(Color(0xFF5D4E9E), Color(0xFFEE8A6E), Color(0xFFFFC77D)), Color(0xFF86A866), Color(0xFF678F4F), 0.85f)
        com.medipote.app.domain.TimeOfDay.NIGHT -> Sky(listOf(Color(0xFF0F1A40), Color(0xFF2C3B74)), Color(0xFF345F4B), Color(0xFF284D3D), 0.45f)
    }
    drawRect(Brush.verticalGradient(sky.sky))
    when (time) {
        com.medipote.app.domain.TimeOfDay.DAY -> {
            drawCircle(Color(0xFFFFE07A), w * 0.08f, Offset(w * 0.82f, h * 0.17f))
            drawCloud(Offset(w * 0.22f, h * 0.18f), w * 0.07f)
        }
        com.medipote.app.domain.TimeOfDay.DAWN -> {
            // The sun rises behind the hills, on the left.
            val sun = Offset(w * 0.17f, h * 0.6f)
            drawCircle(Brush.radialGradient(listOf(Color(0x99FFF3B0), Color(0x00FFF3B0)), sun, w * 0.38f), w * 0.38f, sun)
            drawCircle(Color(0xFFFFD36E), w * 0.1f, sun)
            listOf(0.6f to 0.08f, 0.85f to 0.16f, 0.72f to 0.04f).forEach { (x, y) -> drawCircle(Color.White.copy(alpha = 0.6f), w * 0.005f, Offset(w * x, h * y)) }
            drawCloud(Offset(w * 0.72f, h * 0.25f), w * 0.06f)
        }
        com.medipote.app.domain.TimeOfDay.DUSK -> {
            // The sun sets on the right, big and orange.
            val sun = Offset(w * 0.83f, h * 0.6f)
            drawCircle(Brush.radialGradient(listOf(Color(0x99FFB74D), Color(0x00FFB74D)), sun, w * 0.42f), w * 0.42f, sun)
            drawCircle(Color(0xFFFF9E57), w * 0.11f, sun)
            drawCircle(Color.White.copy(alpha = 0.55f), w * 0.005f, Offset(w * 0.12f, h * 0.08f))
            drawCircle(Color.White.copy(alpha = 0.45f), w * 0.004f, Offset(w * 0.3f, h * 0.14f))
        }
        com.medipote.app.domain.TimeOfDay.NIGHT -> {
            STARS.forEach { (x, y) -> drawStar(Offset(w * x, h * y), w * 0.012f, Color(0xFFFFF3B0), 4, 0.35f) }
            val moon = Offset(w * 0.82f, h * 0.17f)
            drawCircle(Brush.radialGradient(listOf(Color(0x40FFF1C1), Color(0x00FFF1C1)), moon, w * 0.2f), w * 0.2f, moon)
            drawCircle(Color(0xFFFFF1C1), w * 0.075f, moon)
            drawCircle(sky.sky.first(), w * 0.065f, moon + Offset(-w * 0.035f, -w * 0.02f))
        }
    }
    drawOval(sky.hillBack, Offset(-w * 0.3f, h * 0.62f), Size(w * 1.0f, h * 0.6f))
    drawOval(sky.hillFront, Offset(w * 0.35f, h * 0.66f), Size(w * 1.0f, h * 0.6f))
    listOf(0.12f to 0.86f, 0.25f to 0.93f, 0.8f to 0.88f, 0.9f to 0.95f, 0.68f to 0.94f).forEach { (x, y) ->
        drawFlower(Offset(w * x, h * y), w * 0.018f)
    }
    if (sky.flowers < 1f) {
        // Dim the flowers with the light, following the hills' shape.
        val shade = Color(0xFF0D1440).copy(alpha = (1f - sky.flowers) * 0.35f)
        drawOval(shade, Offset(-w * 0.3f, h * 0.62f), Size(w * 1.0f, h * 0.6f))
        drawOval(shade, Offset(w * 0.35f, h * 0.66f), Size(w * 1.0f, h * 0.6f))
    }
    if (time == com.medipote.app.domain.TimeOfDay.NIGHT) {
        // Fireflies.
        listOf(0.18f to 0.72f, 0.4f to 0.8f, 0.86f to 0.74f).forEach { (x, y) ->
            drawCircle(Color(0x66FFF59D), w * 0.018f, Offset(w * x, h * y))
            drawCircle(Color(0xFFFFF59D), w * 0.007f, Offset(w * x, h * y))
        }
    }
}

private fun DrawScope.drawScene(id: String?) {
    val w = size.width
    val h = size.height
    when (id) {
        "bg_beach" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF7FD3F7), Color(0xFFCFF1FF))))
            drawCircle(Color(0xFFFFD54F), w * 0.09f, Offset(w * 0.8f, h * 0.18f))
            drawRect(Color(0xFF3FA9D6), Offset(0f, h * 0.55f), Size(w, h * 0.17f))
            for (i in 0..6) {
                drawArc(Color.White.copy(alpha = 0.6f), 200f, 140f, false,
                    Offset(w * (i / 6f) - w * 0.05f, h * 0.58f), Size(w * 0.1f, h * 0.04f), style = Stroke(w * 0.006f))
            }
            drawRect(Color(0xFFF6DFA4), Offset(0f, h * 0.72f), Size(w, h * 0.28f))
            drawCircle(Color(0xFFE9C77E), w * 0.012f, Offset(w * 0.15f, h * 0.86f))
            drawCircle(Color(0xFFE9C77E), w * 0.01f, Offset(w * 0.85f, h * 0.92f))
            // starfish
            drawStar(Offset(w * 0.86f, h * 0.82f), w * 0.035f, Color(0xFFFF8A65), points = 5, inner = 0.45f)
        }
        "bg_night" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF14204A), Color(0xFF34407A))))
            listOf(0.1f to 0.1f, 0.3f to 0.22f, 0.55f to 0.08f, 0.9f to 0.3f, 0.15f to 0.4f, 0.7f to 0.4f, 0.45f to 0.3f)
                .forEach { (x, y) -> drawStar(Offset(w * x, h * y), w * 0.014f, Color(0xFFFFF3B0), 4, 0.35f) }
            drawCircle(Color(0xFFFFF1C1), w * 0.08f, Offset(w * 0.8f, h * 0.15f))
            drawCircle(Color(0xFF1C2858), w * 0.07f, Offset(w * 0.765f, h * 0.13f))
            drawOval(Color(0xFF263463), Offset(-w * 0.2f, h * 0.74f), Size(w * 1.4f, h * 0.5f))
        }
        "bg_clinic" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFEAF6F6), Color(0xFFD7EEEE))))
            drawRect(Color(0xFFBFDCDC), Offset(0f, h * 0.55f), Size(w, h * 0.04f))
            val cross = Offset(w * 0.17f, h * 0.22f)
            drawRoundRect(Color.White, cross - Offset(w * 0.08f, w * 0.08f), Size(w * 0.16f, w * 0.16f), CornerRadius(w * 0.02f))
            drawRect(Color(0xFF2E9E83), cross - Offset(w * 0.055f, w * 0.018f), Size(w * 0.11f, w * 0.036f))
            drawRect(Color(0xFF2E9E83), cross - Offset(w * 0.018f, w * 0.055f), Size(w * 0.036f, w * 0.11f))
            val chart = Rect(Offset(w * 0.74f, h * 0.12f), Size(w * 0.16f, h * 0.26f))
            drawRoundRect(Color.White, chart.topLeft, chart.size, CornerRadius(w * 0.01f))
            for (i in 0..4) drawLine(Color(0xFF9FB8B8), Offset(chart.left + w * 0.02f, chart.top + h * (0.05f + i * 0.045f)), Offset(chart.right - w * 0.02f - (i % 2) * w * 0.04f, chart.top + h * (0.05f + i * 0.045f)), w * 0.006f)
            drawRect(Color(0xFFCFE3E3), Offset(0f, h * 0.78f), Size(w, h * 0.22f))
            for (i in 0..8) drawLine(Color(0xFFB7D1D1), Offset(w * i / 8f, h * 0.78f), Offset(w * i / 8f, h), w * 0.004f)
        }
        "bg_autumn" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFD7A8), Color(0xFFFFEFD9))))
            listOf(0.12f to Color(0xFFE65100), 0.3f to Color(0xFFFFA000), 0.72f to Color(0xFFD84315), 0.9f to Color(0xFFF9A825)).forEach { (x, col) ->
                drawRect(Color(0xFF795548), Offset(w * x - w * 0.012f, h * 0.38f), Size(w * 0.024f, h * 0.42f))
                drawCircle(col, w * 0.1f, Offset(w * x, h * 0.32f))
                drawCircle(col.copy(alpha = 0.85f), w * 0.075f, Offset(w * x - w * 0.06f, h * 0.38f))
            }
            drawRect(Color(0xFFC98B4E), Offset(0f, h * 0.78f), Size(w, h * 0.22f))
            listOf(0.2f to 0.5f, 0.55f to 0.25f, 0.62f to 0.6f, 0.4f to 0.88f, 0.85f to 0.9f).forEach { (x, y) ->
                drawOval(Color(0xFFE65100), Offset(w * x, h * y), Size(w * 0.03f, w * 0.018f))
            }
        }
        "bg_snow" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFB9CDE0), Color(0xFFE7EFF7))))
            listOf(0.1f, 0.85f).forEach { x ->
                val tree = Path().apply {
                    moveTo(w * x, h * 0.25f); lineTo(w * x + w * 0.09f, h * 0.7f); lineTo(w * x - w * 0.09f, h * 0.7f); close()
                }
                drawPath(tree, Color(0xFF2E7D5B))
                drawPath(Path().apply { moveTo(w * x, h * 0.25f); lineTo(w * x + w * 0.04f, h * 0.42f); lineTo(w * x - w * 0.04f, h * 0.42f); close() }, Color.White)
            }
            drawOval(Color.White, Offset(-w * 0.2f, h * 0.7f), Size(w * 1.4f, h * 0.6f))
            for (i in 0 until 24) {
                val x = ((i * 41) % 100) / 100f
                val y = ((i * 23) % 70) / 100f
                drawCircle(Color.White.copy(alpha = 0.9f), w * 0.007f, Offset(w * x, h * y))
            }
        }
        "bg_rainbow" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFDDF1FF), Color(0xFFFDF3FF))))
            val colors = listOf(Color(0xFFFF8A80), Color(0xFFFFCC80), Color(0xFFFFF59D), Color(0xFFA5D6A7), Color(0xFF90CAF9), Color(0xFFCE93D8))
            colors.forEachIndexed { i, c ->
                val r = w * (0.55f - i * 0.04f)
                drawArc(c, 180f, 180f, false, Offset(w / 2 - r, h * 0.78f - r), Size(r * 2, r * 2), style = Stroke(w * 0.04f))
            }
            drawCloud(Offset(w * 0.1f, h * 0.72f), w * 0.07f)
            drawCloud(Offset(w * 0.9f, h * 0.72f), w * 0.07f)
            drawRect(Color(0xFFB9E4A8), Offset(0f, h * 0.8f), Size(w, h * 0.2f))
        }
        "bg_city" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1A1F3D), Color(0xFF3B3266))))
            drawCircle(Color(0xFFFFF3C4), w * 0.05f, Offset(w * 0.85f, h * 0.14f))
            val buildings = listOf(0.0f to 0.45f, 0.12f to 0.3f, 0.22f to 0.5f, 0.66f to 0.38f, 0.78f to 0.55f, 0.9f to 0.35f)
            buildings.forEachIndexed { i, (x, top) ->
                val bwid = w * 0.12f
                drawRect(if (i % 2 == 0) Color(0xFF2A2F55) else Color(0xFF353A66), Offset(w * x, h * top), Size(bwid, h * (1 - top)))
                for (r in 0 until 6) for (c in 0..1) {
                    if ((i + r + c) % 3 != 0) drawRect(Color(0xFFFFE082).copy(alpha = 0.85f), Offset(w * x + bwid * (0.2f + c * 0.42f), h * (top + 0.05f + r * 0.07f)), Size(bwid * 0.2f, h * 0.03f))
                }
            }
            drawRect(Color(0xFF22264A), Offset(0f, h * 0.82f), Size(w, h * 0.18f))
        }
        "bg_ocean" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF4FC3F7), Color(0xFF0277BD))))
            for (i in 0..4) {
                val x = w * (0.08f + i * 0.22f)
                drawPath(Path().apply {
                    moveTo(x, h)
                    quadraticTo(x - w * 0.04f, h * 0.8f, x + w * 0.01f, h * 0.65f)
                    quadraticTo(x + w * 0.05f, h * 0.8f, x + w * 0.02f, h)
                    close()
                }, if (i % 2 == 0) Color(0xFF2E7D32) else Color(0xFF43A047))
            }
            drawRect(Color(0xFFF2D59B), Offset(0f, h * 0.86f), Size(w, h * 0.14f))
            listOf(0.15f to 0.3f, 0.2f to 0.2f, 0.82f to 0.4f, 0.86f to 0.28f, 0.6f to 0.15f).forEach { (x, y) ->
                drawCircle(Color.White.copy(alpha = 0.55f), w * 0.015f, Offset(w * x, h * y), style = Stroke(w * 0.004f))
            }
            val fish = Offset(w * 0.8f, h * 0.6f)
            drawOval(Color(0xFFFF8A65), fish - Offset(w * 0.04f, w * 0.022f), Size(w * 0.08f, w * 0.044f))
            drawPath(Path().apply { moveTo(fish.x + w * 0.035f, fish.y); lineTo(fish.x + w * 0.07f, fish.y - w * 0.025f); lineTo(fish.x + w * 0.07f, fish.y + w * 0.025f); close() }, Color(0xFFFF7043))
        }
        "bg_dawn" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF6A5ACD), Color(0xFFF48FB1), Color(0xFFFFCC80))))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0x00FFF59D)), Offset(w * 0.5f, h * 0.68f), w * 0.45f), w * 0.45f, Offset(w * 0.5f, h * 0.68f))
            drawCircle(Color(0xFFFFE082), w * 0.12f, Offset(w * 0.5f, h * 0.7f))
            listOf(0.12f to 0.12f, 0.3f to 0.07f, 0.72f to 0.1f, 0.88f to 0.2f).forEach { (x, y) ->
                drawCircle(Color.White.copy(alpha = 0.7f), w * 0.005f, Offset(w * x, h * y))
            }
            drawOval(Color(0xFF8E6BBF), Offset(-w * 0.3f, h * 0.72f), Size(w * 1.0f, h * 0.5f))
            drawOval(Color(0xFF7B5BA8), Offset(w * 0.3f, h * 0.76f), Size(w * 1.0f, h * 0.5f))
        }
        "bg_space" -> {
            drawRect(Brush.radialGradient(listOf(Color(0xFF3A1D6E), Color(0xFF0D0726)), Offset(w * 0.5f, h * 0.4f), w))
            for (i in 0 until 26) {
                val x = ((i * 37) % 100) / 100f
                val y = ((i * 61) % 100) / 100f
                drawCircle(Color.White.copy(alpha = 0.4f + (i % 3) * 0.2f), w * (0.003f + (i % 3) * 0.002f), Offset(w * x, h * y))
            }
            val planet = Offset(w * 0.18f, h * 0.2f)
            drawCircle(Brush.linearGradient(listOf(Color(0xFFFFB86B), Color(0xFFE0603E)), planet - Offset(w * 0.07f, w * 0.07f), planet + Offset(w * 0.07f, w * 0.07f)), w * 0.07f, planet)
            rotate(-20f, planet) {
                drawOval(Color(0xFFFFE0B2), planet - Offset(w * 0.12f, w * 0.025f), Size(w * 0.24f, w * 0.05f), style = Stroke(w * 0.008f))
            }
            drawOval(Color(0xFF5E5A7A), Offset(-w * 0.2f, h * 0.78f), Size(w * 1.4f, h * 0.5f))
            drawCircle(Color(0xFF4A4766), w * 0.03f, Offset(w * 0.2f, h * 0.88f))
            drawCircle(Color(0xFF4A4766), w * 0.02f, Offset(w * 0.78f, h * 0.9f))
        }
        else -> { // bg_room
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF6EA), Color(0xFFFCE6CF))))
            // window
            val win = Rect(Offset(w * 0.08f, h * 0.1f), Size(w * 0.26f, h * 0.28f))
            drawRoundRect(Color(0xFFBFE6FA), win.topLeft, win.size, CornerRadius(w * 0.02f))
            drawCloud(Offset(win.center.x - w * 0.02f, win.center.y), w * 0.035f)
            drawRoundRect(Color(0xFFE3B98C), win.topLeft, win.size, CornerRadius(w * 0.02f), style = Stroke(w * 0.012f))
            drawLine(Color(0xFFE3B98C), Offset(win.center.x, win.top), Offset(win.center.x, win.bottom), w * 0.008f)
            drawLine(Color(0xFFE3B98C), Offset(win.left, win.center.y), Offset(win.right, win.center.y), w * 0.008f)
            // frame with a heart
            val frame = Rect(Offset(w * 0.74f, h * 0.14f), Size(w * 0.16f, h * 0.14f))
            drawRoundRect(Color(0xFFFFFFFF), frame.topLeft, frame.size, CornerRadius(w * 0.01f))
            drawRoundRect(Color(0xFFB98A5E), frame.topLeft, frame.size, CornerRadius(w * 0.01f), style = Stroke(w * 0.01f))
            drawHeart(frame.center, w * 0.03f, Color(0xFFFF8A80))
            // floor
            drawRect(Color(0xFFE8C59C), Offset(0f, h * 0.78f), Size(w, h * 0.22f))
            drawLine(Color(0xFFD9B184), Offset(0f, h * 0.78f), Offset(w, h * 0.78f), w * 0.008f)
            drawOval(Color(0xFFF7A7A0).copy(alpha = 0.55f), Offset(w * 0.2f, h * 0.84f), Size(w * 0.6f, h * 0.1f))
            // plant
            val pot = Offset(w * 0.86f, h * 0.74f)
            drawRoundRect(Color(0xFFD87C55), pot - Offset(w * 0.045f, 0f), Size(w * 0.09f, h * 0.08f), CornerRadius(w * 0.01f))
            drawOval(Color(0xFF66BB6A), pot + Offset(-w * 0.07f, -h * 0.09f), Size(w * 0.07f, h * 0.1f))
            drawOval(Color(0xFF4CAF50), pot + Offset(0f, -h * 0.11f), Size(w * 0.07f, h * 0.12f))
        }
    }
}

private fun DrawScope.drawCloud(c: Offset, r: Float) {
    val white = Color.White.copy(alpha = 0.9f)
    drawCircle(white, r, c)
    drawCircle(white, r * 0.8f, c + Offset(r * 0.9f, r * 0.2f))
    drawCircle(white, r * 0.7f, c + Offset(-r * 0.9f, r * 0.25f))
}

private fun DrawScope.drawFlower(c: Offset, r: Float) {
    for (i in 0 until 5) {
        val a = i * 2 * PI / 5
        drawCircle(Color.White, r, c + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat()))
    }
    drawCircle(Color(0xFFFFC107), r * 0.7f, c)
}

internal fun DrawScope.drawStar(c: Offset, r: Float, color: Color, points: Int, inner: Float) {
    val path = Path()
    for (i in 0 until points * 2) {
        val rr = if (i % 2 == 0) r else r * inner
        val a = -PI / 2 + i * PI / points
        val p = c + Offset((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, color)
}

internal fun DrawScope.drawHeart(c: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(c.x, c.y + r)
        cubicTo(c.x - r * 1.6f, c.y - r * 0.1f, c.x - r * 0.9f, c.y - r * 1.4f, c.x, c.y - r * 0.5f)
        cubicTo(c.x + r * 0.9f, c.y - r * 1.4f, c.x + r * 1.6f, c.y - r * 0.1f, c.x, c.y + r)
        close()
    }
    drawPath(path, color)
}

// ─────────────────────────────── The pet ───────────────────────────────

/** The companion; smaller while young (see [Stage]), standing on the same spot whatever its size. */
internal fun DrawScope.drawPet(
    mood: PetMood,
    equipped: Map<String, String>,
    breathe: Float,
    blink: Float,
    loop: Float,
    feed: Float,
    reaction: PetReaction = PetReaction.NONE,
    rp: Float = 1f,
    look: Offset = Offset.Zero,
    stage: Stage = Stage.BUD,
) {
    val k = when (stage) {
        Stage.SEED -> 0.8f
        Stage.SPROUT -> 0.9f
        else -> 1f
    }
    val s = min(size.width, size.height)
    val ground = Offset(size.width / 2, size.height * 0.6f + s * 0.25f)
    if (stage == Stage.BLOOM) drawSparkles(ground.x, size.height * 0.6f, s, loop)
    scale(k, k, ground) { drawPetBody(mood, equipped, breathe, blink, loop, feed, reaction, rp, look, stage) }
}

private fun DrawScope.drawSparkles(cx: Float, cy: Float, s: Float, loop: Float) {
    val gold = Color(0xFFFFD54F)
    listOf(Triple(-0.36f, -0.22f, 0f), Triple(0.38f, -0.3f, 0.33f), Triple(-0.3f, 0.12f, 0.66f), Triple(0.33f, 0.08f, 0.5f)).forEach { (dx, dy, phase) ->
        val a = 0.35f + 0.65f * ((sin((loop + phase) * 2 * PI).toFloat() + 1) / 2)
        drawStar(Offset(cx + dx * s, cy + dy * s), s * 0.03f, gold.copy(alpha = a), 4, 0.35f)
    }
}

private fun DrawScope.drawPetBody(
    mood: PetMood,
    equipped: Map<String, String>,
    breathe: Float,
    blink: Float,
    loop: Float,
    feed: Float,
    reaction: PetReaction,
    rp: Float,
    look: Offset,
    stage: Stage,
) {
    val s = min(size.width, size.height)
    val cx = size.width / 2
    val feeding = feed < 1f
    val r = if (rp < 1f && !feeding) reaction else PetReaction.NONE
    val wave = sin(rp * PI).toFloat()
    // Hop when fed, gentle breathing otherwise; sick pets sway slowly.
    var hop = if (feeding && feed > 0.35f) sin(((feed - 0.35f) / 0.65f) * PI * 2).toFloat().coerceAtLeast(0f) * s * 0.06f else 0f
    if (r == PetReaction.JUMP) hop = wave * s * 0.11f
    val bob = (breathe - 0.5f) * s * (if (mood == PetMood.SICK || mood == PetMood.SLEEPING) 0.006f else 0.015f)
    val squash = (breathe - 0.5f) * 0.03f + when (r) {
        PetReaction.HUG -> wave * 0.12f
        PetReaction.PETTED -> kotlin.math.abs(sin(rp * PI * 3)).toFloat() * 0.05f
        PetReaction.JUMP -> -wave * 0.05f
        else -> 0f
    }
    val bw = s * 0.56f * (1 + squash)
    val bh = s * 0.5f * (1 - squash)
    val cy = size.height * 0.6f + bob - hop + (s * 0.5f - bh) / 2
    val sway = when (r) {
        PetReaction.GIGGLE -> sin(rp * PI * 10).toFloat() * 7f * (1 - rp)
        PetReaction.DIZZY -> sin(rp * PI * 6).toFloat() * 9f * (1 - rp * 0.5f)
        PetReaction.SNEEZE -> when {
            rp < 0.45f -> -9f * (rp / 0.45f)
            rp < 0.6f -> -9f + 21f * ((rp - 0.45f) / 0.15f)
            else -> 12f * (1 - (rp - 0.6f) / 0.4f)
        }
        else -> if (mood == PetMood.SICK) sin(loop * 2 * PI).toFloat() * 3f else 0f
    }

    if (equipped["EFFECT"] == "fx_aura") {
        val glow = 0.85f + 0.15f * sin(loop * 2 * PI).toFloat()
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFE082).copy(alpha = 0.75f), Color(0xFFFFE082).copy(alpha = 0f)), Offset(cx, cy), s * 0.48f * glow),
            s * 0.48f * glow, Offset(cx, cy),
        )
    }

    // Shadow on the ground
    drawOval(
        Color.Black.copy(alpha = 0.12f),
        Offset(cx - bw * 0.42f, size.height * 0.6f + bh * 0.47f),
        Size(bw * 0.84f, bh * 0.12f),
    )

    rotate(sway, Offset(cx, cy + bh / 2)) {
        val pal = palette(equipped["COLOR"])
        val tint = when (mood) {
            PetMood.SICK -> 0.55f
            PetMood.UNWELL -> 0.3f
            else -> 0f
        }
        val base = lerp(pal.base, SickTint, tint)
        val belly = lerp(pal.belly, Color(0xFFDDE3D3), tint)
        val shade = lerp(pal.shade, Color(0xFF7D8B72), tint)

        val top = cy - bh / 2
        val bottom = cy + bh / 2
        val hw = bw / 2

        val geo = PetGeo(cx, cy, bw, bh, s)
        equipped["BACK"]?.let { drawBackItem(it, geo, loop, front = false) }
        if (equipped["NECK"] == "neck_cape") drawCapeBack(cx, cy, bw, bh, loop)

        // Feet
        drawOval(shade, Offset(cx - bw * 0.3f, bottom - bh * 0.1f), Size(bw * 0.2f, bh * 0.14f))
        drawOval(shade, Offset(cx + bw * 0.1f, bottom - bh * 0.1f), Size(bw * 0.2f, bh * 0.14f))
        // Arms (raised when fed)
        val armLift = if (feeding || r == PetReaction.JUMP || r == PetReaction.HUG || r == PetReaction.GIGGLE) bh * 0.15f * (if (feeding) 1f else wave) else 0f
        drawOval(shade, Offset(cx - hw - bw * 0.06f, cy + bh * 0.02f - armLift), Size(bw * 0.16f, bh * 0.24f))
        drawOval(shade, Offset(cx + hw - bw * 0.1f, cy + bh * 0.02f - armLift), Size(bw * 0.16f, bh * 0.24f))

        val body = Path().apply {
            moveTo(cx, top)
            cubicTo(cx + hw * 0.6f, top, cx + hw, cy - bh * 0.25f, cx + hw, cy + bh * 0.08f)
            cubicTo(cx + hw, cy + bh * 0.38f, cx + hw * 0.7f, bottom, cx, bottom)
            cubicTo(cx - hw * 0.7f, bottom, cx - hw, cy + bh * 0.38f, cx - hw, cy + bh * 0.08f)
            cubicTo(cx - hw, cy - bh * 0.25f, cx - hw * 0.6f, top, cx, top)
            close()
        }
        if (pal.galaxy && tint == 0f) {
            drawPath(body, Brush.linearGradient(listOf(Color(0xFF4B3BB8), Color(0xFFB04BD0)), Offset(cx - hw, top), Offset(cx + hw, bottom)))
            listOf(-0.25f to -0.2f, 0.3f to -0.05f, -0.35f to 0.2f, 0.2f to 0.3f, 0.05f to -0.32f).forEach { (x, y) ->
                drawStar(Offset(cx + bw * x, cy + bh * y), s * 0.012f, Color.White.copy(alpha = 0.85f), 4, 0.4f)
            }
        } else if (pal.rainbow && tint == 0f) {
            drawPath(
                body,
                Brush.linearGradient(
                    listOf(Color(0xFFFF8A80), Color(0xFFFFD180), Color(0xFFFFF59D), Color(0xFFA5D6A7), Color(0xFF81D4FA), Color(0xFFB39DDB)),
                    Offset(cx - hw, top), Offset(cx + hw, bottom),
                ),
            )
        } else if (pal.gradient != null && tint == 0f) {
            drawPath(body, Brush.verticalGradient(listOf(lerp(pal.gradient.first, Color.White, 0.12f), pal.gradient.second), top, bottom))
        } else {
            drawPath(body, Brush.verticalGradient(listOf(lerp(base, Color.White, 0.18f), base), top, bottom))
        }
        equipped["PATTERN"]?.let { drawPatternItem(it, geo, body, shade) }
        drawPath(body, shade.copy(alpha = 0.55f), style = Stroke(s * 0.008f))
        // Belly
        drawOval(belly.copy(alpha = if (pal.galaxy || pal.rainbow) 0.4f else 0.9f), Offset(cx - bw * 0.27f, cy + bh * 0.02f), Size(bw * 0.54f, bh * 0.4f))
        // Shine
        drawOval(Color.White.copy(alpha = 0.35f), Offset(cx - hw * 0.62f, top + bh * 0.12f), Size(bw * 0.13f, bh * 0.08f))

        val hasHat = equipped["HAT"] != null
        if (!hasHat) drawSprout(cx, top, s, sick = mood == PetMood.SICK || mood == PetMood.UNWELL, stage = stage)

        drawFace(mood, cx, cy, bw, bh, s, blink, loop, feed, shade, r, rp, look)

        equipped["FACE"]?.let { drawFaceItem(it, geo) }
        equipped["FEET"]?.let { drawFeetItem(it, geo, shade) }
        equipped["BACK"]?.let { drawBackItem(it, geo, loop, front = true) }
        equipped["NECK"]?.let { drawNeck(it, cx, cy, bw, bh, s) }
        equipped["GLASSES"]?.let { drawGlasses(it, cx, cy, bw, bh, s) }
        equipped["HAT"]?.let { drawHat(it, cx, top, bw, s, base, cy, bh) }
        equipped["TOY"]?.let { drawToy(it, cx, cy, bw, bh, s, loop) }

        if (mood == PetMood.SICK && !feeding && r == PetReaction.NONE) drawThermometer(cx, cy, bw, bh, s)
        if ((mood == PetMood.SICK || mood == PetMood.UNWELL) && !feeding) {
            val dropY = top + bh * 0.15f + loop * bh * 0.2f
            drawDrop(Offset(cx + hw * 0.78f, dropY), s * 0.03f, Color(0xFF6EC6FF).copy(alpha = 1f - loop * 0.7f))
        }
    }

    if (mood == PetMood.SLEEPING && !feeding) {
        val z = loop
        drawZ(Offset(cx + s * 0.22f, size.height * 0.35f - z * s * 0.08f), s * 0.05f, 1f - z * 0.6f)
        drawZ(Offset(cx + s * 0.3f, size.height * 0.27f - z * s * 0.06f), s * 0.035f, 0.8f - z * 0.5f)
    }
    if (mood == PetMood.HUNGRY && !feeding) drawPillBubble(cx + s * (if (equipped["HAT"] in TALL_HATS) 0.35f else 0.28f), size.height * 0.27f + (breathe - 0.5f) * s * 0.02f, s)
    if (feeding) drawFeeding(cx, cy, bh, s, feed)
    if (r != PetReaction.NONE) drawReaction(r, rp, cx, cy, bw, bh, s)
    equipped["EFFECT"]?.let { if (it != "fx_aura") drawEffect(it, cx, cy, bw, bh, s, loop) }
}

/** Particles around the pet while it reacts. */
private fun DrawScope.drawReaction(r: PetReaction, rp: Float, cx: Float, cy: Float, bw: Float, bh: Float, s: Float) {
    val fade = (1f - rp).coerceIn(0f, 1f)
    when (r) {
        PetReaction.PETTED, PetReaction.HUG -> {
            val count = if (r == PetReaction.HUG) 6 else 3
            for (i in 0 until count) {
                val t = (rp * 1.2f - i * 0.12f).coerceIn(0f, 1f)
                val angle = -PI / 2 + (i - (count - 1) / 2f) * (if (r == PetReaction.HUG) 0.5 else 0.6)
                val d = bw * (0.45f + t * 0.35f)
                val c = Offset(cx + (cos(angle) * d).toFloat(), cy - bh * 0.1f + (sin(angle) * d).toFloat() - t * s * 0.05f)
                drawHeart(c, s * (0.025f + 0.015f * t), Color(0xFFFF5C7A).copy(alpha = fade * (if (t > 0f) 1f else 0f)))
            }
        }
        PetReaction.GIGGLE -> {
            listOf(-1f, 1f).forEach { side ->
                val c = Offset(cx + side * bw * 0.62f, cy - bh * 0.45f - rp * s * 0.06f)
                drawNote(c, s * 0.055f, Color(0xFF7E57C2).copy(alpha = fade))
            }
        }
        PetReaction.DIZZY -> {
            for (i in 0 until 3) {
                val a = rp * 2 * PI * 3 + i * 2 * PI / 3
                val c = Offset(cx + (cos(a) * bw * 0.4f).toFloat(), cy - bh * 0.62f + (sin(a) * bh * 0.08f).toFloat())
                drawStar(c, s * 0.03f, Color(0xFFFFC107).copy(alpha = fade.coerceAtLeast(0.3f)), 5, 0.45f)
            }
        }
        PetReaction.SNEEZE -> if (rp in 0.45f..1f) {
            val t = (rp - 0.45f) / 0.55f
            val base = Offset(cx + bw * 0.35f + t * s * 0.12f, cy + bh * 0.05f)
            listOf(0f to 0f, 0.6f to -0.5f, 0.5f to 0.6f, 1.1f to 0.1f).forEach { (dx, dy) ->
                drawCircle(Color(0xFFE3F2FD).copy(alpha = (1f - t) * 0.95f), s * (0.025f + t * 0.025f), base + Offset(dx * s * 0.05f, dy * s * 0.05f))
            }
        }
        PetReaction.YAWN -> drawZ(Offset(cx + s * 0.25f, cy - bh * 0.6f - rp * s * 0.05f), s * 0.04f, fade)
        else -> Unit
    }
}

private fun DrawScope.drawNote(c: Offset, h: Float, color: Color) {
    drawOval(color, c - Offset(h * 0.45f, h * 0.2f), Size(h * 0.5f, h * 0.38f))
    drawLine(color, c + Offset(0f, 0f), c + Offset(0f, -h), h * 0.12f, StrokeCap.Round)
    drawLine(color, c + Offset(0f, -h), c + Offset(h * 0.45f, -h * 0.7f), h * 0.12f, StrokeCap.Round)
}

private fun DrawScope.drawSprout(cx: Float, top: Float, s: Float, sick: Boolean, stage: Stage = Stage.SPROUT) {
    val stem = Color(0xFF2E7D5B)
    val leaf = if (sick) Color(0xFF9DAF7E) else Color(0xFF4CAF7A)
    val droop = if (sick) s * 0.03f else 0f
    val tipX = cx + s * 0.015f + droop
    val tipY = top - s * 0.09f + droop
    drawPath(Path().apply {
        moveTo(cx, top + s * 0.01f)
        quadraticTo(cx - s * 0.005f, top - s * 0.05f, tipX, tipY)
    }, stem, style = Stroke(s * 0.012f, cap = StrokeCap.Round))
    drawPath(Path().apply {
        moveTo(tipX, tipY)
        cubicTo(tipX + s * 0.03f, tipY - s * 0.06f + droop, tipX + s * 0.1f, tipY - s * 0.04f + droop * 2, tipX + s * 0.11f, tipY - s * 0.01f + droop * 2)
        cubicTo(tipX + s * 0.07f, tipY + s * 0.02f + droop, tipX + s * 0.03f, tipY + s * 0.01f, tipX, tipY)
    }, leaf)
    drawPath(Path().apply {
        moveTo(tipX - s * 0.005f, tipY + s * 0.01f)
        cubicTo(tipX - s * 0.03f, tipY - s * 0.04f + droop, tipX - s * 0.08f, tipY - s * 0.02f + droop * 2, tipX - s * 0.09f, tipY + s * 0.005f + droop * 2)
        cubicTo(tipX - s * 0.06f, tipY + s * 0.03f + droop, tipX - s * 0.03f, tipY + s * 0.025f, tipX - s * 0.005f, tipY + s * 0.01f)
    }, lerp(leaf, Color.White, 0.15f))
    when (stage) {
        Stage.SEED, Stage.SPROUT -> Unit
        Stage.BUD -> {
            // A closed bud on top of the stem.
            drawOval(Color(0xFFF48FB1), Offset(tipX - s * 0.018f, tipY - s * 0.05f), Size(s * 0.036f, s * 0.05f))
            drawOval(leaf, Offset(tipX - s * 0.02f, tipY - s * 0.018f), Size(s * 0.04f, s * 0.022f))
        }
        Stage.FLOWER, Stage.BLOOM -> {
            val center = Offset(tipX, tipY - s * 0.035f)
            val petal = if (sick) Color(0xFFE1B5C4) else Color(0xFFF06292)
            for (i in 0 until 5) {
                val a = i * 2 * PI / 5 - PI / 2
                drawCircle(petal, s * 0.022f, Offset(center.x + (cos(a) * s * 0.024f).toFloat(), center.y + (sin(a) * s * 0.024f).toFloat()))
            }
            drawCircle(Color(0xFFFFD54F), s * 0.016f, center)
        }
    }
}

private fun DrawScope.drawFace(
    mood: PetMood, cx: Float, cy: Float, bw: Float, bh: Float, s: Float,
    blink: Float, loop: Float, feed: Float, shade: Color,
    r: PetReaction = PetReaction.NONE, rp: Float = 1f, look: Offset = Offset.Zero,
) {
    val feeding = feed < 1f
    val joyful = r == PetReaction.JUMP || r == PetReaction.PETTED || r == PetReaction.HUG
    val eyeY = cy - bh * 0.06f
    val eyeDx = bw * 0.19f
    val rx = s * 0.042f
    val ry = s * 0.052f
    val line = Stroke(s * 0.013f, cap = StrokeCap.Round)

    for (side in listOf(-1f, 1f)) {
        val e = Offset(cx + side * eyeDx, eyeY)
        when {
            r == PetReaction.GIGGLE -> { // > <
                val p = Path().apply {
                    moveTo(e.x - side * rx * 0.9f, e.y - ry * 0.6f)
                    lineTo(e.x + side * rx * 0.6f, e.y)
                    lineTo(e.x - side * rx * 0.9f, e.y + ry * 0.6f)
                }
                drawPath(p, Ink, style = line)
            }
            r == PetReaction.DIZZY -> { // spirals
                val p = Path()
                for (i in 0..40) {
                    val a = i / 40f * 4 * PI + rp * 12
                    val rr = rx * 1.05f * i / 40f
                    val pt = e + Offset((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat())
                    if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
                }
                drawPath(p, Ink, style = Stroke(s * 0.009f, cap = StrokeCap.Round))
            }
            r == PetReaction.SNEEZE && rp < 0.7f ->
                drawLine(Ink, e - Offset(rx, ry * 0.1f), e + Offset(rx, -ry * 0.1f), s * 0.013f, StrokeCap.Round)
            r == PetReaction.YAWN ->
                if (side < 0) drawLine(Ink, e - Offset(rx, 0f), e + Offset(rx, 0f), s * 0.013f, StrokeCap.Round)
                else drawOval(Ink, e - Offset(rx * 0.8f, ry * 0.45f), Size(rx * 1.6f, ry * 0.9f))
            feeding || joyful || mood == PetMood.HAPPY && blink > 0.5f -> // happy closed eyes ^ ^
                drawArc(Ink, 200f, 140f, false, e - Offset(rx, ry * 0.4f), Size(rx * 2, ry * 1.4f), style = line)
            mood == PetMood.SLEEPING ->
                drawArc(Ink, 20f, 140f, false, e - Offset(rx, ry * 0.9f), Size(rx * 2, ry * 1.2f), style = line)
            blink > 0.5f ->
                drawLine(Ink, e - Offset(rx, 0f), e + Offset(rx, 0f), s * 0.013f, StrokeCap.Round)
            else -> {
                // The eyes follow the finger.
                val g = e + Offset(look.x.coerceIn(-1f, 1f) * rx * 0.3f, look.y.coerceIn(-1f, 1f) * ry * 0.25f)
                drawOval(Ink, g - Offset(rx, ry), Size(rx * 2, ry * 2))
                drawCircle(Color.White, rx * 0.38f, g + Offset(rx * 0.3f, -ry * 0.38f))
                drawCircle(Color.White.copy(alpha = 0.7f), rx * 0.18f, g + Offset(-rx * 0.35f, ry * 0.35f))
                if (mood == PetMood.UNWELL || mood == PetMood.SICK) {
                    // Heavy eyelids and dark circles
                    val lid = if (mood == PetMood.SICK) 1.15f else 0.8f
                    drawRect(lerp(shade, SickTint, 0.3f), e - Offset(rx * 1.3f, ry * 1.3f), Size(rx * 2.6f, ry * lid))
                    drawLine(Ink, e + Offset(-rx * 1.1f, -ry * 1.3f + ry * lid), e + Offset(rx * 1.1f, -ry * 1.3f + ry * lid), s * 0.01f, StrokeCap.Round)
                    drawArc(Color(0xFF6D5A7B).copy(alpha = 0.45f), 20f, 140f, false, e - Offset(rx, -ry * 0.5f), Size(rx * 2, ry), style = Stroke(s * 0.008f))
                }
            }
        }
        // Eyebrows for worried moods
        if (!feeding && !joyful && r != PetReaction.GIGGLE && (mood == PetMood.UNWELL || mood == PetMood.SICK || mood == PetMood.HUNGRY)) {
            val inner = e + Offset(-side * rx * 0.6f, -ry * 1.65f)
            val outer = e + Offset(side * rx * 1.1f, -ry * 1.35f)
            drawLine(Ink, inner, outer, s * 0.01f, StrokeCap.Round)
        }
    }

    // Cheeks
    if (mood != PetMood.SICK || joyful) {
        val a = when {
            r == PetReaction.PETTED || r == PetReaction.HUG -> 0.9f
            mood == PetMood.UNWELL -> 0.25f
            else -> 0.55f
        }
        drawOval(Cheek.copy(alpha = a), Offset(cx - eyeDx - bw * 0.14f, eyeY + ry * 1.1f), Size(bw * 0.13f, bh * 0.07f))
        drawOval(Cheek.copy(alpha = a), Offset(cx + eyeDx + bw * 0.01f, eyeY + ry * 1.1f), Size(bw * 0.13f, bh * 0.07f))
    }

    // Mouth
    val m = Offset(cx, cy + bh * 0.1f)
    val mw = bw * 0.1f
    when {
        r == PetReaction.YAWN -> {
            val open = sin(rp * PI).toFloat()
            drawOval(Ink, m - Offset(mw * 0.6f, mw * 0.2f), Size(mw * 1.2f, mw * (0.4f + 1.4f * open)))
        }
        r == PetReaction.SNEEZE -> {
            val open = if (rp in 0.4f..0.65f) 1f else 0.3f
            drawOval(Ink, m - Offset(mw * 0.5f, 0f), Size(mw, mw * (0.3f + 0.8f * open)))
        }
        r == PetReaction.DIZZY -> {
            val p = Path().apply {
                moveTo(m.x - mw, m.y + mw * 0.3f)
                quadraticTo(m.x - mw * 0.5f, m.y, m.x, m.y + mw * 0.3f)
                quadraticTo(m.x + mw * 0.5f, m.y + mw * 0.6f, m.x + mw, m.y + mw * 0.3f)
            }
            drawPath(p, Ink, style = Stroke(s * 0.011f, cap = StrokeCap.Round))
        }
        r == PetReaction.GIGGLE || r == PetReaction.JUMP || r == PetReaction.HUG -> {
            val big = if (r == PetReaction.GIGGLE) 1.35f else 1f
            val p = Path().apply {
                moveTo(m.x - mw * big, m.y - mw * 0.1f)
                quadraticTo(m.x, m.y + mw * 1.7f * big, m.x + mw * big, m.y - mw * 0.1f)
                close()
            }
            drawPath(p, Ink)
            drawOval(Color(0xFFFF8A9A), m + Offset(-mw * 0.45f * big, mw * 0.4f * big), Size(mw * 0.9f * big, mw * 0.45f * big))
        }
        r == PetReaction.PETTED ->
            drawArc(Ink, 20f, 140f, false, m - Offset(mw * 0.8f, mw * 0.8f), Size(mw * 1.6f, mw * 1.2f), style = Stroke(s * 0.012f, cap = StrokeCap.Round))
        feeding -> {
            val open = if (feed < 0.35f) feed / 0.35f else 1f - ((feed - 0.35f) / 0.65f).coerceAtMost(1f) * 0.6f
            drawOval(Ink, m - Offset(mw, mw * 0.2f), Size(mw * 2, mw * (0.6f + 1.2f * open)))
            drawOval(Color(0xFFFF8A9A), m + Offset(-mw * 0.5f, mw * (0.15f + 0.6f * open)), Size(mw, mw * 0.5f))
        }
        mood == PetMood.HAPPY -> {
            val p = Path().apply {
                moveTo(m.x - mw, m.y - mw * 0.1f)
                quadraticTo(m.x, m.y + mw * 1.6f, m.x + mw, m.y - mw * 0.1f)
                close()
            }
            drawPath(p, Ink)
            drawOval(Color(0xFFFF8A9A), m + Offset(-mw * 0.45f, mw * 0.35f), Size(mw * 0.9f, mw * 0.4f))
        }
        mood == PetMood.CONTENT ->
            drawArc(Ink, 20f, 140f, false, m - Offset(mw * 0.8f, mw * 0.8f), Size(mw * 1.6f, mw * 1.2f), style = Stroke(s * 0.012f, cap = StrokeCap.Round))
        mood == PetMood.HUNGRY || mood == PetMood.SLEEPING ->
            drawOval(Ink, m - Offset(mw * 0.35f, 0f), Size(mw * 0.7f, mw * (if (mood == PetMood.SLEEPING) 0.4f else 0.8f)))
        mood == PetMood.UNWELL -> {
            val p = Path().apply {
                moveTo(m.x - mw, m.y + mw * 0.3f)
                quadraticTo(m.x - mw * 0.5f, m.y, m.x, m.y + mw * 0.3f)
                quadraticTo(m.x + mw * 0.5f, m.y + mw * 0.6f, m.x + mw, m.y + mw * 0.3f)
            }
            drawPath(p, Ink, style = Stroke(s * 0.011f, cap = StrokeCap.Round))
        }
        else -> // SICK: frown
            drawArc(Ink, 200f, 140f, false, m - Offset(mw * 0.8f, -mw * 0.2f), Size(mw * 1.6f, mw * 1.2f), style = Stroke(s * 0.012f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawThermometer(cx: Float, cy: Float, bw: Float, bh: Float, s: Float) {
    val start = Offset(cx + bw * 0.04f, cy + bh * 0.15f)
    rotate(25f, start) {
        drawRoundRect(Color.White, start, Size(s * 0.14f, s * 0.028f), CornerRadius(s * 0.014f))
        drawRoundRect(Color(0xFF9E9E9E), start, Size(s * 0.14f, s * 0.028f), CornerRadius(s * 0.014f), style = Stroke(s * 0.004f))
        drawRoundRect(Color(0xFFE53935), start + Offset(s * 0.06f, s * 0.009f), Size(s * 0.07f, s * 0.01f), CornerRadius(s * 0.005f))
        drawCircle(Color(0xFFE53935), s * 0.018f, start + Offset(s * 0.14f, s * 0.014f))
    }
}

private fun DrawScope.drawDrop(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r * 1.6f)
        cubicTo(c.x + r * 0.2f, c.y - r * 0.8f, c.x + r, c.y - r * 0.2f, c.x + r, c.y + r * 0.3f)
        cubicTo(c.x + r, c.y + r * 1.0f, c.x - r, c.y + r * 1.0f, c.x - r, c.y + r * 0.3f)
        cubicTo(c.x - r, c.y - r * 0.2f, c.x - r * 0.2f, c.y - r * 0.8f, c.x, c.y - r * 1.6f)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.drawZ(c: Offset, r: Float, alpha: Float) {
    val col = Color(0xFF5C6BC0).copy(alpha = alpha.coerceIn(0f, 1f))
    val p = Path().apply {
        moveTo(c.x - r / 2, c.y - r / 2)
        lineTo(c.x + r / 2, c.y - r / 2)
        lineTo(c.x - r / 2, c.y + r / 2)
        lineTo(c.x + r / 2, c.y + r / 2)
    }
    drawPath(p, col, style = Stroke(r * 0.22f, cap = StrokeCap.Round))
}

private fun DrawScope.drawPill(c: Offset, len: Float, angle: Float) {
    rotate(angle, c) {
        val h = len * 0.42f
        drawRoundRect(Color.White, Offset(c.x - len / 2, c.y - h / 2), Size(len, h), CornerRadius(h / 2))
        drawPath(Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset(c.x - len / 2, c.y - h / 2), Size(len / 2, h)), topLeft = CornerRadius(h / 2), bottomLeft = CornerRadius(h / 2)))
        }, Color(0xFFFF7A6B))
        drawRoundRect(Color(0xFF8D6E63).copy(alpha = 0.4f), Offset(c.x - len / 2, c.y - h / 2), Size(len, h), CornerRadius(h / 2), style = Stroke(len * 0.04f))
    }
}

private fun DrawScope.drawPillBubble(x: Float, y: Float, s: Float) {
    val r = s * 0.085f
    drawCircle(Color.White, r, Offset(x, y))
    drawCircle(Color(0xFFB0BEC5), r, Offset(x, y), style = Stroke(s * 0.005f))
    drawCircle(Color.White, r * 0.25f, Offset(x - r * 0.9f, y + r * 1.05f))
    drawCircle(Color.White, r * 0.13f, Offset(x - r * 1.35f, y + r * 1.5f))
    drawPill(Offset(x, y), r * 1.3f, -35f)
}

private fun DrawScope.drawFeeding(cx: Float, cy: Float, bh: Float, s: Float, feed: Float) {
    val mouth = Offset(cx, cy + bh * 0.12f)
    if (feed < 0.35f) {
        val t = feed / 0.35f
        val start = Offset(cx + s * 0.35f, size.height * 0.98f)
        val p = Offset(
            start.x + (mouth.x - start.x) * t,
            start.y + (mouth.y - start.y) * t - sin(t * PI).toFloat() * s * 0.25f,
        )
        drawPill(p, s * 0.1f * (1f - t * 0.4f), t * 360f)
    } else {
        val t = (feed - 0.35f) / 0.65f
        val alpha = (1f - t).coerceIn(0f, 1f)
        listOf(-0.22f to 0f, 0.2f to 0.15f, 0.02f to 0.3f).forEach { (dx, delay) ->
            val tt = (t - delay).coerceIn(0f, 1f)
            drawHeart(Offset(cx + s * dx, cy - bh * 0.55f - tt * s * 0.2f), s * 0.035f, Color(0xFFFF5C7A).copy(alpha = alpha))
        }
        for (i in 0 until 6) {
            val a = i * PI / 3 + t
            val d = s * (0.3f + t * 0.1f)
            drawStar(Offset(cx + (cos(a) * d).toFloat(), cy - bh * 0.1f + (sin(a) * d * 0.8f).toFloat()), s * 0.018f, Color(0xFFFFD54F).copy(alpha = alpha), 4, 0.4f)
        }
    }
}

// ─────────────────────────────── Accessories ───────────────────────────────

private fun DrawScope.drawGlasses(id: String, cx: Float, cy: Float, bw: Float, bh: Float, s: Float) {
    val eyeY = cy - bh * 0.06f
    val dx = bw * 0.19f
    val r = s * 0.075f
    val frame = Color(0xFF37474F)
    when (id) {
        "glasses_round" -> {
            for (side in listOf(-1f, 1f)) {
                drawCircle(Color.White.copy(alpha = 0.18f), r, Offset(cx + side * dx, eyeY))
                drawCircle(frame, r, Offset(cx + side * dx, eyeY), style = Stroke(s * 0.012f))
            }
            drawArc(frame, 200f, 140f, false, Offset(cx - dx + r, eyeY - r * 0.4f), Size(2 * (dx - r), r * 0.6f), style = Stroke(s * 0.01f))
        }
        "glasses_sun" -> {
            for (side in listOf(-1f, 1f)) {
                val c = Offset(cx + side * dx, eyeY)
                drawRoundRect(Color(0xFF212121), c - Offset(r * 1.1f, r * 0.8f), Size(r * 2.2f, r * 1.6f), CornerRadius(r * 0.6f))
                drawLine(Color.White.copy(alpha = 0.5f), c + Offset(-r * 0.6f, -r * 0.4f), c + Offset(-r * 0.1f, -r * 0.4f), s * 0.008f, StrokeCap.Round)
            }
            drawLine(Color(0xFF212121), Offset(cx - dx + r, eyeY - r * 0.3f), Offset(cx + dx - r, eyeY - r * 0.3f), s * 0.014f)
        }
        "glasses_heart" -> {
            for (side in listOf(-1f, 1f)) {
                drawHeart(Offset(cx + side * dx, eyeY), r * 0.95f, Color(0xFFFF4F7B).copy(alpha = 0.85f))
            }
            drawLine(Color(0xFFD81B60), Offset(cx - dx + r * 0.8f, eyeY - r * 0.3f), Offset(cx + dx - r * 0.8f, eyeY - r * 0.3f), s * 0.012f)
        }
        "glasses_gold" -> {
            val gold = Color(0xFFD4A017)
            for (side in listOf(-1f, 1f)) {
                drawCircle(Color(0xFFFFF8E1).copy(alpha = 0.25f), r * 1.05f, Offset(cx + side * dx, eyeY))
                drawCircle(gold, r * 1.05f, Offset(cx + side * dx, eyeY), style = Stroke(s * 0.016f))
                drawStar(Offset(cx + side * dx + r * 0.75f, eyeY - r * 0.75f), r * 0.28f, Color(0xFFFFF59D), 4, 0.35f)
            }
            drawArc(gold, 200f, 140f, false, Offset(cx - dx + r, eyeY - r * 0.4f), Size(2 * (dx - r), r * 0.6f), style = Stroke(s * 0.012f))
        }
        "glasses_star" -> {
            for (side in listOf(-1f, 1f)) {
                drawStar(Offset(cx + side * dx, eyeY), r * 1.25f, Color(0xFFFFC107).copy(alpha = 0.85f), 5, 0.5f)
                drawStar(Offset(cx + side * dx, eyeY), r * 0.75f, Color(0xFFFFF59D).copy(alpha = 0.6f), 5, 0.5f)
            }
            drawLine(Color(0xFFFFA000), Offset(cx - dx + r * 0.7f, eyeY - r * 0.2f), Offset(cx + dx - r * 0.7f, eyeY - r * 0.2f), s * 0.012f)
        }
        "glasses_3d" -> {
            val lens = listOf(Color(0xFFE53935), Color(0xFF00BCD4))
            listOf(-1f, 1f).forEachIndexed { i, side ->
                val c = Offset(cx + side * dx, eyeY)
                drawRect(lens[i].copy(alpha = 0.75f), c - Offset(r * 1.05f, r * 0.75f), Size(r * 2.1f, r * 1.5f))
                drawRect(Color.White, c - Offset(r * 1.05f, r * 0.75f), Size(r * 2.1f, r * 1.5f), style = Stroke(s * 0.012f))
            }
            drawLine(Color.White, Offset(cx - dx + r * 1.05f, eyeY - r * 0.3f), Offset(cx + dx - r * 1.05f, eyeY - r * 0.3f), s * 0.014f)
        }
        "glasses_monocle" -> {
            val c = Offset(cx + dx, eyeY)
            val gold = Color(0xFFD4A017)
            drawCircle(Color.White.copy(alpha = 0.2f), r, c)
            drawCircle(gold, r, c, style = Stroke(s * 0.012f))
            drawPath(Path().apply {
                moveTo(c.x + r * 0.7f, c.y + r * 0.7f)
                quadraticTo(c.x + r * 1.4f, c.y + r * 3f, c.x + r * 0.3f, c.y + r * 4f)
            }, gold, style = Stroke(s * 0.006f))
        }
        else -> drawGlassesExtra(id, PetGeo(cx, cy, bw, bh, s))
    }
}

private fun DrawScope.drawNeck(id: String, cx: Float, cy: Float, bw: Float, bh: Float, s: Float) {
    val y = cy + bh * 0.3f
    when (id) {
        "neck_ribbon" -> {
            val red = Color(0xFFE53935)
            drawRoundRect(red, Offset(cx - bw * 0.33f, y - s * 0.011f), Size(bw * 0.66f, s * 0.022f), CornerRadius(s * 0.011f))
            val c = Offset(cx, y + s * 0.004f)
            val w = s * 0.05f
            for (side in listOf(-1f, 1f)) drawPath(Path().apply {
                moveTo(c.x, c.y); lineTo(c.x + side * w, c.y - w * 0.55f); lineTo(c.x + side * w, c.y + w * 0.55f); close()
            }, Color(0xFFEF5350))
            drawCircle(Color(0xFFB71C1C), w * 0.25f, c)
        }
        "neck_daisy" -> {
            drawArc(Color(0xFF66BB6A), 10f, 160f, false, Offset(cx - bw * 0.36f, y - s * 0.05f), Size(bw * 0.72f, s * 0.1f), style = Stroke(s * 0.006f))
            for (i in -3..3) {
                val f = Offset(cx + i * bw * 0.1f, y + s * 0.05f * (1f - (i * i) / 9f) * 0.9f)
                for (k in 0 until 5) {
                    val a = k * 2 * PI / 5
                    drawCircle(Color.White, s * 0.011f, f + Offset((cos(a) * s * 0.014f).toFloat(), (sin(a) * s * 0.014f).toFloat()))
                }
                drawCircle(Color(0xFFFFC107), s * 0.008f, f)
            }
        }
        "neck_bowtie" -> {
            val c = Offset(cx, y)
            val w = s * 0.08f
            val red = Color(0xFFE53935)
            drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x - w, c.y - w * 0.6f); lineTo(c.x - w, c.y + w * 0.6f); close() }, red)
            drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + w, c.y - w * 0.6f); lineTo(c.x + w, c.y + w * 0.6f); close() }, red)
            drawCircle(Color(0xFFB71C1C), w * 0.25f, c)
        }
        "neck_scarf" -> {
            val band = Path().apply {
                moveTo(cx - bw * 0.42f, y - bh * 0.08f)
                quadraticTo(cx, y + bh * 0.04f, cx + bw * 0.42f, y - bh * 0.08f)
                lineTo(cx + bw * 0.4f, y + bh * 0.04f)
                quadraticTo(cx, y + bh * 0.16f, cx - bw * 0.4f, y + bh * 0.04f)
                close()
            }
            drawPath(band, Color(0xFFE57373))
            drawRoundRect(Color(0xFFE57373), Offset(cx + bw * 0.12f, y), Size(bw * 0.1f, bh * 0.28f), CornerRadius(s * 0.01f))
            for (i in 0..2) drawLine(Color.White.copy(alpha = 0.7f), Offset(cx + bw * 0.12f, y + bh * (0.08f + i * 0.07f)), Offset(cx + bw * 0.22f, y + bh * (0.08f + i * 0.07f)), s * 0.008f)
        }
        "neck_plaid" -> {
            // A soft checked blanket around the shoulders.
            val blanket = Path().apply {
                moveTo(cx - bw * 0.46f, y - bh * 0.1f)
                quadraticTo(cx, y + bh * 0.06f, cx + bw * 0.46f, y - bh * 0.1f)
                lineTo(cx + bw * 0.5f, y + bh * 0.12f)
                quadraticTo(cx, y + bh * 0.26f, cx - bw * 0.5f, y + bh * 0.12f)
                close()
            }
            drawPath(blanket, Color(0xFFC0504D))
            clipPath(blanket) {
                for (i in -4..4) drawLine(Color(0xFF7B2D2B).copy(alpha = 0.55f), Offset(cx + i * bw * 0.11f, y - bh * 0.15f), Offset(cx + i * bw * 0.11f, y + bh * 0.3f), s * 0.01f)
                for (i in 0..3) drawLine(Color(0xFFF3D9B1).copy(alpha = 0.7f), Offset(cx - bw * 0.5f, y - bh * 0.05f + i * bh * 0.07f), Offset(cx + bw * 0.5f, y - bh * 0.05f + i * bh * 0.07f), s * 0.007f)
            }
            drawPath(blanket, Color(0xFF7B2D2B), style = Stroke(s * 0.006f))
        }
        "neck_stetho" -> {
            val tube = Color(0xFF546E7A)
            drawPath(Path().apply {
                moveTo(cx - bw * 0.3f, y - bh * 0.12f)
                quadraticTo(cx - bw * 0.25f, y + bh * 0.1f, cx, y + bh * 0.08f)
                quadraticTo(cx + bw * 0.22f, y + bh * 0.04f, cx + bw * 0.18f, y + bh * 0.13f)
            }, tube, style = Stroke(s * 0.014f, cap = StrokeCap.Round))
            drawPath(Path().apply {
                moveTo(cx + bw * 0.3f, y - bh * 0.12f)
                quadraticTo(cx + bw * 0.25f, y + bh * 0.05f, cx, y + bh * 0.08f)
            }, tube, style = Stroke(s * 0.014f, cap = StrokeCap.Round))
            drawCircle(Color(0xFFB0BEC5), s * 0.03f, Offset(cx + bw * 0.18f, y + bh * 0.16f))
            drawCircle(Color(0xFF78909C), s * 0.03f, Offset(cx + bw * 0.18f, y + bh * 0.16f), style = Stroke(s * 0.006f))
        }
        "neck_bandana" -> {
            val red = Color(0xFFD32F2F)
            val p = Path().apply {
                moveTo(cx - bw * 0.36f, y - bh * 0.08f)
                quadraticTo(cx, y + bh * 0.02f, cx + bw * 0.36f, y - bh * 0.08f)
                lineTo(cx, y + bh * 0.26f)
                close()
            }
            drawPath(p, red)
            listOf(-0.12f to 0.02f, 0.1f to 0.0f, 0f to 0.12f, -0.05f to 0.2f, 0.06f to 0.17f).forEach { (dx, dy) ->
                drawCircle(Color.White, s * 0.008f, Offset(cx + bw * dx, y + bh * dy))
            }
        }
        "neck_tie" -> {
            val blue = Color(0xFF1E5AA8)
            val knot = Path().apply {
                moveTo(cx - s * 0.03f, y - bh * 0.06f); lineTo(cx + s * 0.03f, y - bh * 0.06f)
                lineTo(cx + s * 0.02f, y + bh * 0.03f); lineTo(cx - s * 0.02f, y + bh * 0.03f); close()
            }
            val blade = Path().apply {
                moveTo(cx - s * 0.02f, y + bh * 0.03f); lineTo(cx + s * 0.02f, y + bh * 0.03f)
                lineTo(cx + s * 0.04f, y + bh * 0.14f); lineTo(cx, y + bh * 0.19f); lineTo(cx - s * 0.04f, y + bh * 0.14f); close()
            }
            drawPath(blade, blue)
            drawPath(knot, Color(0xFF16457F))
            for (i in 1..2) drawLine(Color(0xFFFFCA28), Offset(cx - s * 0.025f, y + bh * (0.05f + i * 0.04f)), Offset(cx + s * 0.03f, y + bh * (0.02f + i * 0.04f)), s * 0.006f)
        }
        "neck_pearls" -> {
            for (i in 0..10) {
                val t = i / 10f
                val px = cx - bw * 0.32f + bw * 0.64f * t
                val py = y - bh * 0.08f + sin(t * PI).toFloat() * bh * 0.12f
                drawCircle(Color(0xFFFFFDF5), s * 0.016f, Offset(px, py))
                drawCircle(Color(0xFFD7CCC8), s * 0.016f, Offset(px, py), style = Stroke(s * 0.003f))
                drawCircle(Color.White, s * 0.005f, Offset(px - s * 0.004f, py - s * 0.005f))
            }
        }
        "neck_cape" -> {
            // A golden chain across the chest, held by a clasp at each shoulder (the cape itself is behind).
            val gold = Color(0xFFFFC107)
            drawPath(Path().apply {
                moveTo(cx - bw * 0.43f, y - bh * 0.17f)
                quadraticTo(cx, y + bh * 0.04f, cx + bw * 0.43f, y - bh * 0.17f)
            }, gold, style = Stroke(s * 0.008f, cap = StrokeCap.Round))
            drawCircle(gold, s * 0.022f, Offset(cx - bw * 0.43f, y - bh * 0.17f))
            drawCircle(gold, s * 0.022f, Offset(cx + bw * 0.43f, y - bh * 0.17f))
            drawCircle(Color(0xFFFFF8E1), s * 0.008f, Offset(cx - bw * 0.43f, y - bh * 0.17f))
            drawCircle(Color(0xFFFFF8E1), s * 0.008f, Offset(cx + bw * 0.43f, y - bh * 0.17f))
        }
        "neck_star" -> {
            val c = Offset(cx, y + bh * 0.13f)
            drawPath(Path().apply { moveTo(cx - bw * 0.14f, y - bh * 0.12f); lineTo(c.x, c.y - s * 0.02f); lineTo(cx + bw * 0.14f, y - bh * 0.12f) }, Color(0xFF7E57C2), style = Stroke(s * 0.014f))
            drawStar(c, s * 0.055f, Color(0xFFFFC107), 5, 0.45f)
            drawStar(c, s * 0.03f, Color(0xFFFFF59D), 5, 0.45f)
        }
        "neck_medal" -> {
            val c = Offset(cx, y + bh * 0.12f)
            drawPath(Path().apply { moveTo(cx - bw * 0.12f, y - bh * 0.12f); lineTo(c.x - s * 0.01f, c.y); lineTo(c.x + s * 0.02f, c.y); lineTo(cx - bw * 0.04f, y - bh * 0.12f); close() }, Color(0xFF1E88E5))
            drawPath(Path().apply { moveTo(cx + bw * 0.12f, y - bh * 0.12f); lineTo(c.x + s * 0.01f, c.y); lineTo(c.x - s * 0.02f, c.y); lineTo(cx + bw * 0.04f, y - bh * 0.12f); close() }, Color(0xFFE53935))
            drawCircle(Color(0xFFFFC107), s * 0.04f, c)
            drawCircle(Color(0xFFFFA000), s * 0.04f, c, style = Stroke(s * 0.006f))
            drawStar(c, s * 0.022f, Color(0xFFFFF8E1), 5, 0.45f)
        }
        else -> drawNeckExtra(id, PetGeo(cx, cy, bw, bh, s), 0f)
    }
}

private fun DrawScope.drawHat(id: String, cx: Float, top: Float, bw: Float, s: Float, base: Color, cy: Float, bh: Float) {
    when (id) {
        "hat_sprout" -> {
            val green = Color(0xFF66BB6A)
            drawLine(Color(0xFF388E3C), Offset(cx, top + s * 0.01f), Offset(cx, top - s * 0.045f), s * 0.008f, StrokeCap.Round)
            for (side in listOf(-1f, 1f)) drawPath(Path().apply {
                moveTo(cx, top - s * 0.045f)
                quadraticTo(cx + side * s * 0.07f, top - s * 0.11f, cx + side * s * 0.11f, top - s * 0.05f)
                quadraticTo(cx + side * s * 0.05f, top - s * 0.02f, cx, top - s * 0.045f)
                close()
            }, green)
        }
        "hat_cloud" -> {
            val c = Offset(cx, top - s * 0.04f)
            val puffs = listOf(-0.075f to 0.008f, -0.035f to -0.012f, 0.03f to -0.014f, 0.075f to 0.008f, 0f to 0.014f)
            puffs.forEach { (dx, dy) -> drawCircle(Color(0xFFB3D4F0), s * 0.039f, c + Offset(s * dx, s * dy)) }
            puffs.forEach { (dx, dy) -> drawCircle(Color.White, s * 0.034f, c + Offset(s * dx, s * dy)) }
        }
        "hat_bow" -> {
            val c = Offset(cx + bw * 0.18f, top + s * 0.03f)
            val w = s * 0.075f
            val pink = Color(0xFFFF6FA5)
            drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x - w, c.y - w * 0.7f); lineTo(c.x - w * 0.9f, c.y + w * 0.6f); close() }, pink)
            drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + w, c.y - w * 0.7f); lineTo(c.x + w * 0.9f, c.y + w * 0.6f); close() }, pink)
            drawCircle(Color(0xFFE91E63), w * 0.28f, c)
        }
        "hat_flower" -> {
            val c = Offset(cx - bw * 0.16f, top + s * 0.02f)
            val r = s * 0.032f
            for (i in 0 until 6) {
                val a = i * PI / 3
                drawCircle(Color(0xFFFFF59D), r, c + Offset((cos(a) * r * 1.2f).toFloat(), (sin(a) * r * 1.2f).toFloat()))
            }
            drawCircle(Color(0xFFFF9800), r * 0.9f, c)
        }
        "hat_santa" -> {
            val base = top + s * 0.035f
            val w = bw * 0.62f
            val cone = Path().apply {
                moveTo(cx - w / 2, base)
                quadraticTo(cx - w * 0.15f, base - s * 0.2f, cx + w * 0.32f, base - s * 0.17f)
                lineTo(cx + w / 2, base)
                close()
            }
            drawPath(cone, Color(0xFFD32F2F))
            drawRoundRect(Color.White, Offset(cx - w / 2 - s * 0.01f, base - s * 0.02f), Size(w + s * 0.02f, s * 0.05f), CornerRadius(s * 0.022f))
            drawCircle(Color.White, s * 0.03f, Offset(cx + w * 0.32f, base - s * 0.17f))
        }
        "hat_cap" -> {
            val w = bw * 0.62f
            val blue = Color(0xFF1E88E5)
            drawArc(blue, 180f, 180f, true, Offset(cx - w / 2, top - s * 0.06f), Size(w, s * 0.2f))
            drawOval(Color(0xFF1565C0), Offset(cx - w * 0.05f, top + s * 0.02f), Size(w * 0.8f, s * 0.05f))
            drawCircle(Color(0xFF0D47A1), s * 0.012f, Offset(cx, top - s * 0.06f))
            drawStar(Offset(cx - w * 0.1f, top - s * 0.005f), s * 0.025f, Color.White, 5, 0.45f)
        }
        "hat_beanie" -> {
            val w = bw * 0.66f
            drawArc(Color(0xFF7E57C2), 180f, 180f, true, Offset(cx - w / 2, top - s * 0.08f), Size(w, s * 0.24f))
            drawRoundRect(Color(0xFF5E35B1), Offset(cx - w / 2 - s * 0.01f, top + s * 0.01f), Size(w + s * 0.02f, s * 0.05f), CornerRadius(s * 0.02f))
            drawCircle(Color.White, s * 0.035f, Offset(cx, top - s * 0.09f))
        }
        "hat_party" -> {
            val base = top + s * 0.03f
            val w = s * 0.17f
            val tri = Path().apply { moveTo(cx - w / 2, base); lineTo(cx + w / 2, base); lineTo(cx + s * 0.01f, base - s * 0.2f); close() }
            drawPath(tri, Color(0xFF26C6DA))
            for (i in 1..3) {
                val f = i / 4f
                drawLine(Color(0xFFFFEB3B), Offset(cx - w / 2 * (1 - f) + s * 0.01f * f, base - s * 0.2f * f), Offset(cx + w / 2 * (1 - f) + s * 0.01f * f, base - s * 0.2f * f), s * 0.012f)
            }
            drawCircle(Color(0xFFFF4081), s * 0.025f, Offset(cx + s * 0.01f, base - s * 0.205f))
        }
        "hat_top" -> {
            val w = s * 0.2f
            drawRoundRect(Color(0xFF212121), Offset(cx - w / 2, top - s * 0.17f), Size(w, s * 0.19f), CornerRadius(s * 0.012f))
            drawRoundRect(Color(0xFFD32F2F), Offset(cx - w / 2, top - s * 0.03f), Size(w, s * 0.035f))
            drawRoundRect(Color(0xFF212121), Offset(cx - w * 0.85f, top + s * 0.005f), Size(w * 1.7f, s * 0.03f), CornerRadius(s * 0.015f))
        }
        "hat_headband" -> {
            // Follows the outline of the head, a little above it, from one temple to the other.
            val g = PetGeo(cx, cy, bw, bh, s)
            drawPath(g.band(0.62f, out = 0.006f), Color(0xFFE53935), style = Stroke(s * 0.04f, cap = StrokeCap.Round))
            drawPath(g.band(0.62f, out = 0.006f), Color.White, style = Stroke(s * 0.01f, cap = StrokeCap.Round))
        }
        "hat_straw" -> {
            val straw = Color(0xFFEBC46B)
            drawOval(straw, Offset(cx - bw * 0.6f, top - s * 0.01f), Size(bw * 1.2f, s * 0.07f))
            drawArc(straw, 180f, 180f, true, Offset(cx - bw * 0.3f, top - s * 0.09f), Size(bw * 0.6f, s * 0.2f))
            drawRect(Color(0xFFE53935), Offset(cx - bw * 0.29f, top - s * 0.005f), Size(bw * 0.58f, s * 0.025f))
            for (i in -2..2) drawLine(Color(0xFFC99A3B), Offset(cx + i * bw * 0.1f, top - s * 0.06f), Offset(cx + i * bw * 0.12f, top - s * 0.01f), s * 0.004f)
        }
        "hat_catears" -> {
            for (side in listOf(-1f, 1f)) {
                val bx = cx + side * bw * 0.28f
                val outer = Path().apply {
                    moveTo(bx - side * bw * 0.13f, top + s * 0.045f)
                    lineTo(bx + side * bw * 0.04f, top - s * 0.09f)
                    lineTo(bx + side * bw * 0.14f, top + s * 0.07f)
                    close()
                }
                drawPath(outer, base)
                val inner = Path().apply {
                    moveTo(bx - side * bw * 0.06f, top + s * 0.04f)
                    lineTo(bx + side * bw * 0.035f, top - s * 0.045f)
                    lineTo(bx + side * bw * 0.08f, top + s * 0.05f)
                    close()
                }
                drawPath(inner, Color(0xFFFFB3C8))
            }
        }
        "hat_headphones" -> {
            val dark = Color(0xFF37474F)
            // The band follows the head and ends on the ear cups, which sit against the sides of the body.
            val g = PetGeo(cx, cy, bw, bh, s)
            drawPath(g.band(0.88f, out = 0.022f), dark, style = Stroke(s * 0.025f, cap = StrokeCap.Round))
            for (side in listOf(-1f, 1f)) {
                val c = g.dome(0.9f, side, out = 0.02f)
                drawRoundRect(Color(0xFF26C6DA), c - Offset(s * 0.035f, s * 0.06f), Size(s * 0.07f, s * 0.12f), CornerRadius(s * 0.03f))
                drawRoundRect(dark, c - Offset(s * 0.035f, s * 0.06f), Size(s * 0.07f, s * 0.12f), CornerRadius(s * 0.03f), style = Stroke(s * 0.008f))
            }
        }
        "hat_witch" -> {
            val purple = Color(0xFF5E35B1)
            drawOval(purple, Offset(cx - bw * 0.5f, top - s * 0.005f), Size(bw * 1.0f, s * 0.06f))
            val cone = Path().apply {
                moveTo(cx - bw * 0.25f, top + s * 0.02f)
                lineTo(cx + bw * 0.25f, top + s * 0.02f)
                quadraticTo(cx + bw * 0.08f, top - s * 0.12f, cx + bw * 0.3f, top - s * 0.24f)
                quadraticTo(cx - bw * 0.05f, top - s * 0.15f, cx - bw * 0.25f, top + s * 0.02f)
                close()
            }
            drawPath(cone, purple)
            drawRect(Color(0xFFFFCA28), Offset(cx - bw * 0.24f, top - s * 0.015f), Size(bw * 0.48f, s * 0.025f))
            drawStar(Offset(cx + bw * 0.02f, top - s * 0.08f), s * 0.025f, Color(0xFFFFEB3B), 5, 0.45f)
        }
        "hat_halo" -> {
            drawOval(Color(0xFFFFE082).copy(alpha = 0.5f), Offset(cx - bw * 0.3f, top - s * 0.12f), Size(bw * 0.6f, s * 0.07f), style = Stroke(s * 0.03f))
            drawOval(Color(0xFFFFC107), Offset(cx - bw * 0.3f, top - s * 0.12f), Size(bw * 0.6f, s * 0.07f), style = Stroke(s * 0.014f))
        }
        "hat_flowercrown" -> {
            val colors = listOf(Color(0xFFF06292), Color(0xFFFFD54F), Color(0xFFBA68C8), Color(0xFF4FC3F7), Color(0xFFFF8A65))
            drawArc(Color(0xFF66BB6A), 195f, 150f, false, Offset(cx - bw * 0.36f, top - s * 0.02f), Size(bw * 0.72f, s * 0.14f), style = Stroke(s * 0.012f))
            for (i in 0 until 7) {
                val a = Math.toRadians(195.0 + i * 25.0)
                val c = Offset(cx + (cos(a) * bw * 0.36f).toFloat(), top + s * 0.05f + (sin(a) * s * 0.07f).toFloat())
                val r = s * 0.02f
                for (k in 0 until 5) {
                    val pa = k * 2 * PI / 5
                    drawCircle(colors[i % colors.size], r * 0.75f, c + Offset((cos(pa) * r).toFloat(), (sin(pa) * r).toFloat()))
                }
                drawCircle(Color(0xFFFFF59D), r * 0.55f, c)
            }
        }
        "hat_crown" -> {
            val w = s * 0.24f
            val base = top + s * 0.035f
            val h = s * 0.11f
            val p = Path().apply {
                moveTo(cx - w / 2, base)
                lineTo(cx - w / 2, base - h)
                lineTo(cx - w / 4, base - h * 0.5f)
                lineTo(cx, base - h * 1.15f)
                lineTo(cx + w / 4, base - h * 0.5f)
                lineTo(cx + w / 2, base - h)
                lineTo(cx + w / 2, base)
                close()
            }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE082), Color(0xFFFFB300)), base - h, base))
            drawPath(p, Color(0xFFE09B00), style = Stroke(s * 0.006f))
            drawCircle(Color(0xFFE53935), s * 0.015f, Offset(cx, base - h * 0.35f))
            drawCircle(Color(0xFF1E88E5), s * 0.012f, Offset(cx - w * 0.3f, base - h * 0.3f))
            drawCircle(Color(0xFF43A047), s * 0.012f, Offset(cx + w * 0.3f, base - h * 0.3f))
        }
        else -> drawHatExtra(id, PetGeo(cx, cy, bw, bh, s), base, 0f)
    }
}


// ─────────────────────────────── Cape, toys, effects ───────────────────────────────

private fun DrawScope.drawCapeBack(cx: Float, cy: Float, bw: Float, bh: Float, loop: Float) {
    val wave = sin(loop * 2 * PI).toFloat() * bw * 0.03f
    val cape = Path().apply {
        moveTo(cx - bw * 0.3f, cy - bh * 0.12f)
        quadraticTo(cx - bw * 0.62f, cy + bh * 0.15f, cx - bw * 0.7f + wave, cy + bh * 0.52f)
        quadraticTo(cx, cy + bh * 0.62f, cx + bw * 0.7f + wave, cy + bh * 0.52f)
        quadraticTo(cx + bw * 0.62f, cy + bh * 0.15f, cx + bw * 0.3f, cy - bh * 0.12f)
        close()
    }
    drawPath(cape, Color(0xFFD32F2F))
    drawPath(cape, Color(0xFF9A0007), style = Stroke(bw * 0.012f))
}

private fun DrawScope.drawToy(id: String, cx: Float, cy: Float, bw: Float, bh: Float, s: Float, loop: Float) {
    val ground = cy + bh * 0.47f
    when (id) {
        "toy_pillow" -> {
            val c = Offset(cx - bw * 0.7f, ground - s * 0.05f)
            drawRoundRect(Color(0xFFCE93D8), c - Offset(s * 0.075f, s * 0.045f), Size(s * 0.15f, s * 0.09f), CornerRadius(s * 0.03f))
            drawRoundRect(Color(0xFF9C6FB0), c - Offset(s * 0.075f, s * 0.045f), Size(s * 0.15f, s * 0.09f), CornerRadius(s * 0.03f), style = Stroke(s * 0.004f))
            drawHeart(c, s * 0.02f, Color.White.copy(alpha = 0.85f))
        }
        "toy_candle" -> {
            val x = cx + bw * 0.7f
            val flick = 1f + 0.15f * sin(loop * 4 * PI).toFloat()
            drawOval(Color(0xFFB0BEC5), Offset(x - s * 0.04f, ground - s * 0.015f), Size(s * 0.08f, s * 0.025f))
            drawRoundRect(Color(0xFFFFF3E0), Offset(x - s * 0.017f, ground - s * 0.1f), Size(s * 0.034f, s * 0.095f), CornerRadius(s * 0.006f))
            drawLine(Color(0xFF5D4037), Offset(x, ground - s * 0.1f), Offset(x, ground - s * 0.11f), s * 0.003f)
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFE082).copy(alpha = 0.5f), Color(0xFFFFE082).copy(alpha = 0f)), Offset(x, ground - s * 0.125f), s * 0.07f),
                s * 0.07f, Offset(x, ground - s * 0.125f),
            )
            drawOval(Color(0xFFFFA726), Offset(x - s * 0.01f, ground - s * (0.13f + 0.012f * flick)), Size(s * 0.02f, s * 0.028f * flick))
            drawOval(Color(0xFFFFEE58), Offset(x - s * 0.005f, ground - s * 0.121f), Size(s * 0.01f, s * 0.014f * flick))
        }
        "toy_balloon" -> {
            val hand = Offset(cx - bw * 0.52f, cy + bh * 0.1f)
            val sway = sin(loop * 2 * PI).toFloat() * s * 0.015f
            val b = Offset(cx - bw * 0.72f + sway, cy - bh * 0.75f)
            drawPath(Path().apply {
                moveTo(hand.x, hand.y)
                quadraticTo(hand.x - s * 0.06f, (hand.y + b.y) / 2, b.x, b.y + s * 0.09f)
            }, Color(0xFF616161), style = Stroke(s * 0.004f))
            drawOval(Color(0xFFFF5252), b - Offset(s * 0.07f, s * 0.085f), Size(s * 0.14f, s * 0.17f))
            drawOval(Color.White.copy(alpha = 0.45f), b - Offset(s * 0.045f, s * 0.06f), Size(s * 0.03f, s * 0.05f))
            drawPath(Path().apply { moveTo(b.x - s * 0.012f, b.y + s * 0.095f); lineTo(b.x + s * 0.012f, b.y + s * 0.095f); lineTo(b.x, b.y + s * 0.08f); close() }, Color(0xFFD32F2F))
        }
        "toy_teddy" -> scale(1.35f, Offset(cx - bw * 0.68f, ground)) {
            val c = Offset(cx - bw * 0.68f, ground - s * 0.07f)
            val brown = Color(0xFFA1704A)
            drawCircle(brown, s * 0.065f, c + Offset(0f, s * 0.02f))
            drawCircle(brown, s * 0.05f, c - Offset(0f, s * 0.075f))
            drawCircle(brown, s * 0.02f, c + Offset(-s * 0.04f, -s * 0.115f))
            drawCircle(brown, s * 0.02f, c + Offset(s * 0.04f, -s * 0.115f))
            drawCircle(Color(0xFFE3C3A3), s * 0.022f, c + Offset(0f, -s * 0.06f))
            drawCircle(Color(0xFFE3C3A3), s * 0.035f, c + Offset(0f, s * 0.03f))
            drawCircle(Ink, s * 0.007f, c + Offset(-s * 0.018f, -s * 0.085f))
            drawCircle(Ink, s * 0.007f, c + Offset(s * 0.018f, -s * 0.085f))
            drawCircle(Ink, s * 0.006f, c + Offset(0f, -s * 0.065f))
        }
        "toy_tea" -> scale(1.3f, Offset(cx - bw * 0.68f, ground)) {
            val c = Offset(cx - bw * 0.68f, ground - s * 0.05f)
            val w = s * 0.1f
            drawRoundRect(Color(0xFFF5F0E6), Offset(c.x - w / 2, c.y - s * 0.03f), Size(w, s * 0.08f), CornerRadius(s * 0.025f))
            drawRoundRect(Color(0xFF8D6E63).copy(alpha = 0.85f), Offset(c.x - w / 2 + s * 0.006f, c.y - s * 0.03f), Size(w - s * 0.012f, s * 0.016f), CornerRadius(s * 0.008f))
            drawArc(Color(0xFFF5F0E6), -90f, 180f, false, Offset(c.x + w / 2 - s * 0.012f, c.y - s * 0.015f), Size(s * 0.05f, s * 0.045f), style = Stroke(s * 0.011f))
            // Steam: two slow curls.
            for (k in 0..1) {
                val t = (loop + k * 0.5f) % 1f
                val x0 = c.x - w * 0.18f + k * w * 0.36f
                drawPath(Path().apply {
                    moveTo(x0, c.y - s * 0.04f)
                    cubicTo(x0 + s * 0.02f, c.y - s * 0.07f - t * s * 0.02f, x0 - s * 0.02f, c.y - s * 0.09f - t * s * 0.02f, x0, c.y - s * 0.12f - t * s * 0.02f)
                }, Color.White.copy(alpha = 0.75f * (1f - t * 0.5f)), style = Stroke(s * 0.006f, cap = StrokeCap.Round))
            }
        }
        "toy_lantern" -> scale(1.15f, Offset(cx - bw * 0.6f, ground)) {
            val c = Offset(cx - bw * 0.6f, ground - s * 0.07f)
            val glow = 0.55f + 0.2f * sin(loop * 2 * PI).toFloat()
            drawCircle(Color(0xFFFFE082).copy(alpha = 0.22f * glow), s * 0.11f, c)
            drawRoundRect(Color(0xFF6D4C41), Offset(c.x - s * 0.04f, c.y + s * 0.045f), Size(s * 0.08f, s * 0.014f), CornerRadius(s * 0.005f))
            drawRoundRect(Color(0xFFFFD54F).copy(alpha = glow), Offset(c.x - s * 0.032f, c.y - s * 0.035f), Size(s * 0.064f, s * 0.08f), CornerRadius(s * 0.012f))
            drawRoundRect(Color(0xFF6D4C41), Offset(c.x - s * 0.032f, c.y - s * 0.035f), Size(s * 0.064f, s * 0.08f), CornerRadius(s * 0.012f), style = Stroke(s * 0.006f))
            drawRoundRect(Color(0xFF6D4C41), Offset(c.x - s * 0.036f, c.y - s * 0.045f), Size(s * 0.072f, s * 0.014f), CornerRadius(s * 0.005f))
            drawArc(Color(0xFF6D4C41), 180f, 180f, false, Offset(c.x - s * 0.022f, c.y - s * 0.07f), Size(s * 0.044f, s * 0.05f), style = Stroke(s * 0.006f))
            drawCircle(Color.White.copy(alpha = 0.8f * glow), s * 0.012f, Offset(c.x, c.y + s * 0.005f))
        }
        "toy_pillplush" -> scale(1.0f, Offset(cx - bw * 0.6f, ground)) {
            val c = Offset(cx - bw * 0.6f, ground - s * 0.06f)
            rotate(-25f, c) {
                drawRoundRect(Color.White, c - Offset(s * 0.1f, s * 0.05f), Size(s * 0.2f, s * 0.1f), CornerRadius(s * 0.05f))
                drawPath(Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(c - Offset(s * 0.1f, s * 0.05f), Size(s * 0.1f, s * 0.1f)), topLeft = CornerRadius(s * 0.05f), bottomLeft = CornerRadius(s * 0.05f)))
                }, Color(0xFFFF7A6B))
                drawRoundRect(Color(0xFFB0BEC5), c - Offset(s * 0.1f, s * 0.05f), Size(s * 0.2f, s * 0.1f), CornerRadius(s * 0.05f), style = Stroke(s * 0.005f))
            }
            drawCircle(Ink, s * 0.008f, c + Offset(-s * 0.025f, -s * 0.0f))
            drawCircle(Ink, s * 0.008f, c + Offset(s * 0.02f, -s * 0.02f))
            drawArc(Ink, 20f, 140f, false, c + Offset(-s * 0.015f, -s * 0.005f), Size(s * 0.03f, s * 0.025f), style = Stroke(s * 0.005f))
        }
        "toy_butterfly" -> {
            val a = loop * 2 * PI
            val c = Offset(cx + (cos(a) * bw * 0.65f).toFloat(), cy - bh * 0.55f + (sin(a * 2) * bh * 0.12f).toFloat())
            scale(1.8f, c) { drawButterfly(c, s, a) }
        }
        "toy_trophy" -> {
            val x = cx - bw * 0.62f
            val gold = Color(0xFFFFC107)
            val dark = Color(0xFFFFA000)
            drawRect(Color(0xFF8D6E63), Offset(x - s * 0.06f, ground - s * 0.035f), Size(s * 0.12f, s * 0.035f))
            drawRect(dark, Offset(x - s * 0.012f, ground - s * 0.09f), Size(s * 0.024f, s * 0.06f))
            drawPath(Path().apply {
                moveTo(x - s * 0.07f, ground - s * 0.22f)
                lineTo(x + s * 0.07f, ground - s * 0.22f)
                quadraticTo(x + s * 0.07f, ground - s * 0.09f, x, ground - s * 0.085f)
                quadraticTo(x - s * 0.07f, ground - s * 0.09f, x - s * 0.07f, ground - s * 0.22f)
                close()
            }, gold)
            drawArc(dark, 270f, 180f, false, Offset(x + s * 0.045f, ground - s * 0.21f), Size(s * 0.06f, s * 0.07f), style = Stroke(s * 0.01f))
            drawArc(dark, 90f, 180f, false, Offset(x - s * 0.105f, ground - s * 0.21f), Size(s * 0.06f, s * 0.07f), style = Stroke(s * 0.01f))
            drawStar(Offset(x, ground - s * 0.16f), s * 0.025f, Color(0xFFFFF8E1), 5, 0.45f)
            val shine = (sin(loop * 2 * PI).toFloat() + 1) / 2
            drawStar(Offset(x + s * 0.06f, ground - s * 0.25f), s * 0.012f * (0.5f + shine), Color.White.copy(alpha = shine), 4, 0.35f)
        }
        "toy_fishbowl" -> scale(1.0f, Offset(cx - bw * 0.62f, ground)) {
            val c = Offset(cx - bw * 0.62f, ground - s * 0.09f)
            val r = s * 0.1f
            drawCircle(Color(0xFFB3E5FC).copy(alpha = 0.7f), r, c)
            drawRect(Color(0xFF81D4FA).copy(alpha = 0.6f), Offset(c.x - r * 0.95f, c.y - r * 0.2f), Size(r * 1.9f, r * 0.9f))
            drawCircle(Color(0xFF90A4AE), r, c, style = Stroke(s * 0.006f))
            val fishX = c.x + (sin(loop * 2 * PI) * r * 0.4f).toFloat()
            drawOval(Color(0xFFFF9800), Offset(fishX - r * 0.3f, c.y + r * 0.05f), Size(r * 0.6f, r * 0.35f))
            drawPath(Path().apply { moveTo(fishX + r * 0.25f, c.y + r * 0.22f); lineTo(fishX + r * 0.5f, c.y + r * 0.05f); lineTo(fishX + r * 0.5f, c.y + r * 0.4f); close() }, Color(0xFFF57C00))
            drawCircle(Ink, r * 0.05f, Offset(fishX - r * 0.15f, c.y + r * 0.18f))
            drawRoundRect(Color(0xFF8D6E63), Offset(c.x - r * 0.7f, c.y + r * 0.85f), Size(r * 1.4f, r * 0.25f), CornerRadius(r * 0.1f))
        }
        else -> drawToyExtra(id, PetGeo(cx, cy, bw, bh, s), loop)
    }
}


private fun DrawScope.drawButterfly(c: Offset, s: Float, a: Double) {
    val flap = 0.6f + 0.4f * kotlin.math.abs(sin(a * 6)).toFloat()
    for (side in listOf(-1f, 1f)) {
        drawOval(Color(0xFFAB47BC), Offset(c.x + if (side < 0) -s * 0.05f * flap else 0f, c.y - s * 0.04f), Size(s * 0.05f * flap, s * 0.045f))
        drawOval(Color(0xFFFFB74D), Offset(c.x + if (side < 0) -s * 0.035f * flap else 0f, c.y), Size(s * 0.035f * flap, s * 0.03f))
    }
    drawLine(Ink, c + Offset(0f, -s * 0.04f), c + Offset(0f, s * 0.03f), s * 0.008f, StrokeCap.Round)
}

private fun DrawScope.drawEffect(id: String, cx: Float, cy: Float, bw: Float, bh: Float, s: Float, loop: Float) {
    when (id) {
        "fx_clovers" -> for (i in 0 until 5) {
            val t = (loop + i / 5f) % 1f
            val a = sin(t * PI).toFloat()
            val c = Offset(cx + bw * (-0.7f + i * 0.35f) + sin(t * 2 * PI).toFloat() * s * 0.02f, cy + bh * 0.3f - t * bh * 1.2f)
            val r = s * 0.012f
            for (k in 0 until 4) {
                val ang = k * PI / 2 + t * 2
                drawCircle(Color(0xFF43A047).copy(alpha = a), r, c + Offset((cos(ang) * r).toFloat(), (sin(ang) * r).toFloat()))
            }
            drawCircle(Color(0xFF2E7D32).copy(alpha = a), r * 0.5f, c)
        }
        "fx_sparkles" -> {
            listOf(-0.6f to -0.6f, 0.62f to -0.5f, -0.7f to 0.1f, 0.68f to 0.2f, 0.1f to -0.95f, -0.3f to -0.85f).forEachIndexed { i, (x, y) ->
                val t = (loop + i / 6f) % 1f
                val a = sin(t * PI).toFloat()
                drawStar(Offset(cx + bw * x, cy + bh * y), s * (0.012f + 0.02f * a), Color(0xFFFFF176).copy(alpha = a), 4, 0.35f)
            }
        }
        "fx_hearts" -> {
            for (i in 0 until 5) {
                val t = (loop + i / 5f) % 1f
                val x = cx + bw * (-0.7f + i * 0.35f) + sin(t * 2 * PI).toFloat() * s * 0.02f
                drawHeart(Offset(x, cy + bh * 0.3f - t * bh * 1.2f), s * 0.025f, Color(0xFFFF5C7A).copy(alpha = sin(t * PI).toFloat()))
            }
        }
        "fx_bubbles" -> {
            for (i in 0 until 7) {
                val t = (loop + i / 7f) % 1f
                val x = cx + bw * (-0.75f + (i * 0.25f)) + sin(t * 4 * PI).toFloat() * s * 0.015f
                val c = Offset(x, cy + bh * 0.4f - t * bh * 1.3f)
                val r = s * (0.015f + (i % 3) * 0.008f)
                drawCircle(Color(0xFFB3E5FC).copy(alpha = 0.25f * sin(t * PI).toFloat()), r, c)
                drawCircle(Color.White.copy(alpha = 0.8f * sin(t * PI).toFloat()), r, c, style = Stroke(s * 0.004f))
            }
        }
        "fx_fireflies" -> {
            for (i in 0 until 9) {
                val t = (loop + i / 9f) % 1f
                val x = cx + bw * (-0.85f + i * 0.21f) + sin((t * 2 + i * 0.3f) * PI).toFloat() * s * 0.04f
                val y = cy - bh * (0.2f + (i % 3) * 0.3f) + cos((t * 2 + i) * PI).toFloat() * s * 0.03f
                val glow = 0.35f + 0.65f * sin(t * PI).toFloat()
                drawCircle(Color(0xFFFFF176).copy(alpha = 0.25f * glow), s * 0.03f, Offset(x, y))
                drawCircle(Color(0xFFFFF59D).copy(alpha = glow), s * 0.009f, Offset(x, y))
            }
        }
        "fx_confetti" -> {
            val colors = listOf(Color(0xFFFF5252), Color(0xFFFFD740), Color(0xFF69F0AE), Color(0xFF40C4FF), Color(0xFFE040FB))
            for (i in 0 until 14) {
                val t = (loop + i / 14f) % 1f
                val x = cx + bw * (-0.9f + (i * 0.137f)) + sin((t + i) * 2 * PI).toFloat() * s * 0.02f
                val y = cy - bh * 1.0f + t * bh * 1.5f
                rotate(t * 360f + i * 40f, Offset(x, y)) {
                    drawRect(colors[i % colors.size], Offset(x - s * 0.008f, y - s * 0.004f), Size(s * 0.016f, s * 0.008f))
                }
            }
        }
        else -> drawEffectExtra(id, PetGeo(cx, cy, bw, bh, s), loop)
    }
}

/** A small preview of an item: the item on a neutral pet (or the scene itself for backgrounds). */
@Composable
fun ItemPreview(itemId: String, slot: String, modifier: Modifier = Modifier) {
    val equipped = buildMap {
        put("COLOR", if (slot == "COLOR") itemId else "color_mint")
        if (slot != "COLOR" && slot != "BACKGROUND") put(slot, itemId)
        if (slot == "BACKGROUND") put("BACKGROUND", itemId)
    }
    Canvas(modifier) {
        if (slot == "BACKGROUND") drawBackground(itemId)
        if (slot == "EFFECT") drawBackground("bg_night")
        val zoom = when (slot) {
            "HAT", "GLASSES" -> 1.25f
            "FACE" -> 1.45f
            "FEET" -> 1.35f
            "TOY", "EFFECT", "BACK" -> 0.85f
            else -> 1f
        }
        val shiftY = when (slot) {
            "HAT" -> size.height * 0.12f
            "GLASSES" -> size.height * 0.02f
            "FACE" -> size.height * 0.03f
            "FEET" -> -size.height * 0.16f
            else -> 0f
        }
        translate(0f, shiftY) {
            scale(zoom, Offset(size.width / 2, size.height / 2)) {
                drawPet(PetMood.CONTENT, equipped, 0.5f, 0f, 0.3f, 1f)
            }
        }
    }
}

/** Test hooks: draw a background or the pet onto any canvas. */
internal object PetDrawing {
    fun DrawScope.background(id: String?, time: com.medipote.app.domain.TimeOfDay) = drawBackground(id, time)
}

internal fun drawPetForTest(scope: DrawScope) = with(scope) { drawPet(PetMood.HAPPY, mapOf("COLOR" to "color_mint"), 0.5f, 0f, 0.3f, 1f) }

/** Test hook: the pet with [equipped], at rest, on any canvas. */
internal fun DrawScope.drawPetForPreview(equipped: Map<String, String>, mood: PetMood = PetMood.CONTENT, stage: Stage = Stage.BUD) {
    drawBackground(equipped["BACKGROUND"])
    drawPet(mood, equipped, 0.5f, 0f, 0.3f, 1f, stage = stage)
}
