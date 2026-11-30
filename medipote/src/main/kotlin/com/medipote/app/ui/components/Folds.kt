package com.medipote.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The sections the person folded, and how to fold or open one: provided once by the app, so the choice is remembered. */
class Folds(val closed: Set<String>, val toggle: (String) -> Unit)

val LocalFolds = compositionLocalOf<Folds?> { null }

/** Whether the section [key] is open, and how to flip it. Without the app around (a preview), it is a plain remembered state. */
@Composable
fun rememberFold(key: String, defaultOpen: Boolean = true): Pair<Boolean, () -> Unit> {
    val folds = LocalFolds.current
    var local by rememberSaveable(key) { mutableStateOf(defaultOpen) }
    return if (folds != null) (key !in folds.closed) to { folds.toggle(key) } else local to { local = !local }
}

/** A text is long enough to move behind an (i) once it is more than a line or so. Warnings (⚠️) always stay in the open. */
fun isLongHint(text: String?): Boolean = text != null && text.length > 48 && !text.contains("⚠")

/** The title of a foldable section: a tap folds or opens it, an optional (i) explains it. */
@Composable
fun FoldHeader(title: String, open: Boolean, onToggle: () -> Unit, info: String? = null, infoTitle: String = title, modifier: Modifier = Modifier, header: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Replier $title" else "Ouvrir $title", onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { header() }
        if (info != null) InfoButton(infoTitle, info)
        Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A titled section that folds, remembering whether it was left open. */
@Composable
fun Fold(key: String, title: String, modifier: Modifier = Modifier, info: String? = null, defaultOpen: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val (open, toggle) = rememberFold(key, defaultOpen)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FoldHeader(title, open, toggle, info) { Text(title, style = MaterialTheme.typography.titleMedium) }
        AnimatedVisibility(open) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }
    }
}
