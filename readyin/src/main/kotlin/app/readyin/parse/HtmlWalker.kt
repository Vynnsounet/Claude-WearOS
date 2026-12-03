package app.readyin.parse

import app.readyin.model.Block
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Walks an HTML/XHTML tree and appends paragraphs, headings, images and scene breaks to [out].
 * [anchors] maps element ids to chapter markers (the EPUB table of contents).
 */
internal class HtmlWalker(
    private val resolveImage: (String) -> String?,
    private val anchors: Map<String, Block.Section> = emptyMap(),
) {
    val out = ArrayList<Block>()
    private val buf = StringBuilder()

    private val skip = setOf("script", "style", "head", "noscript", "template", "rt", "rp", "title", "nav", "iframe", "audio", "video", "object")
    private val blocky = setOf(
        "p", "div", "section", "article", "aside", "header", "footer", "main", "blockquote", "ul", "ol", "li",
        "dl", "dt", "dd", "table", "tr", "td", "th", "caption", "pre", "figure", "figcaption", "body", "html",
        "details", "summary", "address", "center", "tbody", "thead", "tfoot", "form", "fieldset",
    )
    private val headings = mapOf("h1" to 1, "h2" to 2, "h3" to 3, "h4" to 4, "h5" to 5, "h6" to 6)

    fun walk(root: Element, leading: List<Block.Section> = emptyList()) {
        leading.forEach { out.add(it) }
        visit(root)
        flush()
    }

    private fun flush() {
        if (buf.isEmpty()) return
        val text = buf.toString().collapse()
        buf.setLength(0)
        if (text.isNotEmpty()) out.add(Block.Para(text))
    }

    private fun image(el: Element) {
        val src = el.attr("src").ifEmpty { el.attr("xlink:href") }.ifEmpty { el.attr("href") }
        if (src.isBlank()) return
        val w = el.attr("width").toIntOrNull()
        val h = el.attr("height").toIntOrNull()
        if ((w != null && w in 1..48) || (h != null && h in 1..48)) return
        val ref = resolveImage(src) ?: return
        flush()
        out.add(Block.Img(ref, el.attr("alt").collapse()))
    }

    private fun visit(node: Node) {
        when (node) {
            is TextNode -> buf.append(node.wholeText)
            is Element -> element(node)
            else -> node.childNodes().forEach { visit(it) }
        }
    }

    private fun element(el: Element) {
        val id = el.id()
        if (id.isNotEmpty()) anchors[id]?.let { flush(); out.add(it) }
        val tag = el.normalName()
        when {
            tag in skip -> Unit
            tag == "br" -> buf.append(' ')
            tag == "img" || tag == "image" -> image(el)
            tag == "hr" -> { flush(); out.add(Block.Rule) }
            tag == "sup" || tag == "sub" -> {
                val t = el.text().trim()
                // Footnote markers ("1", "[2]", "*") would only interrupt the flow.
                if (!(t.length <= 4 && t.all { it.isDigit() || it in "[]*†‡()" })) el.childNodes().forEach { visit(it) }
            }
            tag in headings -> {
                flush()
                val text = el.text().collapse()
                if (text.isNotEmpty()) out.add(Block.Section(0, text, listOf(text), rank = headings.getValue(tag)))
                el.select("img").forEach { image(it) }
            }
            tag in blocky -> { flush(); el.childNodes().forEach { visit(it) }; flush() }
            else -> el.childNodes().forEach { visit(it) }
        }
    }
}
