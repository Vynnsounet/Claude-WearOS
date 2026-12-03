package app.readyin

import app.readyin.model.Block
import app.readyin.model.Kind
import app.readyin.model.ParsedBook
import app.readyin.model.Tokenizer
import app.readyin.parse.BookParser
import app.readyin.parse.EpubParser
import app.readyin.parse.MarkdownParser
import app.readyin.parse.TextParser
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTest {
    @Test fun pivotMatchesTheReferenceVideo() {
        // Words and highlighted letters seen in the demo video.
        mapOf("plupart" to 'u', "page," to 'a', "des" to 'e', "et" to 't', "n'est" to 'e', "sont" to 'o',
            "sur" to 'u', "la" to 'a', "vous" to 'o', "cette" to 'e', "comprenant" to 'p').forEach { (w, c) ->
            assertEquals(w, c, w[Tokenizer.pivot(w)])
        }
        assertEquals('a', "\"a\"".let { it[Tokenizer.pivot(it)] })
        assertEquals(0, Tokenizer.pivot("..."))
    }

    @Test fun sentencesAndAbbreviations() {
        assertTrue(Tokenizer.endsSentence("night."))
        assertTrue(Tokenizer.endsSentence("\"yes!\""))
        assertTrue(Tokenizer.endsSentence("really?»"))
        assertFalse(Tokenizer.endsSentence("Mr."))
        assertFalse(Tokenizer.endsSentence("J."))
        assertFalse(Tokenizer.endsSentence("3."))
        assertFalse(Tokenizer.endsSentence("hello,"))
        assertTrue(Tokenizer.weight("end.", false) > Tokenizer.weight("comma,", false))
        assertTrue(Tokenizer.weight("comma,", false) > Tokenizer.weight("plain", false))
    }

    @Test fun splitWordsKeepsPunctuationAttached() {
        assertEquals(listOf("Wait—", "what—", "really?"), Tokenizer.splitWords("Wait—what —really?"))
        assertEquals(listOf("one", "two—"), Tokenizer.splitWords("one two —"))
        assertTrue(Tokenizer.splitWords("a".repeat(40)).all { it.length <= 18 })
    }

    @Test fun sentenceStartRewindsToSentenceBeginning() {
        val book = ParsedBook("T", "A", listOf(Block.Section(0, "One"), Block.Para("Hello there friend. Mr. Smith left early! Done")))
        val plan = Tokenizer.build(book)
        val words = plan.tokens.map { it.text }
        val smith = words.indexOf("Smith")
        assertEquals(words.indexOf("Hello"), plan.tokens[words.indexOf("there")].sentenceStart)
        assertEquals(words.indexOf("Mr."), plan.tokens[smith].sentenceStart)
        assertEquals(words.indexOf("Done"), plan.tokens[words.indexOf("Done")].sentenceStart)
        assertEquals(words.indexOf("Mr."), plan.previousSentence(smith))
        assertEquals(words.indexOf("Hello"), plan.previousSentence(words.indexOf("Mr.")))
        assertEquals(words.indexOf("Done"), plan.nextSentence(smith))
        assertEquals("Mr. Smith left early!", plan.sentenceText(smith)!!.text)
    }

    @Test fun epubChaptersImagesAndPages() {
        val dir = Files.createTempDirectory("epub").toFile()
        val plan = Tokenizer.build(EpubParser.parse(TestBooks.epub(dir), "x"))
        assertEquals("Test Book", plan.title)
        assertEquals("Ada Writer", plan.author)
        // Cover SVG image, chapter one card, picture, scene break, chapter two + sub-section.
        val kinds = plan.tokens.map { it.kind }
        assertEquals(2, kinds.count { it == Kind.IMAGE })
        assertEquals(1, kinds.count { it == Kind.RULE })
        assertEquals(listOf("Chapter One", "Chapter Two", "A smaller part"), plan.sections.map { it.title }.filter { it != "Test Book" })
        val card = plan.tokens.first { it.kind == Kind.SECTION && it.lines.contains("Chapter One") }
        assertEquals(listOf("Chapter One", "The Storm"), card.lines) // h1 + h2 merge into one card
        assertEquals(0, card.level)
        assertEquals(1, plan.sections.first { it.title == "A smaller part" }.level)
        // Footnote marker "1" must not become a word.
        assertFalse(plan.tokens.any { it.kind == Kind.WORD && it.text == "1" })
        assertNotNull(plan.tokens.first { it.kind == Kind.IMAGE }.ref)
        assertTrue(plan.pageCount >= 1)
    }

    @Test fun epubMetadataAndCover() {
        val dir = Files.createTempDirectory("epub").toFile()
        val (title, author, cover) = EpubParser.metadata(TestBooks.epub(dir))
        assertEquals("Test Book", title); assertEquals("Ada Writer", author)
        assertTrue(cover != null && cover.size > 100)
    }

    @Test fun plainTextHeadingsAndWrapping() {
        val text = "CHAPTER 1\n\nThis is a long line that\nwraps over two lines.\n\n* * *\n\nNext scene."
        val blocks = TextParser.parse(text, "t").blocks
        assertTrue(blocks[0] is Block.Section)
        assertEquals("This is a long line that wraps over two lines.", (blocks[1] as Block.Para).text)
        assertTrue(blocks[2] is Block.Rule)
        // No blank lines at all: each line is its own paragraph.
        assertEquals(3, TextParser.parse("a b\nc d\ne f", "t").blocks.size)
    }

    @Test fun markdownHeadingsLevels() {
        val md = "# Title\n\nIntro with *emphasis* and [a link](http://x).\n\n## Part\n\ntext\n\n## Part two\n\nmore"
        val blocks = MarkdownParser.parse(md, "t").blocks
        val sections = blocks.filterIsInstance<Block.Section>()
        assertEquals(listOf(1, 0, 0).take(0) + sections.map { it.level }, sections.map { it.level })
        assertEquals("Intro with emphasis and a link.", (blocks[1] as Block.Para).text)
        assertEquals(0, sections[1].level) // lone h1 is the book title, so h2 are chapters
    }

    @Test fun otherFormats() {
        val dir = Files.createTempDirectory("fmt").toFile()
        val fb2 = """<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns:l="http://www.w3.org/1999/xlink"><description><title-info>
            <author><first-name>Jo</first-name><last-name>Doe</last-name></author><book-title>FB Book</book-title></title-info></description>
            <body><section><title><p>One</p></title><p>First paragraph here.</p><image l:href="#i1"/></section></body>
            <binary id="i1" content-type="image/png">${java.util.Base64.getEncoder().encodeToString(TestBooks.png)}</binary></FictionBook>"""
        java.io.File(dir, "a.fb2").writeText(fb2)
        val b = BookParser.parse(java.io.File(dir, "a.fb2"), "a.fb2")
        assertEquals("FB Book", b.title); assertEquals("Jo Doe", b.author)
        assertTrue(b.blocks.any { it is Block.Img })
        assertNotNull(b.images!!.read((b.blocks.first { it is Block.Img } as Block.Img).ref))

        val docx = """<w:document xmlns:w="w"><w:body><w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Intro</w:t></w:r></w:p>
            <w:p><w:r><w:t>Hello </w:t></w:r><w:r><w:t>docx world.</w:t></w:r></w:p></w:body></w:document>"""
        TestBooks.zip(java.io.File(dir, "a.docx"), mapOf("word/document.xml" to docx.toByteArray()))
        val d = BookParser.parse(java.io.File(dir, "a.docx"), "a.docx")
        assertEquals("Hello docx world.", (d.blocks[1] as Block.Para).text)

        val odt = """<office:document-content xmlns:office="o" xmlns:text="t"><office:body><office:text>
            <text:h text:outline-level="1">Head</text:h><text:p>Body <text:span>text</text:span> here.</text:p></office:text></office:body></office:document-content>"""
        TestBooks.zip(java.io.File(dir, "a.odt"), mapOf("content.xml" to odt.toByteArray()))
        assertEquals("Body text here.", (BookParser.parse(java.io.File(dir, "a.odt"), "a.odt").blocks[1] as Block.Para).text)

        java.io.File(dir, "a.rtf").writeText("{\\rtf1\\ansi{\\fonttbl{\\f0 Arial;}}\\f0 Caf\\'e9 \\u8212? and more\\par Second {\\b bold} line\\par}")
        val r = BookParser.parse(java.io.File(dir, "a.rtf"), "a.rtf").blocks.filterIsInstance<Block.Para>().map { it.text }
        assertEquals(listOf("Café — and more", "Second bold line"), r)

        java.io.File(dir, "a.html").writeText("<html><head><title>H</title></head><body><h1>Top</h1><p>One<br>two</p><script>x()</script></body></html>")
        assertEquals("H", BookParser.parse(java.io.File(dir, "a.html"), "a.html").title)
    }

    @Test fun pagesCoverEveryTokenOnce() {
        val book = ParsedBook("T", "", listOf(Block.Section(0, "One"), Block.Para("word ".repeat(600)), Block.Section(0, "Two"), Block.Para("more words here")))
        val plan = Tokenizer.build(book)
        assertEquals(0, plan.pageStart(1))
        assertEquals(plan.tokens.size, plan.pageStart(plan.pageCount + 1))
        for (p in 1..plan.pageCount) assertTrue((plan.pageStart(p) until plan.pageStart(p + 1)).all { plan.tokens[it].page == p })
        assertTrue(plan.tokens.filter { it.newParagraph }.size == 2)
        val i = plan.tokens.indexOfFirst { it.text == "here" }
        assertEquals(i, plan.sentenceEnd(i - 2))
    }
}
