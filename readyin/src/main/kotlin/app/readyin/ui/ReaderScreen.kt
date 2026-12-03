package app.readyin.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.readyin.AppViewModel
import app.readyin.R
import app.readyin.ReaderSession
import app.readyin.data.Settings
import app.readyin.model.Kind
import app.readyin.reader.Phase
import app.readyin.reader.ReaderState
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ReaderScreen(vm: AppViewModel, session: ReaderSession) {
    val settings by vm.settings.collectAsState()
    val state by session.controller.state.collectAsState()
    val colors = LocalReaderColors.current
    val controller = session.controller
    var sidebar by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var pageView by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { controller.pause() }

    // Screen on and, optionally, full-screen while words are flying.
    val view = LocalView.current
    val playing = state.playing
    DisposableEffect(playing, settings.keepScreenOn) {
        view.keepScreenOn = playing && settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(playing, settings.immersive, sidebar, showSettings) {
        val window = (view.context as? android.app.Activity)?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        if (ctl != null) {
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (playing && settings.immersive && !sidebar && !showSettings) ctl.hide(WindowInsetsCompat.Type.systemBars())
            else ctl.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { ctl?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    fun toggleSidebar() {
        if (!sidebar) controller.pause()
        sidebar = !sidebar
    }

    BackHandler {
        when {
            showSettings -> showSettings = false
            sidebar -> sidebar = false
            else -> vm.close()
        }
    }

    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = colors.bg, contentColor = colors.fg) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (wide) {
                AnimatedVisibility(sidebar, enter = slideInHorizontally { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut()) {
                    SidebarPanel(vm, session, state, settings, onClose = { sidebar = false }, modifier = Modifier.width(340.dp).fillMaxHeight())
                }
            }
            ReaderColumn(
                vm, session, state, settings,
                pageView = pageView, onPageView = { pageView = !pageView },
                onSidebar = ::toggleSidebar, onSettings = { controller.pause(); showSettings = true },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        if (!wide) {
            AnimatedVisibility(sidebar, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { sidebar = false },
                )
            }
            AnimatedVisibility(sidebar, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
                SidebarPanel(
                    vm, session, state, settings, onClose = { sidebar = false },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).width(minOf(340.dp, maxWidth * 0.88f)).fillMaxHeight(),
                )
            }
        }
    }
    }
    if (showSettings) SettingsSheet(vm, onDismiss = { showSettings = false })
}

@Composable
private fun ReaderColumn(
    vm: AppViewModel,
    session: ReaderSession,
    state: ReaderState,
    settings: Settings,
    pageView: Boolean,
    onPageView: () -> Unit,
    onSidebar: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = session.controller
    val plan = session.plan
    val chrome by androidx.compose.animation.core.animateFloatAsState(if (state.phase == Phase.PLAYING) 0.28f else 1f, tween(400), label = "chrome")
    val token = plan.tokens[state.index]
    val section = plan.sectionAt(state.index)

    Column(modifier) {
        // Top bar
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp).alpha(chrome), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.close() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(plan.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    section?.title.orEmpty(), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onPageView) {
                Icon(
                    if (pageView) Icons.Rounded.CenterFocusStrong else Icons.AutoMirrored.Rounded.MenuBook,
                    stringResource(if (pageView) R.string.word_view else R.string.page_view),
                )
            }
            IconButton(onSidebar) { Icon(Icons.Rounded.ViewSidebar, stringResource(R.string.sidebar_toggle)) }
            IconButton(onSettings) { Icon(Icons.Rounded.Tune, stringResource(R.string.settings)) }
        }

        // Stage
        if (pageView) PageView(session, state, settings, Modifier.weight(1f).fillMaxWidth()) else Box(
            Modifier.weight(1f).fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (state.phase == Phase.COUNTDOWN) controller.pause() else controller.toggle()
            },
            contentAlignment = Alignment.Center,
        ) {
            Stage(session, state, settings)
        }

        // Progress + controls
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp).alpha(chrome)) {
            ProgressBar(session, state)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ controller.previousSection() }) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.prev_chapter)) }
                IconButton({ controller.previousSentence() }) { Icon(Icons.Rounded.FastRewind, stringResource(R.string.prev_sentence)) }
                FilledIconButton(
                    { if (state.waitingForTap) controller.continueAfterImage() else controller.toggle() },
                    Modifier.size(68.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(
                        if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (state.playing) R.string.pause else R.string.play), Modifier.size(36.dp),
                    )
                }
                IconButton({ controller.nextSentence() }) { Icon(Icons.Rounded.FastForward, stringResource(R.string.next_sentence)) }
                IconButton({ controller.nextSection() }) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next_chapter)) }
            }
            Spacer(Modifier.height(10.dp))
            SpeedControl(settings.wpm) { w -> vm.updateSettings { copy(wpm = w.coerceIn(Settings.MIN_WPM, Settings.MAX_WPM)) } }
        }
    }
}

@Composable
private fun ProgressBar(session: ReaderSession, state: ReaderState) {
    val plan = session.plan
    val context = LocalContext.current
    var drag by remember { mutableFloatStateOf(-1f) }
    val shown = if (drag >= 0f) (drag * plan.lastIndex).roundToInt().coerceIn(0, plan.lastIndex) else state.index
    ThinSlider(
        value = if (drag >= 0f) drag else plan.progress(state.index),
        onValueChange = { drag = it },
        onValueChangeFinished = {
            if (drag >= 0f) session.controller.seek((drag * plan.lastIndex).roundToInt())
            drag = -1f
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val small = MaterialTheme.typography.labelMedium
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(R.string.page_short, plan.pageAt(shown), plan.pageCount), style = small, color = muted)
        Text("${(plan.progress(shown) * 100).roundToInt()}%", style = small, color = muted)
    }
}

