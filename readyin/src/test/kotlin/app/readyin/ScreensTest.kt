package app.readyin

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.readyin.data.Bookmark
import app.readyin.data.BookEntry
import app.readyin.data.ThemeMode
import app.readyin.model.Block
import app.readyin.model.ImageSource
import app.readyin.model.Kind
import app.readyin.model.ParsedBook
import app.readyin.model.Tokenizer
import app.readyin.reader.ReaderController
import app.readyin.ui.LibraryScreen
import app.readyin.ui.ReadyinTheme
import app.readyin.ui.ReaderScreen
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Renders the real screens with realistic content; PNGs land in readyin/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private val book = ParsedBook(
        "The Lighthouse Keeper", "Marie Delacroix",
        listOf(
            Block.Section(0, "Chapter One", listOf("Chapter One", "The Last Light")),
            Block.Para("The morning fog rolled in from the sea, thick and slow, and the old keeper climbed the stairs one last time. Every step was familiar: forty-two of them, worn smooth by decades of boots and patient hands."),
            Block.Para("At the top, the great lamp waited. He polished the brass until it shone, the way his father had taught him, and then he sat down to watch the horizon, where grey water met grey sky without a seam."),
            Block.Img("lighthouse", "The lighthouse at dawn"),
            Block.Para("Nobody would climb these stairs tomorrow. The automatic beacon had already been installed, a small white box that needed neither oil nor attention, and it blinked politely beside the lamp that had guided ships for a hundred years."),
            Block.Section(0, "Chapter Two", listOf("Chapter Two", "Letters from the Mainland")),
            Block.Para("A boat arrived at noon, carrying mail and a young engineer who spoke too quickly. “You must be glad,” he said, “to finally rest.” The keeper only smiled, and asked whether the tea was still hot."),
            Block.Section(1, "The engineer's questions"),
            Block.Para("There were many questions about the machine, and the keeper answered them all in his own time."),
        ) + (1..12).flatMap { n ->
            listOf(
                Block.Section(0, "Chapter ${n + 2}", listOf("Chapter ${n + 2}")),
                Block.Para("Filler text for chapter number $n so that the book has a realistic length for the sidebar to scroll through and the progress to move."),
            )
        },
    )

    private fun lighthouseImage(): ImageSource = object : ImageSource {
        override fun read(ref: String): ByteArray {
            val bmp = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 600f, AColor.rgb(244, 190, 140), AColor.rgb(60, 90, 130), Shader.TileMode.CLAMP) }
            c.drawRect(0f, 0f, 900f, 600f, p)
            val tower = Paint().apply { color = AColor.rgb(245, 240, 230) }
            c.drawRect(420f, 220f, 480f, 520f, tower)
            c.drawRect(405f, 190f, 495f, 225f, Paint().apply { color = AColor.rgb(200, 50, 50) })
            c.drawRect(0f, 520f, 900f, 600f, Paint().apply { color = AColor.rgb(30, 50, 80) })
            return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
    }

    private fun session(vm: AppViewModel, start: Int, wpm: Int = 300): ReaderSession {
        val plan = Tokenizer.build(book)
        vm.updateSettings { copy(wpm = wpm) }
        val entry = BookEntry("t1", android.net.Uri.parse("file:///t.epub"), "t.epub", "epub", 1, 1, book.title, book.author)
        val controller = ReaderController(plan, CoroutineScope(SupervisorJob() + Dispatchers.Main), start, { vm.settings.value.toConfig() })
        val bms = MutableStateFlow(listOf(Bookmark(plan.tokens.indexOfFirst { it.text == "Nobody" }, "Nobody would climb these stairs tomorrow.", 0)))
        return ReaderSession(entry, plan, controller, lighthouseImage(), bms)
    }

    private fun shot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun reader(vm: AppViewModel, s: ReaderSession, theme: ThemeMode = ThemeMode.PAPER) {
        vm.updateSettings { copy(theme = theme) }
        compose.setContent { ReadyinTheme(theme) { ReaderScreen(vm, s) } }
        compose.waitForIdle()
    }

    @Test fun readerWordPaused() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        s.controller.seek(s.plan.tokens.indexOfFirst { it.text == "familiar:" })
        reader(vm, s)
        shot("reader_word")
        compose.onNodeWithContentDescription("Play").assertIsDisplayed()
    }

    @Test fun readerLongWordAndColorCycle() {
        val vm = AppViewModel(app)
        vm.updateSettings { copy(highlight = listOf(0xFFD93A3A.toInt(), 0xFF3E8EF7.toInt()), fontScale = 1.3f) }
        val s = session(vm, 0)
        s.controller.seek(s.plan.tokens.indexOfFirst { it.text == "forty-two" })
        reader(vm, s, ThemeMode.NIGHT)
        shot("reader_word_night")
    }

    @Test fun readerChapterCard() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        reader(vm, s)
        shot("reader_chapter")
        compose.onNodeWithText("The Last Light").assertIsDisplayed()
    }

    @Test fun readerImageCard() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        s.controller.seek(s.plan.tokens.indexOfFirst { it.kind == Kind.IMAGE })
        reader(vm, s)
        repeat(20) { Thread.sleep(50); ShadowLooper.idleMainLooper(); compose.waitForIdle() }
        shot("reader_image")
    }

    @Test fun readerCountdown() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        s.controller.seek(s.plan.tokens.indexOfFirst { it.text == "familiar:" })
        reader(vm, s)
        s.controller.play()
        ShadowLooper.idleMainLooper(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
        compose.waitForIdle()
        shot("reader_countdown")
        s.controller.stop()
    }

    @Test fun readerSidebar() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        s.controller.seek(s.plan.tokens.indexOfFirst { it.text == "questions" })
        reader(vm, s)
        compose.onNodeWithContentDescription("Show or hide the sidebar").performClick()
        compose.waitForIdle()
        shot("reader_sidebar")
        compose.onNodeWithText("Page 1 of", substring = true).assertIsDisplayed()
    }

    @Test fun readerPageView() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        s.controller.seek(s.plan.tokens.indexOfFirst { it.text == "familiar:" })
        reader(vm, s)
        compose.onNodeWithContentDescription("Page view").performClick()
        repeat(20) { Thread.sleep(50); ShadowLooper.idleMainLooper(); compose.waitForIdle() }
        shot("reader_pageview")
        compose.onNodeWithContentDescription("Word view").assertIsDisplayed()
    }

    @Test fun readerSettings() {
        val vm = AppViewModel(app)
        val s = session(vm, 0)
        reader(vm, s)
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
        shot("reader_settings")
    }

    @Test fun library() {
        File(vm0().library.appFolder, "x").delete()
        TestBooks.epub(java.nio.file.Files.createTempDirectory("e").toFile()).copyTo(File(vm0().library.appFolder, "The Lighthouse Keeper.epub"), overwrite = true)
        File(vm0().library.appFolder, "Notes.txt").writeText("Hello there.\n\nSome notes.")
        val vm = AppViewModel(app)
        compose.setContent { ReadyinTheme(ThemeMode.PAPER) { LibraryScreen(vm) } }
        ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        compose.waitForIdle()
        Thread.sleep(500); ShadowLooper.idleMainLooper(); compose.waitForIdle()
        shot("library")
    }

    @Test fun libraryEmpty() {
        val vm = AppViewModel(app)
        vm0().library.appFolder.listFiles()?.forEach { it.delete() }
        compose.setContent { ReadyinTheme(ThemeMode.PAPER) { LibraryScreen(vm) } }
        compose.waitForIdle()
        shot("library_empty")
    }

    private fun vm0() = AppViewModel(app)
}
