package app.readyin.parse

import app.readyin.model.Block
import app.readyin.model.ParsedBook
import org.jsoup.Jsoup

object TextParser {
    private val chapterLine = Regex(
        "^(chapter|chapitre|part|partie|book|livre|prologue|epilogue|épilogue|preface|préface|introduction|prélude|" +
            "capítulo|capitulo|kapitel|capitolo)\\b.{0,60}$",
        RegexOption.IGNORE_CASE,
    )
    private val romanLine = Regex("^[IVXLCDM]{1,8}\\.?$")

    fun parse(text: String, fallbackTitle: String): ParsedBook {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blankLines = lines.count { it.isBlank() }
        // Without blank lines every newline is a paragraph break; otherwise lines are wrapped text.
        val lineIsParagraph = blankLines * 20 < lines.size
        val blocks = ArrayList<Block>()
        val para = StringBuilder()
        fun flush() {
            val t = para.toString().collapse(); para.setLength(0)
            if (t.isNotEmpty()) blocks.add(Block.Para(t))
        }
        var prevBlank = true
        for (raw in lines) {
            val line = raw.trim()
            when {
                line.isEmpty() -> { flush(); prevBlank = true }
                prevBlank && isRule(line) -> { flush(); blocks.add(Block.Rule); prevBlank = false }
                prevBlank && isHeading(line) -> { flush(); blocks.add(Block.Section(0, line.collapse())); prevBlank = false }
                lineIsParagraph -> { flush(); para.append(line); flush(); prevBlank = false }
                else -> {
                    if (para.isNotEmpty() && para.endsWith("-") && line.firstOrNull()?.isLowerCase() == true) para.setLength(para.length - 1)
                    else if (para.isNotEmpty()) para.append(' ')
                    para.append(line); prevBlank = false
                }
            }
        }
        flush()
        return ParsedBook(fallbackTitle, "", blocks)
    }

    private fun isRule(l: String) = l.length in 3..40 && l.all { it in "*-_#~=• ·" } && l.count { !it.isWhitespace() } >= 3

    private fun isHeading(l: String): Boolean {
        if (l.length > 70) return false
        if (chapterLine.matches(l) || romanLine.matches(l)) return true
        val letters = l.filter { it.isLetter() }
        return letters.length >= 4 && letters.all { it.isUpperCase() } && !l.endsWith(".") && l.length <= 50
    }
}

object MarkdownParser {
    private val image = Regex("!\\[[^\\]]*]\\([^)]*\\)")
    private val link = Regex("\\[([^\\]]*)]\\([^)]*\\)")
    private val emphasis = Regex("(\\*\\*|__|\\*|_|`|~~)")
    private val heading = Regex("^(#{1,6})\\s+(.*?)\\s*#*$")

    fun parse(text: String, fallbackTitle: String): ParsedBook {
        val blocks = ArrayList<Block>()
        val para = StringBuilder()
        fun flush() {
            val t = para.toString().collapse(); para.setLength(0)
            if (t.isNotEmpty()) blocks.add(Block.Para(t))
        }
        var inFence = false
        for (raw in text.replace("\r\n", "\n").lines()) {
            val line = raw.trim()
            if (line.startsWith("```") || line.startsWith("~~~")) { flush(); inFence = !inFence; continue }
            if (inFence) { if (line.isNotEmpty()) blocks.add(Block.Para(line)); continue }
            val h = heading.matchEntire(line)
            when {
                line.isEmpty() -> flush()
                h != null -> {
                    flush()
                    blocks.add(Block.Section(0, clean(h.groupValues[2]), listOf(clean(h.groupValues[2])), rank = h.groupValues[1].length))
                }
                line.length >= 3 && line.all { it in "-*_ " } && line.count { !it.isWhitespace() } >= 3 -> { flush(); blocks.add(Block.Rule) }
                else -> {
                    val body = clean(line.removePrefix(">").trim().replace(Regex("^([-*+]|\\d+[.)])\\s+"), ""))
                    if (body.isNotEmpty()) { if (para.isNotEmpty()) para.append(' '); para.append(body) }
                }
            }
        }
        flush()
        val first = blocks.filterIsInstance<Block.Section>().firstOrNull()?.title
        return ParsedBook(first ?: fallbackTitle, "", HeadingLeveler.apply(blocks))
    }

