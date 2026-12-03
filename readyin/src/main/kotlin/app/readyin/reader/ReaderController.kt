package app.readyin.reader

import app.readyin.model.Kind
import app.readyin.model.ReadingPlan
import kotlin.math.max
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Timing knobs; read on every step so changes apply instantly. */
data class ReaderConfig(
    val wpm: Int = 300,
    /** 0 = flat rhythm, 1 = full pauses on punctuation and long words. */
    val pacing: Float = 1f,
    /** Seconds counted down before playback restarts after a user pause. */
    val countdownSeconds: Int = 3,
    val chapterPauseSeconds: Float = 4f,
    val sectionPauseSeconds: Float = 2f,
    val rulePauseSeconds: Float = 1f,
    /** 0 = wait for a tap; otherwise seconds an image stays on screen. */
    val imagePauseSeconds: Int = 0,
)

enum class Phase { PAUSED, COUNTDOWN, PLAYING }

data class ReaderState(
    val index: Int = 0,
    val phase: Phase = Phase.PAUSED,
    val countdown: Int = 0,
    /** Remaining share (1 → 0) of a timed card (chapter, section, image). */
    val holdLeft: Float = 0f,
    /** An image is on screen and waits for the reader. */
    val waitingForTap: Boolean = false,
    val finished: Boolean = false,
) {
    val playing: Boolean get() = phase != Phase.PAUSED
}

/**
 * Plays a [ReadingPlan]: one token at a time, pausing on cards, restarting at the start of the
 * sentence after a user pause, with a countdown first.
 */
class ReaderController(
    private val plan: ReadingPlan,
    private val scope: CoroutineScope,
    startIndex: Int = 0,
    private val config: () -> ReaderConfig,
    private val onSave: (Int) -> Unit = {},
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val _state = MutableStateFlow(ReaderState(index = startIndex.coerceIn(0, plan.lastIndex)))
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private var job: Job? = null
    private var lastSave = 0L

    val index: Int get() = _state.value.index

    // ---- user actions -------------------------------------------------------------------

    fun toggle() = if (_state.value.playing) pause() else play()

    /** Starts (or resumes) reading: back to the start of the sentence, 3 s countdown, then go. */
    fun play() {
        val s = _state.value
        if (s.playing) return
        if (s.waitingForTap) { continueAfterImage(); return }
        val from = plan.tokens[if (s.finished) 0 else s.index].sentenceStart
        launchRun(from, countdown = config().countdownSeconds)
    }

    fun pause() {
        job?.cancel(); job = null
        _state.update { it.copy(phase = Phase.PAUSED, countdown = 0, holdLeft = 0f) }
        save()
    }

    /** The reader acknowledges the picture: carry on after the usual countdown. */
    fun continueAfterImage() {
        val i = _state.value.index
        if (i >= plan.lastIndex) { _state.update { it.copy(waitingForTap = false, finished = true) }; return }
        _state.update { it.copy(waitingForTap = false) }
        launchRun(i + 1, countdown = config().countdownSeconds)
    }

    /** Jumps to [i]. While playing it keeps playing from there without a countdown. */
    fun seek(i: Int) {
        val target = i.coerceIn(0, plan.lastIndex)
        val wasPlaying = _state.value.phase == Phase.PLAYING
        job?.cancel(); job = null
        _state.update { ReaderState(index = target, phase = Phase.PAUSED) }
        if (wasPlaying) launchRun(target, countdown = 0) else save()
    }

    fun nextSentence() = plan.nextSentence(index)?.let { seek(it) }
    fun previousSentence() = seek(plan.previousSentence(index))

    fun jumpToSection(section: Int) {
        plan.sections.getOrNull(section)?.let { seek(it.tokenIndex) }
    }

    fun nextSection() {
        val next = plan.sections.indexOfFirst { it.tokenIndex > index && it.level == 0 }
        if (next >= 0) jumpToSection(next)
    }

    fun previousSection() {
        val cur = plan.sections.getOrNull(plan.tokens[index].section)
        val target = if (cur != null && index - cur.tokenIndex > 8) plan.tokens[index].section
        else plan.sections.indexOfLast { it.tokenIndex < (cur?.tokenIndex ?: 0) && it.level == 0 }
        if (target >= 0) jumpToSection(target) else seek(0)
    }

    fun stop() { job?.cancel(); job = null; save() }

    // ---- engine -------------------------------------------------------------------------

    private fun launchRun(from: Int, countdown: Int) {
        job?.cancel()
        job = scope.launch {
            _state.value = ReaderState(index = from, phase = if (countdown > 0) Phase.COUNTDOWN else Phase.PLAYING, countdown = countdown)
            for (n in countdown downTo 1) {
                _state.update { it.copy(phase = Phase.COUNTDOWN, countdown = n) }
                delay(1000)
            }
            _state.update { it.copy(phase = Phase.PLAYING, countdown = 0) }
            run(from, warmup = countdown > 0)
        }
    }

    private suspend fun run(from: Int, warmup: Boolean) {
        var i = from
        var warm = if (warmup) WARMUP_WORDS else 0
        var due = clock()
        while (scope.isActive) {
            val t = plan.tokens[i]
            when (t.kind) {
                Kind.WORD -> {
                    val cfg = config()
                    val base = 60_000.0 / max(1, cfg.wpm)
                    var factor = 1.0 + cfg.pacing * t.weight
                    if (warm > 0) { factor *= 1.0 + 0.7 * warm / WARMUP_WORDS; warm-- }
                    due += (base * factor).roundToLong()
                    sleepUntil(due)
                }
                Kind.SECTION -> {
                    val cfg = config()
                    hold(if (t.level == 0) cfg.chapterPauseSeconds else cfg.sectionPauseSeconds)
                    due = clock(); warm = WARMUP_WORDS / 2
                }
                Kind.RULE -> { hold(config().rulePauseSeconds); due = clock() }
                Kind.IMAGE -> {
                    val secs = config().imagePauseSeconds
                    if (secs <= 0) {
                        job = null
                        _state.update { it.copy(phase = Phase.PAUSED, waitingForTap = true, holdLeft = 0f) }
                        save()
                        return
                    }
                    hold(secs.toFloat()); due = clock(); warm = WARMUP_WORDS / 2
                }
            }
            if (i >= plan.lastIndex) {
                job = null
                _state.update { it.copy(phase = Phase.PAUSED, finished = true, holdLeft = 0f) }
                save()
                return
            }
            i++
            _state.update { it.copy(index = i, holdLeft = 0f) }
            if (clock() - lastSave > SAVE_EVERY_MS) save()
        }
    }

    private suspend fun sleepUntil(due: Long) {
        val wait = due - clock()
        if (wait > 0) delay(wait) else if (wait < -250) { /* fell behind (GC, background): do not burst */ }
    }

    private suspend fun hold(seconds: Float) {
        if (seconds <= 0f) return
        val total = (seconds * 1000).toLong()
        val start = clock()
        while (true) {
            val elapsed = clock() - start
            if (elapsed >= total) break
            _state.update { it.copy(holdLeft = 1f - elapsed.toFloat() / total) }
            delay(minOf(50L, total - elapsed))
        }
        _state.update { it.copy(holdLeft = 0f) }
    }

    private fun save() {
        lastSave = clock()
        onSave(_state.value.index)
    }

    companion object {
        const val WARMUP_WORDS = 8
        private const val SAVE_EVERY_MS = 4000L
    }
}
