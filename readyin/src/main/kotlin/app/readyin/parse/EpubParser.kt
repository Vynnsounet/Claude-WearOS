package app.readyin.parse

import app.readyin.model.Block
import app.readyin.model.ImageSource
import app.readyin.model.ParsedBook
import app.readyin.model.UnsupportedBookException
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/** Zip-backed image access shared by EPUB, DOCX and ODT. */
internal class ZipImages(private val zip: ZipFile) : ImageSource {
    private val byLower = HashMap<String, String>()

    init {
        zip.entries().asSequence().forEach { byLower[it.name.lowercase()] = it.name }
    }

    fun entryName(path: String): String? = if (zip.getEntry(path) != null) path else byLower[path.lowercase()]

    fun size(path: String): Long = entryName(path)?.let { zip.getEntry(it)?.size } ?: -1

    fun bytes(path: String): ByteArray? {
        val name = entryName(path) ?: return null
        val entry = zip.getEntry(name) ?: return null
        return zip.getInputStream(entry).use { it.readBytes() }
    }

    override fun read(ref: String): ByteArray? {
        if (ref.startsWith("data:")) return DataUri.decode(ref)
        return bytes(ref)
    }

    override fun close() = runCatching { zip.close() }.let { }
}

internal object DataUri {
    fun decode(uri: String): ByteArray? {
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        val payload = uri.substring(comma + 1)
        return runCatching {
            if (uri.substring(0, comma).contains(";base64")) java.util.Base64.getMimeDecoder().decode(payload)
            else URLDecoder.decode(payload, "UTF-8").toByteArray()
        }.getOrNull()
    }
}

internal fun normalizePath(base: String, href: String): String {
    val clean = href.substringBefore('#').substringBefore('?')
    val decoded = runCatching { URLDecoder.decode(clean.replace("+", "%2B"), "UTF-8") }.getOrDefault(clean)
    val parts = ArrayList<String>()
    val full = if (decoded.startsWith("/")) decoded.removePrefix("/") else base + decoded
    for (p in full.split('/')) {
        when (p) {
            "", "." -> Unit
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else -> parts.add(p)
        }
    }
    return parts.joinToString("/")
}

object EpubParser {
    private class TocEntry(val title: String, val path: String, val fragment: String?, val depth: Int)

    fun parse(file: File, fallbackTitle: String): ParsedBook {
        val zip = try { ZipFile(file) } catch (e: Exception) {
            throw UnsupportedBookException("Not a valid EPUB archive", e)
        }
        try {
            return parseZip(zip, fallbackTitle)
        } catch (e: Exception) {
            zip.close()
            throw if (e is UnsupportedBookException) e else UnsupportedBookException("Could not read this EPUB", e)
        }
    }

    /** Title, author and cover only: used by the library without reading the whole book. */
    fun metadata(file: File): Triple<String?, String?, ByteArray?> {
        ZipFile(file).use { zip ->
            val images = ZipImages(zip)
            val opfPath = findOpf(images) ?: return Triple(null, null, null)
            val opf = xml(images.bytes(opfPath) ?: return Triple(null, null, null))
            val base = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val manifest = manifest(opf, base)
            val cover = coverPath(opf, manifest)?.let { images.bytes(it) }
            return Triple(
                opf.getElementsByTag("dc:title").firstOrNull()?.text()?.collapse()?.ifEmpty { null },
                opf.getElementsByTag("dc:creator").firstOrNull()?.text()?.collapse()?.ifEmpty { null },
                cover,
            )
        }
    }

    private fun xml(bytes: ByteArray): Document = Jsoup.parse(bytes.inputStream(), null, "", Parser.xmlParser())