    private fun clean(s: String) = emphasis.replace(link.replace(image.replace(s, ""), "$1"), "").trim()
}

object HtmlParser {
    fun parse(html: String, fallbackTitle: String): ParsedBook {
        val doc = Jsoup.parse(html)
        val walker = HtmlWalker(resolveImage = { src -> if (src.startsWith("data:")) src else null })
        walker.walk(doc.body())
        val title = doc.title().collapse().ifEmpty { fallbackTitle }
        val author = doc.select("meta[name=author]").firstOrNull()?.attr("content").orEmpty()
        return ParsedBook(title, author, HeadingLeveler.apply(walker.out))
    }
}

/** Minimal RTF: keeps the text, paragraph breaks, \uN and \'xx escapes, and drops tables/pictures. */
object RtfParser {
    private val skipDestinations = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "footer", "footnote",
        "generator", "themedata", "colorschememapping", "datastore", "latentstyles", "listtable", "listoverridetable",
        "rsidtbl", "fldinst", "xmlnstbl", "object", "headerl", "headerr", "footerl", "footerr",
    )

    fun parse(rtf: String, fallbackTitle: String): ParsedBook {
        val blocks = ArrayList<Block>()
        val cur = StringBuilder()
        fun flush() {
            val t = cur.toString().collapse(); cur.setLength(0)
            if (t.isNotEmpty()) blocks.add(Block.Para(t))
        }
        val stack = ArrayDeque<Boolean>() // true = this group is skipped
        var skipping = false
        var skipNext = 0 // chars to ignore after \uN
        var i = 0
        val s = rtf
        while (i < s.length) {
            val c = s[i]
            when (c) {
                '{' -> { stack.addLast(skipping); i++ ; if (s.startsWith("\\*", i)) skipping = true }
                '}' -> { skipping = stack.removeLastOrNull() ?: false; i++ }
                '\\' -> {
                    i++
                    if (i >= s.length) break
                    val n = s[i]
                    if (n == '\\' || n == '{' || n == '}') { if (!skipping) cur.append(n); i++ }
                    else if (n == '\'') {
                        val hex = s.substring(i + 1, minOf(i + 3, s.length))
                        i += 3
                        if (!skipping) hex.toIntOrNull(16)?.let { cur.append(String(byteArrayOf(it.toByte()), charset("windows-1252"))) }
                    } else if (n == '~') { if (!skipping) cur.append(' '); i++ }
                    else if (n == '-' || n == '_') { if (n == '_' && !skipping) cur.append('-'); i++ }
                    else if (n.isLetter()) {
                        var j = i
                        while (j < s.length && s[j].isLetter()) j++
                        val word = s.substring(i, j)
                        var k = j
                        if (k < s.length && (s[k] == '-' || s[k].isDigit())) { k++; while (k < s.length && s[k].isDigit()) k++ }
                        val param = s.substring(j, k).toIntOrNull()
                        i = k
                        if (i < s.length && s[i] == ' ') i++
                        if (word in skipDestinations) skipping = true
                        else if (!skipping) when (word) {
                            "par", "sect", "page" -> flush()
                            "line", "tab" -> cur.append(' ')
                            "emdash" -> cur.append('—'); "endash" -> cur.append('–')
                            "lquote" -> cur.append('‘'); "rquote" -> cur.append('’')
                            "ldblquote" -> cur.append('“'); "rdblquote" -> cur.append('”')
                            "bullet" -> cur.append('•')
                            "u" -> if (param != null) { cur.append((if (param < 0) param + 65536 else param).toChar()); skipNext = 1 }
                        }
                    } else i++
                }
                '\r', '\n' -> i++
                else -> {
                    if (skipNext > 0) skipNext-- else if (!skipping) cur.append(c)
                    i++
                }
            }
        }
        flush()
        return ParsedBook(fallbackTitle, "", blocks)
    }
}
