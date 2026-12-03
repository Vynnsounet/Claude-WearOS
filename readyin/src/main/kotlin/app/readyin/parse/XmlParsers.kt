package app.readyin.parse

import app.readyin.model.Block
import app.readyin.model.ImageSource
import app.readyin.model.ParsedBook
import app.readyin.model.UnsupportedBookException
import java.io.File
import java.util.zip.ZipFile
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

object Fb2Parser {
    fun parse(xmlText: String, fallbackTitle: String): ParsedBook {
        val doc = Jsoup.parse(xmlText, "", Parser.xmlParser())
        val binaries = HashMap<String, ByteArray>()
        doc.getElementsByTag("binary").forEach { b ->
            val id = b.attr("id")
            if (id.isNotEmpty()) DataUri.decode("data:;base64," + b.text().filter { !it.isWhitespace() })?.let { binaries[id] = it }
        }
        val info = doc.getElementsByTag("title-info").firstOrNull()
        val title = info?.getElementsByTag("book-title")?.firstOrNull()?.text()?.collapse().orEmpty().ifEmpty { fallbackTitle }
        val author = info?.getElementsByTag("author")?.firstOrNull()?.let { a ->
            listOf("first-name", "middle-name", "last-name").mapNotNull { a.getElementsByTag(it).firstOrNull()?.text()?.collapse() }
                .filter { it.isNotEmpty() }.joinToString(" ")
        }.orEmpty()
        val coverId = info?.getElementsByTag("coverpage")?.firstOrNull()?.getElementsByTag("image")?.firstOrNull()
            ?.let { imageId(it) }

        val blocks = ArrayList<Block>()
        val body = doc.getElementsByTag("body").firstOrNull { it.attr("name") != "notes" } ?: doc.getElementsByTag("body").firstOrNull()
        body?.let { section(it, 1, blocks) }
        val images = object : ImageSource { override fun read(ref: String) = binaries[ref] }
        return ParsedBook(title, author, blocks, coverId, images)
    }

    private fun imageId(el: Element) = (el.attr("l:href").ifEmpty { el.attr("xlink:href") }.ifEmpty { el.attr("href") }).removePrefix("#")

    private fun section(el: Element, depth: Int, out: MutableList<Block>) {
        for (child in el.children()) {
            when (child.normalName()) {
                "section" -> section(child, depth + 1, out)
                "title" -> {
                    val text = child.children().filter { it.normalName() == "p" }.map { it.text().collapse() }.filter { it.isNotEmpty() }
                    if (text.isNotEmpty()) out.add(Block.Section(if (depth <= 2) 0 else 1, text.first(), text))
                }
                "p", "v", "text-author", "subtitle", "cite", "epigraph", "poem", "stanza" -> {
                    if (child.children().any { it.normalName() in setOf("p", "v", "stanza") }) section(child, depth, out)
                    else child.text().collapse().takeIf { it.isNotEmpty() }?.let { out.add(Block.Para(it)) }
                }
                "image" -> imageId(child).takeIf { it.isNotEmpty() }?.let { out.add(Block.Img(it, child.attr("alt"))) }
                "empty-line" -> out.add(Block.Rule)
            }
        }
    }
}

/** Shared by DOCX and ODT: both are zips of XML with embedded media. */
object DocxParser {
    fun parse(file: File, fallbackTitle: String): ParsedBook {
        val zip = try { ZipFile(file) } catch (e: Exception) { throw UnsupportedBookException("Not a valid DOCX file", e) }
        val images = ZipImages(zip)
        val docBytes = images.bytes("word/document.xml") ?: run { zip.close(); throw UnsupportedBookException("DOCX has no body") }
        val rels = images.bytes("word/_rels/document.xml.rels")?.let { b ->
            Jsoup.parse(b.inputStream(), null, "", Parser.xmlParser()).getElementsByTag("Relationship")
                .associate { it.attr("Id") to normalizePath("word/", it.attr("Target")) }
        }.orEmpty()
        val title = images.bytes("docProps/core.xml")?.let {
            Jsoup.parse(it.inputStream(), null, "", Parser.xmlParser()).getElementsByTag("dc:title").firstOrNull()?.text()?.collapse()
        }.orEmpty().ifEmpty { fallbackTitle }

        val doc = Jsoup.parse(docBytes.inputStream(), null, "", Parser.xmlParser())
        val blocks = ArrayList<Block>()
        for (p in doc.getElementsByTag("w:p")) {
            val style = p.getElementsByTag("w:pStyle").firstOrNull()?.attr("w:val").orEmpty()
            val text = p.getElementsByTag("w:t").joinToString("") { it.wholeText() }.collapse()
            val rank = Regex("^(?:Heading|Titre|Überschrift|Title)\\s*(\\d?)$", RegexOption.IGNORE_CASE).matchEntire(style)
                ?.let { it.groupValues[1].toIntOrNull() ?: 1 }
            if (rank != null && text.isNotEmpty()) blocks.add(Block.Section(0, text, listOf(text), rank = rank))
            else if (text.isNotEmpty()) blocks.add(Block.Para(text))
            for (blip in p.getElementsByTag("a:blip")) {
                rels[blip.attr("r:embed")]?.takeIf { images.size(it) > 1200 }?.let { blocks.add(Block.Img(it)) }
            }
        }
        return ParsedBook(title, "", HeadingLeveler.apply(blocks), null, images)
    }
}

object OdtParser {
    fun parse(file: File, fallbackTitle: String): ParsedBook {
        val zip = try { ZipFile(file) } catch (e: Exception) { throw UnsupportedBookException("Not a valid ODT file", e) }
        val images = ZipImages(zip)
        val content = images.bytes("content.xml") ?: run { zip.close(); throw UnsupportedBookException("ODT has no content") }
        val doc = Jsoup.parse(content.inputStream(), null, "", Parser.xmlParser())
        val title = images.bytes("meta.xml")?.let {
            Jsoup.parse(it.inputStream(), null, "", Parser.xmlParser()).getElementsByTag("dc:title").firstOrNull()?.text()?.collapse()
        }.orEmpty().ifEmpty { fallbackTitle }
        val blocks = ArrayList<Block>()
        val root = doc.getElementsByTag("office:text").firstOrNull() ?: doc
        walk(root, blocks, images)
        return ParsedBook(title, "", HeadingLeveler.apply(blocks), null, images)
    }

    private fun walk(el: Element, out: MutableList<Block>, images: ZipImages) {
        for (c in el.children()) {
            when (c.tagName()) {
                "text:h" -> {
                    val t = c.text().collapse()
                    if (t.isNotEmpty()) out.add(Block.Section(0, t, listOf(t), rank = c.attr("text:outline-level").toIntOrNull() ?: 1))
                }
                "text:p" -> {
                    val t = c.text().collapse()
                    if (t.isNotEmpty()) out.add(Block.Para(t))
                    for (img in c.getElementsByTag("draw:image")) {
                        val href = img.attr("xlink:href")
                        if (href.isNotEmpty() && images.size(href) > 1200) out.add(Block.Img(href))
                    }
                }
                else -> walk(c, out, images)
            }
        }
    }
}
