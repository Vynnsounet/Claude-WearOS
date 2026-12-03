package app.readyin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.readyin.data.PdfParser
import app.readyin.model.Block
import app.readyin.model.Kind
import app.readyin.model.Tokenizer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PdfAndFlowTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    /** A tiny hand-written two-page PDF (Helvetica text only; PDFBox rebuilds the xref table). */
    private fun pdf(pages: List<List<String>>): ByteArray {
        val objs = ArrayList<String>()
        val kids = pages.indices.joinToString(" ") { "${4 + it * 2} 0 R" }
        objs.add("<< /Type /Catalog /Pages 2 0 R >>")
        objs.add("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>")
        objs.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
        pages.forEachIndexed { i, lines ->
            val stream = "BT /F1 12 Tf 14 TL 50 750 Td " + lines.joinToString(" T* ") { "(${it.replace("(", "\\(").replace(")", "\\)")}) Tj" } + " ET"
            objs.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents ${5 + i * 2} 0 R /Resources << /Font << /F1 3 0 R >> >> >>")
            objs.add("<< /Length ${stream.length} >>\nstream\n$stream\nendstream")
        }
        val sb = StringBuilder("%PDF-1.4\n")
        objs.forEachIndexed { i, o -> sb.append("${i + 1} 0 obj\n$o\nendobj\n") }
        sb.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\n%%EOF\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    @Test fun pdfTextKeepsRealPageNumbers() {
        val f = File(ctx.cacheDir, "t.pdf").apply {
            writeBytes(pdf(listOf(
                listOf("The first page starts here and it runs on", "across two wrapped lines of text.", "", "", "A second paragraph on page one."),
                listOf("Page two begins with new words and", "keeps going until the very end."),
            )))
        }
        val book = PdfParser.parse(ctx, f, "t", File(ctx.cacheDir, "pdfimg"))
        val paras = book.blocks.filterIsInstance<Block.Para>()
        assertEquals(listOf(1, 1, 2), paras.map { it.page })
        assertEquals("The first page starts here and it runs on across two wrapped lines of text.", paras[0].text)
        val plan = Tokenizer.build(book)
        assertTrue(plan.realPages)
        assertEquals(2, plan.pageCount)
        assertEquals(2, plan.tokens.last().page)
    }

    @Test fun openingABookFromTheShelfRestoresProgress() {
        val vm = AppViewModel(ctx)
        vm.library.appFolder.listFiles()?.forEach { it.delete() }
        File(vm.library.appFolder, "Story.txt").writeText("CHAPTER ONE\n\n" + "It was a quiet evening. ".repeat(40) + "\n\nCHAPTER TWO\n\n" + "Another day began. ".repeat(40))
        vm.refresh()
        waitFor { vm.books.value.isNotEmpty() }
        val entry = vm.books.value.single()
        assertEquals("Story", entry.title)
        vm.open(entry)
        waitFor { vm.session.value != null }
        val s = vm.session.value!!
        assertEquals(listOf("CHAPTER ONE", "CHAPTER TWO"), s.plan.sections.map { it.title })
        s.controller.seek(s.plan.sections[1].tokenIndex + 5)
        s.controller.pause() // saves
        vm.close()
        assertTrue(vm.books.value.single().progress > 0.4f)
        vm.open(vm.books.value.single())
        waitFor { vm.session.value != null }
        assertEquals(s.plan.sections[1].tokenIndex + 5, vm.session.value!!.controller.index)
        assertNotNull(vm.session.value!!.plan.tokens.firstOrNull { it.kind == Kind.SECTION })
    }

    private fun waitFor(cond: () -> Boolean) {
        repeat(200) { if (cond()) return; Thread.sleep(25); ShadowLooper.idleMainLooper() }
        assertTrue("timed out", cond())
    }
}