@Composable
private fun SpeedControl(wpm: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onChange(wpm - Settings.WPM_STEP) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.slower)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.wpm_value, wpm), style = MaterialTheme.typography.titleMedium)
            ThinSlider(
                value = wpm.toFloat(), onValueChange = { onChange((it / Settings.WPM_STEP).roundToInt() * Settings.WPM_STEP) },
                valueRange = Settings.MIN_WPM.toFloat()..Settings.MAX_WPM.toFloat(),
            )
        }
        IconButton({ onChange(wpm + Settings.WPM_STEP) }) { Icon(Icons.Rounded.Add, stringResource(R.string.faster)) }
    }
}

private data class StageKey(val kind: Kind, val index: Int, val countdown: Boolean, val finished: Boolean)

@Composable
private fun Stage(session: ReaderSession, state: ReaderState, settings: Settings) {
    val plan = session.plan
    val token = plan.tokens[state.index]
    val key = StageKey(token.kind, if (token.kind == Kind.WORD) -1 else state.index, state.phase == Phase.COUNTDOWN, state.finished && !state.playing)
    AnimatedContent(
        targetState = key,
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
        label = "stage",
    ) { k ->
        when {
            k.finished -> FinishedView { session.controller.seek(0) }
            k.countdown -> CountdownView(session, state)
            k.kind == Kind.WORD -> WordView(session, state, settings)
            k.kind == Kind.SECTION -> SectionCard(session, state)
            k.kind == Kind.IMAGE -> ImageCard(session, state)
            else -> RuleCard(state)
        }
    }
}

@Composable
private fun WordView(session: ReaderSession, state: ReaderState, settings: Settings) {
    val plan = session.plan
    val token = plan.tokens[state.index]
    val colors = LocalReaderColors.current
    val palette = settings.highlight
    val ordinal = plan.wordsBefore[state.index]
    val pivotColor = Color(palette[ordinal % palette.size])
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        WordCanvas(
            token.text, token.pivot, pivotColor, fontFamilyOf(settings.font), 44f * settings.fontScale, settings.guides,
            Modifier.fillMaxWidth().height((44f * settings.fontScale * 3.4f).dp),
        )
        Spacer(Modifier.height(20.dp))
        Box(Modifier.height(110.dp).padding(horizontal = 28.dp), contentAlignment = Alignment.TopCenter) {
            if (!state.playing && settings.showContextWhenPaused) {
                val s = plan.sentenceText(state.index)
                if (s != null) {
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            append(s.text)
                            addStyle(androidx.compose.ui.text.SpanStyle(color = pivotColor, fontWeight = FontWeight.Bold), s.from, s.to)
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = fontFamilyOf(settings.font), lineHeight = 26.sp),
                        color = colors.muted, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (!state.playing) {
                Text(stringResource(R.string.tap_to_play), color = colors.muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun CountdownView(session: ReaderSession, state: ReaderState) {
    val plan = session.plan
    val colors = LocalReaderColors.current
    val sentence = plan.sentenceText(plan.tokens[state.index].sentenceStart)
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AnimatedContent(state.countdown, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) }, label = "count") { n ->
            Text(
                n.toString(), fontSize = 96.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { contentDescription = "$n" },
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.restarting), color = colors.muted, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        if (sentence != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                sentence.text, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, lineHeight = 26.sp),
                color = colors.fg.copy(alpha = 0.75f), textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionCard(session: ReaderSession, state: ReaderState) {
    val token = session.plan.tokens[state.index]
    val colors = LocalReaderColors.current
    val chapter = token.level == 0
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.width(48.dp).height(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.height(24.dp))
        token.lines.forEachIndexed { i, line ->
            Text(
                line, textAlign = TextAlign.Center,
                style = if (i == 0) (if (chapter) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium)
                else MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal),
                color = if (i == 0) colors.fg else colors.muted,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        HoldBar(state)
    }
}

@Composable
private fun HoldBar(state: ReaderState) {
    val colors = LocalReaderColors.current
    if (state.phase == Phase.PLAYING) {
        LinearProgressIndicator(
            progress = { 1f - state.holdLeft }, modifier = Modifier.width(120.dp).height(3.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary, trackColor = colors.guide, gapSize = 0.dp, drawStopIndicator = {},
        )
    }
}

@Composable
private fun RuleCard(state: ReaderState) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("*  *  *", fontSize = 40.sp, color = LocalReaderColors.current.muted, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
        Spacer(Modifier.height(16.dp))
        HoldBar(state)
    }
}

@Composable
private fun ImageCard(session: ReaderSession, state: ReaderState) {
    val token = session.plan.tokens[state.index]
    val bitmap = rememberBookImage(session, token.ref)
    val colors = LocalReaderColors.current
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            bitmap?.let {
                Image(it, token.text.ifEmpty { null }, Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Fit)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (token.text.isNotBlank()) Text(token.text, color = colors.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        Spacer(Modifier.height(6.dp))
        if (state.waitingForTap) {
            Button({ session.controller.continueAfterImage() }) { Text(stringResource(R.string.tap_to_continue)) }
        } else HoldBar(state)
    }
}

@Composable
private fun FinishedView(onRestart: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.the_end), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(20.dp))
        Button(onRestart) { Text(stringResource(R.string.read_again)) }
    }
}

@Composable
fun rememberBookImage(session: ReaderSession, ref: String?): ImageBitmap? {
    val bmp by produceState<ImageBitmap?>(null, ref) {
        value = null
        if (ref == null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = session.images?.read(ref) ?: return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    return bmp
}
