package app.readyin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.readyin.AppViewModel
import app.readyin.R
import app.readyin.ReaderSession
import app.readyin.data.Settings
import app.readyin.model.Kind
import app.readyin.reader.ReaderState
import java.text.NumberFormat
import kotlin.math.roundToInt

/** "Where exactly am I": page, chapter, progress, time left, the surrounding text, bookmarks and chapters. */
@Composable
fun SidebarPanel(
    vm: AppViewModel,
    session: ReaderSession,
    state: ReaderState,
    settings: Settings,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = session.plan
    val colors = LocalReaderColors.current
    val context = LocalContext.current
    val bookmarks by session.bookmarks.collectAsState()
    val current = plan.tokens[state.index].section
    val chapters = remember(plan) { plan.sections.withIndex().toList() }
    val listState = rememberLazyListState()
    val headerItems = 1 + maxOf(1, bookmarks.size) + 1

    // Open with the current chapter in view.
    LaunchedEffect(Unit) { listState.scrollToItem((headerItems + current - 2).coerceAtLeast(0)) }

    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 6.dp)) {
                    Text(plan.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (plan.author.isNotBlank()) Text(plan.author, style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 1)
                }
                IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
            }
            PositionCard(session, state, settings)
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                SectionLabel(stringResource(R.string.here_you_are))
                val ex = remember(state.index / 8) { plan.excerpt(state.index, 12, 18) }
                if (plan.tokens[state.index].kind == Kind.WORD) {
                    Text(
                        buildAnnotatedString {
                            append(ex.text)
                            addStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold), ex.from, ex.to)
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif, lineHeight = 22.sp),
                        maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(plan.tokens[state.index].text.replace('\n', ' '), style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 3)
                }
            }
            androidx.compose.material3.TextButton({ vm.addBookmark() }, Modifier.padding(horizontal = 10.dp)) {
                Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_bookmark))
            }
            HorizontalDivider(color = colors.guide)
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            item {
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 2.dp)) { SectionLabel(stringResource(R.string.bookmarks)) }
            }
            if (bookmarks.isEmpty()) {
                item { Text(stringResource(R.string.no_bookmarks), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = colors.muted, style = MaterialTheme.typography.bodySmall) }
            } else {
                items(bookmarks, key = { it.index }) { b ->
                    Row(
                        Modifier.fillMaxWidth().clickable { session.controller.seek(b.index) }.padding(start = 20.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text("p. ${plan.pageAt(b.index)} · ${(plan.progress(b.index) * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                            Text(b.snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton({ vm.removeBookmark(b) }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete), Modifier.padding(4.dp)) }
                    }
                }
            }
            item {
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)) { SectionLabel(stringResource(R.string.chapters)) }
            }
            itemsIndexed(chapters, key = { _, c -> c.index }) { _, (i, s) ->
                val here = i == current
                Row(
                    Modifier.fillMaxWidth().clickable { session.controller.jumpToSection(i) }
                        .background(if (here) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
                        .padding(start = if (s.level == 0) 20.dp else 36.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(3.dp).height(18.dp).clip(CircleShape).background(if (here) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        s.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = if (s.level == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (here) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (s.level == 0 || here) MaterialTheme.colorScheme.onSurface else colors.muted,
                    )
                    Text("${s.page}", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                }
            }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalReaderColors.current.muted, letterSpacing = 1.2.sp)

@Composable
private fun PositionCard(session: ReaderSession, state: ReaderState, settings: Settings) {
    val plan = session.plan
    val context = LocalContext.current
    val colors = LocalReaderColors.current
    val nf = remember { NumberFormat.getIntegerInstance() }
    val chapterNumber = plan.sections.take(plan.tokens[state.index].section + 1).count { it.level == 0 }
    val chapterTotal = plan.sections.count { it.level == 0 }
    val secs = plan.secondsLeft(state.index, settings.wpm, settings.pacing)
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(colors.bg).padding(16.dp),
    ) {
        Text(stringResource(R.string.page_of, plan.pageAt(state.index), plan.pageCount), style = MaterialTheme.typography.headlineSmall)
        if (!plan.realPages) Text(stringResource(R.string.pages_estimated), style = MaterialTheme.typography.labelSmall, color = colors.muted)
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { plan.progress(state.index) }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary, trackColor = colors.guide, gapSize = 0.dp, drawStopIndicator = {},
        )
        Spacer(Modifier.height(10.dp))
        val small = MaterialTheme.typography.bodySmall
        if (chapterTotal > 1 && chapterNumber > 0) Text(stringResource(R.string.chapter_n_of, chapterNumber, chapterTotal), style = small)
        Text(
            stringResource(R.string.words_read, nf.format(plan.wordsBefore[state.index]), nf.format(plan.wordCount)) +
                "  ·  ${(plan.progress(state.index) * 100).roundToInt()}%",
            style = small, color = colors.muted,
        )
        Text(stringResource(R.string.time_left, formatDuration(context, secs)), style = small, color = colors.muted)
    }
}