    private fun findOpf(images: ZipImages): String? {
        val container = images.bytes("META-INF/container.xml")
        if (container != null) {
            xml(container).getElementsByTag("rootfile").firstOrNull()?.attr("full-path")?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        return null
    }

    private class Item(val id: String, val path: String, val type: String, val props: String)

    private fun manifest(opf: Document, base: String): Map<String, Item> =
        opf.select("manifest > item").associate {
            val id = it.attr("id")
            id to Item(id, normalizePath(base, it.attr("href")), it.attr("media-type"), it.attr("properties"))
        }

    private fun coverPath(opf: Document, manifest: Map<String, Item>): String? {
        manifest.values.firstOrNull { "cover-image" in it.props.split(' ') }?.let { return it.path }
        val id = opf.select("meta[name=cover]").firstOrNull()?.attr("content")
        return id?.let { manifest[it]?.path }
    }

    private fun parseZip(zip: ZipFile, fallbackTitle: String): ParsedBook {
        val images = ZipImages(zip)
        val opfPath = findOpf(images) ?: throw UnsupportedBookException("EPUB has no package document")
        val opf = xml(images.bytes(opfPath) ?: throw UnsupportedBookException("EPUB package document is missing"))
        val base = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val manifest = manifest(opf, base)

        val spine = opf.select("spine > itemref").filter { !it.attr("linear").equals("no", true) }
            .mapNotNull { manifest[it.attr("idref")] }
        if (spine.isEmpty()) throw UnsupportedBookException("EPUB has no readable content")

        val toc = readToc(opf, manifest, images)
        val tocByDoc = toc.groupBy { it.path }
        val navPaths = manifest.values.filter { "nav" in it.props.split(' ') }.map { it.path }.toSet()

        fun resolveImage(docDir: String): (String) -> String? = { src ->
            if (src.startsWith("data:")) src else {
                val p = normalizePath(docDir, src)
                if (images.size(p) in 0..1200) null else images.entryName(p)
            }
        }

        val blocks = ArrayList<Block>()
        for (item in spine) {
            if (item.path in navPaths) continue
            val bytes = images.bytes(item.path) ?: continue
            val docDir = item.path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val doc = Jsoup.parse(bytes.inputStream(), null, "")
            val entries = tocByDoc[item.path].orEmpty()
            val leading = entries.filter { it.fragment == null }.map { it.section() }
            val anchors = entries.filter { it.fragment != null }.associate { it.fragment!! to it.section() }
            val walker = HtmlWalker(resolveImage(docDir), anchors)
            walker.walk(doc.body() ?: doc, leading)
            blocks.addAll(walker.out)
        }

        val title = opf.getElementsByTag("dc:title").firstOrNull()?.text()?.collapse().orEmpty().ifEmpty { fallbackTitle }
        val author = opf.getElementsByTag("dc:creator").joinToString(", ") { it.text().collapse() }
        return ParsedBook(title, author, HeadingLeveler.apply(blocks), coverPath(opf, manifest), images)
    }

    private fun TocEntry.section() = Block.Section(if (depth == 0) 0 else 1, title.collapse())

    private fun readToc(opf: Document, manifest: Map<String, Item>, images: ZipImages): List<TocEntry> {
        // EPUB 3 navigation document first, then the EPUB 2 NCX.
        manifest.values.firstOrNull { "nav" in it.props.split(' ') }?.let { nav ->
            images.bytes(nav.path)?.let { bytes ->
                val doc = Jsoup.parse(bytes.inputStream(), null, "")
                val dir = nav.path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                val navEl = doc.select("nav").firstOrNull { it.attr("epub:type").contains("toc") } ?: doc.select("nav").firstOrNull()
                val list = navEl?.let { navList(it, dir, 0) }.orEmpty()
                if (list.isNotEmpty()) return list
            }
        }
        val ncxId = opf.select("spine").firstOrNull()?.attr("toc").orEmpty()
        val ncx = manifest[ncxId] ?: manifest.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
        if (ncx != null) {
            images.bytes(ncx.path)?.let { bytes ->
                val doc = xml(bytes)
                val dir = ncx.path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                val out = ArrayList<TocEntry>()
                doc.select("navMap").firstOrNull()?.children()?.filter { it.normalName() == "navpoint" }
                    ?.forEach { ncxPoint(it, dir, 0, out) }
                if (out.isNotEmpty()) return out
            }
        }
        return emptyList()
    }

    private fun navList(parent: Element, dir: String, depth: Int): List<TocEntry> {
        val out = ArrayList<TocEntry>()
        for (ol in parent.children().filter { it.normalName() == "ol" }) {
            for (li in ol.children().filter { it.normalName() == "li" }) {
                val a = li.children().firstOrNull { it.normalName() == "a" }
                val label = (a ?: li.children().firstOrNull { it.normalName() == "span" })?.text()?.collapse().orEmpty()
                val href = a?.attr("href").orEmpty()
                if (href.isNotEmpty() && label.isNotEmpty()) {
                    out.add(TocEntry(label, normalizePath(dir, href), href.substringAfter('#', "").ifEmpty { null }, depth))
                }
                out.addAll(navList(li, dir, depth + 1))
            }
        }
        return out
    }

    private fun ncxPoint(point: Element, dir: String, depth: Int, out: MutableList<TocEntry>) {
        val label = point.children().firstOrNull { it.normalName() == "navlabel" }?.text()?.collapse().orEmpty()
        val src = point.children().firstOrNull { it.normalName() == "content" }?.attr("src").orEmpty()
        if (label.isNotEmpty() && src.isNotEmpty()) {
            out.add(TocEntry(label, normalizePath(dir, src), src.substringAfter('#', "").ifEmpty { null }, depth))
        }
        point.children().filter { it.normalName() == "navpoint" }.forEach { ncxPoint(it, dir, depth + 1, out) }
    }
}
