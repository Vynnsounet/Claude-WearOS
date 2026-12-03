package app.readyin

import app.readyin.model.Block
import app.readyin.model.ParsedBook
import app.readyin.model.Tokenizer
import app.readyin.reader.Phase
import app.readyin.reader.ReaderConfig
import app.readyin.reader.ReaderController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControllerTest {
    private val book = ParsedBook(
        "Book", "Me",
        listOf(
            Block.Section(0, "One"),
            Block.Para("Alpha beta gamma. Delta epsilon zeta eta."),
            Block.Img("pic.png"),
            Block.Para("Theta iota."),
        ),
    )
    private val plan = Tokenizer.build(book)
    private val cfg = ReaderConfig(wpm = 600, pacing = 0f, countdownSeconds = 3, chapterPauseSeconds = 2f, imagePauseSeconds = 0)

    private fun TestScope.controller(start: Int = 0, saved: MutableList<Int> = mutableListOf(), c: () -> ReaderConfig = { cfg }) =
        ReaderController(plan, this, start, c, { saved.add(it) }, clock = { currentTime })

    private fun idx(word: String) = plan.tokens.indexOfFirst { it.text.trim('.', ',', '!', '?') == word }.also { check(it >= 0) }

    @Test fun countdownThenPlaysAtConfiguredSpeed() = runTest {
        val c = controller()
        c.play()
        runCurrent()
        assertEquals(Phase.COUNTDOWN, c.state.value.phase)
        assertEquals(3, c.state.value.countdown)
        advanceTimeBy(2001); assertEquals(1, c.state.value.countdown)
        advanceTimeBy(1000)
        assertEquals(Phase.PLAYING, c.state.value.phase)
        c.pause()
    }

    @Test fun cardsHoldForChapterPause() = runTest {
        val c = controller(c = { cfg.copy(countdownSeconds = 0) })
        c.play(); runCurrent()
        assertEquals(0, c.state.value.index) // title card
        advanceTimeBy(1990); assertEquals(0, c.state.value.index)
        advanceTimeBy(20); assertEquals(1, c.state.value.index) // first word after 2 s
        c.pause()
    }

    @Test fun userPauseRestartsAtSentenceStart() = runTest {
        val saved = mutableListOf<Int>()
        val c = controller(c = { cfg.copy(countdownSeconds = 3) }, saved = saved)
        c.seek(idx("zeta")); c.play()
        advanceTimeBy(3000 + 400)   // countdown, then a few words
        c.pause()
        assertFalse(c.state.value.playing)
        val before = c.state.value.index
        assertTrue(before >= idx("zeta"))
        c.play(); runCurrent()
        assertEquals(idx("Delta"), c.state.value.index) // back to the start of the sentence
        assertEquals(Phase.COUNTDOWN, c.state.value.phase)
        c.pause()
        assertTrue(saved.isNotEmpty())
    }

    @Test fun imageWaitsForTapThenCountsDown() = runTest {
        val c = controller(idx("eta"), c = { cfg.copy(countdownSeconds = 1) })
        c.seek(idx("eta")); c.play()
        advanceTimeBy(1000 + 2000)
        assertTrue(c.state.value.waitingForTap)
        assertEquals(plan.tokens.indexOfFirst { it.ref != null }, c.state.value.index)
        assertFalse(c.state.value.playing)
        c.continueAfterImage(); runCurrent()
        assertEquals(Phase.COUNTDOWN, c.state.value.phase)
        advanceTimeBy(1100)
        assertEquals(Phase.PLAYING, c.state.value.phase)
        assertEquals(idx("Theta"), c.state.value.index)
        advanceTimeBy(1000)
        assertTrue(c.state.value.finished)
    }

    @Test fun timedImagePauseContinuesByItself() = runTest {
        val c = controller(c = { cfg.copy(countdownSeconds = 0, imagePauseSeconds = 3, chapterPauseSeconds = 0f) })
        c.seek(idx("eta")); c.play()
        advanceTimeBy(700)
        assertEquals(plan.tokens.indexOfFirst { it.ref != null }, c.state.value.index)
        assertTrue(c.state.value.playing)
        advanceTimeBy(2750) // the 3 s picture pause ends at ~3.4 s
        assertEquals(idx("Theta"), c.state.value.index)
        c.pause()
    }

    @Test fun speedChangesApplyImmediatelyAndSentenceNavigation() = runTest {
        var wpm = 60 // one word per second
        val c = controller(c = { cfg.copy(wpm = wpm, countdownSeconds = 0, chapterPauseSeconds = 0f) })
        c.play(); runCurrent()
        assertEquals(idx("Alpha"), c.state.value.index)
        advanceTimeBy(1500)
        assertEquals(idx("beta"), c.state.value.index)
        wpm = 1200 // fast now: the rest of the paragraph flies by and stops at the picture
        advanceTimeBy(2000)
        assertTrue(c.state.value.waitingForTap)
        c.pause()
        c.seek(idx("Alpha")); c.nextSentence()
        assertEquals(idx("Delta"), c.state.value.index)
        c.previousSentence()
        assertEquals(idx("Alpha"), c.state.value.index)
    }

    @Test fun sectionJumps() = runTest {
        val c = controller()
        c.seek(plan.lastIndex); c.previousSection()
        assertEquals(0, c.state.value.index)
    }
}
