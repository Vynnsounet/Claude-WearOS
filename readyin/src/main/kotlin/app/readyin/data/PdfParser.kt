package app.readyin.data

import android.content.Context
import android.graphics.Bitmap
import app.readyin.model.Block
import app.readyin.model.ImageSource
import app.readyin.model.ParsedBook
import app.readyin.model.UnsupportedBookException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/** PDF text (with real page numbers, outline chapters and embedded pictures) through PDFBox. */
object PdfParser {
    private const val MAX_IMAGES = 200
    private const val PARAGRAPH = "\u0001"

    fun parse(context: Context, file: File, fallbackTitle: String, cacheDir: File): ParsedBook {
        PDFBoxResourceLoader.init(context.applicationContext)
        val doc = try { PDDocument.load(file) } catch (e: Exception) {
            throw UnsupportedBookException("Could not open this PDF (it may be encrypted or damaged)", e)
        }
        doc.use {
            val pageCount = doc.numberOfPages
            val outline = outlineByPage(doc)
            val stripper = PDFTextStripper().apply { sortByPosition = false; paragraphEnd = PARAGRAPH }
            cacheDir.mkdirs()
            val blocks = ArrayList<Block>()
            var chars = 0
            var imageCount = 0
            for (p in 1..pageCount) {
                outline[p - 1]?.forEach { blocks.add(Block.Section(if (it.second == 0) 0 else 1, it.first)) }
                stripper.startPage = p
                stripper.endPage = p
                val text = runCatching { stripper.getText(doc) }.getOrDefault("")
                for (para in paragraphs(text)) { blocks.add(Block.Para(para, page = p)); chars += para.length }
                if (imageCount < MAX_IMAGES) {
                    for (ref in pageImages(doc.getPage(p - 1), File(cacheDir, "p$p"))) {
                        blocks.add(Block.Img(ref, page = p)); imageCount++
                    }
                }
            }
            if (chars < 40) throw UnsupportedBookException("This PDF has no selectable text (scanned pages need OCR)")
            val info = doc.documentInformation
            val title = info?.title?.collapse().orEmpty().ifEmpty { fallbackTitle }
            val images = object : ImageSource {
                override fun read(ref: String): ByteArray? =
                    File(ref).takeIf { it.exists() && it.path.startsWith(cacheDir.path) }?.readBytes()
            }
            return ParsedBook(title, info?.author?.collapse().orEmpty(), blocks, null, images)
        }
    }

    private fun String.collapse() = replace(Regex("\\s+"), " ").trim()

    /** page index -> (title, depth) pairs from the document outline (bookmarks). */
    private fun outlineByPage(doc: PDDocument): Map<Int, List<Pair<String, Int>>> {
        val out = HashMap<Int, MutableList<Pair<String, Int>>>()
        val root = doc.documentCatalog?.documentOutline ?: return out
        fun walk(item: PDOutlineItem?, depth: Int) {
            var it = item
            while (it != null) {
                val title = it.title?.collapse().orEmpty()
                val page = runCatching { it!!.findDestinationPage(doc) }.getOrNull()
                val idx = page?.let { pg -> doc.pages.indexOf(pg) } ?: -1
                if (title.isNotEmpty() && idx >= 0 && depth < 2) out.getOrPut(idx) { mutableListOf() }.add(title to depth)
                walk(it.firstChild, depth + 1)
                it = it.nextSibling
            }
        }
        runCatching { walk(root.firstChild, 0) }
        return out
    }

    /** Rebuilds paragraphs from the hard-wrapped lines of one page. */
    internal fun paragraphs(pageText: String): List<String> {
        val lines = pageText.replace("\r", "").replace(PARAGRAPH, "\n\n").split('\n').map { it.trim() }
        val longest = lines.maxOfOrNull { it.length } ?: 0
        val out = ArrayList<String>()
        val cur = StringBuilder()
        fun flush() { if (cur.isNotBlank()) out.add(cur.toString().collapse()); cur.setLength(0) }
        for (line in lines) {
            if (line.isEmpty()) { flush(); continue }
            if (line.all { it.isDigit() } && line.length <= 4) continue // bare page numbers
            if (cur.endsWith("-") && line.firstOrNull()?.isLowerCase() == true) cur.setLength(cur.length - 1)
            else if (cur.isNotEmpty()) cur.append(' ')
            cur.append(line)
            val endsSentence = line.last() in ".!?:…»”\"" && line.length < longest * 0.7
            if (endsSentence) flush()
        }
        flush()
        return out
    }

    private fun pageImages(page: PDPage, base: File): List<String> {
        val refs = ArrayList<String>()
        val res = page.resources ?: return refs
        var n = 0
        for (name in res.xObjectNames) {
            val x = runCatching { res.getXObject(name) }.getOrNull()
            if (x !is PDImageXObject || x.width < 200 || x.height < 200) continue
            val bmp = runCatching { x.image }.getOrNull() ?: continue
            val f = File(base.path + "_${n++}.jpg")
            runCatching {
                val scale = minOf(1f, 1600f / maxOf(bmp.width, bmp.height))
                val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                if (out !== bmp) out.recycle()
                refs.add(f.path)
            }
            bmp.recycle()
        }
        return refs
    }
}
