package app.readyin.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.readyin.R
import app.readyin.ReaderSession
import app.readyin.data.Settings
import app.readyin.model.Kind
import app.readyin.model.ReadingPlan
import app.readyin.reader.Phase
import app.readyin.reader.ReaderState
import kotlinx.coroutines.launch

private sealed interface PageItem {
    /** Words are consecutive tokens starting at [firstToken]; [offsets] are their positions in [text]. */
    class Para(val firstToken: Int, val text: String, val offsets: IntArray) : PageItem
    class Heading(val token: Int, val lines: List<String>, val level: Int) : PageItem
    class Pic(val token: Int, val ref: String?, val caption: String) : PageItem
    class Rule(val token: Int) : PageItem
}

private fun buildPage(plan: ReadingPlan, page: Int): List<PageItem> {
    val items = ArrayList<PageItem>()
    val from = plan.pageStart(page)
    val to = plan.pageStart(page + 1)
    var first = -1
    val sb = StringBuilder()
    val offsets = ArrayList<Int>()
    fun flush() {
        if (first >= 0) items.add(PageItem.Para(first, sb.toString(), offsets.toIntArray()))
        first = -1; sb.setLength(0); offsets.clear()
    }
    for (i in from until to) {
        val t = plan.tokens[i]
        when (t.kind) {
            Kind.WORD -> {
                if (t.newParagraph) flush()
                if (first < 0) first = i else sb.append(' ')
                offsets.add(sb.length)
                sb.append(t.text)
            }
            Kind.SECTION -> { flush(); items.add(PageItem.Heading(i, t.lines, t.level)) }
            Kind.IMAGE -> { flush(); items.add(PageItem.Pic(i, t.ref, t.text)) }
            Kind.RULE -> { flush(); items.add(PageItem.Rule(i)) }
        }
    }
    flush()
    return items
}

/** The book as pages: swipe through them; the sentence being read is highlighted and followed. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PageView(session: ReaderSession, state: ReaderState, settings: Settings, modifier: Modifier = Modifier) {
    val plan = session.plan
    val colors = LocalReaderColors.current
    val scope = rememberCoroutineScope()
    val current = (plan.pageAt(state.index) - 1).coerceIn(0, plan.pageCount - 1)
    val pager = rememberPagerState(initialPage = current) { plan.pageCount }
    LaunchedEffect(current) { if (pager.currentPage != current) pager.animateScrollToPage(current) }

    Box(modifier) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { it }) { p ->
            PageSheet(session, state, settings, page = p + 1, isCurrent = p == current)
        }
        if (pager.currentPage != current && !pager.isScrollInProgress) {
            AssistChip(
                onClick = { scope.launch { pager.animateScrollToPage(current) } },
                label = { Text(stringResource(R.string.back_to_position)) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.primary, labelColor = MaterialTheme.colorScheme.onPrimary),
            )
        }
        if (state.phase == Phase.COUNTDOWN) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 22.dp, vertical = 6.dp)) {
                Text("${state.countdown}", color = MaterialTheme.colorScheme.onPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PageSheet(session: ReaderSession, state: ReaderState, settings: Settings, page: Int, isCurrent: Boolean) {
    val plan = session.plan
    val colors = LocalReaderColors.current
    val items = remember(plan, page) { buildPage(plan, page) }
    val listState = rememberLazyListState()
    val family = fontFamilyOf(settings.font)
    val fontSize = (18f * settings.fontScale).sp

    val sStart = plan.tokens[state.index].sentenceStart
    val sEnd = remember(state.index) { plan.sentenceEnd(state.index) }

    // Keep the sentence being read in view.
    if (isCurrent) {
        val target = items.indexOfFirst {
            when (it) {
                is PageItem.Para -> state.index in it.firstToken until it.firstToken + it.offsets.size
                is PageItem.Heading -> it.token == state.index
                is PageItem.Pic -> it.token == state.index
                is PageItem.Rule -> it.token == state.index
            }
        }
        var first by remember { mutableStateOf(true) }
        LaunchedEffect(target, state.index / 6) {
            if (target >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                if (first) listState.scrollToItem(target) else listState.animateScrollToItem(target)
            }
            first = false
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = listState,
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(items.size) { n ->
                when (val it = items[n]) {
                    is PageItem.Para -> ParaText(session, it, state, if (isCurrent) sStart else -1, sEnd, family, fontSize)
                    is PageItem.Heading -> {
                        val here = isCurrent && it.token == state.index
                        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp).then(if (here) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(8.dp)) else Modifier).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            it.lines.forEachIndexed { i, line ->
                                Text(
                                    line, textAlign = TextAlign.Center, fontFamily = family,
                                    style = if (i == 0) (if (it.level == 0) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge) else MaterialTheme.typography.titleMedium,
                                    color = if (i == 0) colors.fg else colors.muted,
                                )
                            }
                        }
                    }
                    is PageItem.Pic -> {
                        val here = isCurrent && it.token == state.index
                        val bmp = rememberBookImage(session, it.ref)
                        Column(Modifier.fillMaxWidth().then(if (here) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(10.dp)) else Modifier).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            bmp?.let { b -> Image(b, it.caption.ifEmpty { null }, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.FillWidth) }
                            if (it.caption.isNotBlank()) Text(it.caption, color = colors.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    is PageItem.Rule -> Text("*  *  *", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = colors.muted, fontSize = 22.sp)
                }
            }
        }
        Text(
            "$page / ${plan.pageCount}", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.muted,
        )
    }
}

@Composable
private fun ParaText(
    session: ReaderSession,
    para: PageItem.Para,
    state: ReaderState,
    sentenceStart: Int,
    sentenceEnd: Int,
    family: androidx.compose.ui.text.font.FontFamily,
    fontSize: androidx.compose.ui.unit.TextUnit,
) {
    val colors = LocalReaderColors.current
    val primary = MaterialTheme.colorScheme.primary
    val count = para.offsets.size
    val lastToken = para.firstToken + count - 1
    val highlighted = sentenceStart >= 0 && sentenceStart <= lastToken && sentenceEnd >= para.firstToken
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val text = remember(para, highlighted, if (highlighted) sentenceStart else 0, if (highlighted) sentenceEnd else 0, if (highlighted) state.index else 0, primary) {
        buildAnnotatedString {
            append(para.text)
            if (highlighted) {
                val a = (maxOf(sentenceStart, para.firstToken) - para.firstToken)
                val b = (minOf(sentenceEnd, lastToken) - para.firstToken)
                val from = para.offsets[a]
                val to = if (b + 1 < count) para.offsets[b + 1] - 1 else para.text.length
                addStyle(SpanStyle(background = primary.copy(alpha = 0.2f)), from, to)
                val w = state.index - para.firstToken
                if (w in 0 until count) {
                    val end = if (w + 1 < count) para.offsets[w + 1] - 1 else para.text.length
                    addStyle(SpanStyle(color = primary, fontWeight = FontWeight.Bold), para.offsets[w], end)
                }
            }
        }
    }
    Text(
        text,
        Modifier.fillMaxWidth().pointerInput(para) {
            detectTapGestures { pos ->
                val off = layout?.getOffsetForPosition(pos) ?: return@detectTapGestures
                var k = para.offsets.indexOfLast { it <= off }
                if (k < 0) k = 0
                session.controller.seek(para.firstToken + k)
            }
        },
        onTextLayout = { layout = it },
        fontFamily = family, fontSize = fontSize, lineHeight = fontSize * 1.55f, color = colors.fg,
    )
}
