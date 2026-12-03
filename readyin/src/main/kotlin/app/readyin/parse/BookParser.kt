package app.readyin.parse

import app.readyin.model.ParsedBook
import app.readyin.model.UnsupportedBookException
import java.io.File
import java.util.zip.ZipFile

/** Format detection and dispatch for everything except PDF (which needs Android's PDFBox port). */
object BookParser {
    val extensions = setOf("epub", "txt", "text", "md", "markdown", "html", "htm", "xhtml", "fb2", "docx", "odt", "rtf", "pdf", "fb2.zip")

    fun extensionOf(name: String): String {
        val lower = name.lowercase()
        if (lower.endsWith(".fb2.zip")) return "fb2.zip"
        return lower.substringAfterLast('.', "")
    }

    fun isSupported(name: String) = extensionOf(name) in extensions

    fun parse(file: File, displayName: String): ParsedBook {
        val title = titleFromFileName(displayName)
        return when (val ext = extensionOf(displayName)) {
            "epub" -> EpubParser.parse(file, title)
            "txt", "text" -> TextParser.parse(decodeText(file.readBytes()), title)
            "md", "markdown" -> MarkdownParser.parse(decodeText(file.readBytes()), title)
            "html", "htm", "xhtml" -> HtmlParser.parse(decodeText(file.readBytes()), title)
            "fb2" -> Fb2Parser.parse(decodeText(file.readBytes()), title)
            "fb2.zip" -> ZipFile(file).use { z ->
                val e = z.entries().asSequence().firstOrNull { it.name.endsWith(".fb2", true) }
                    ?: throw UnsupportedBookException("No FB2 file inside the archive")
                Fb2Parser.parse(decodeText(z.getInputStream(e).readBytes()), title)
            }
            "docx" -> DocxParser.parse(file, title)
            "odt" -> OdtParser.parse(file, title)
            "rtf" -> RtfParser.parse(decodeText(file.readBytes()), title)
            else -> throw UnsupportedBookException("Unsupported format: .$ext")
        }.also { if (it.blocks.isEmpty()) throw UnsupportedBookException("This document contains no text") }
    }
}
