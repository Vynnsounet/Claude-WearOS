package app.readyin

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object TestBooks {
    // 1x1 png padded so it passes the "decorative image" size filter.
    val png: ByteArray = java.util.Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
    ) + ByteArray(2000)

    fun zip(file: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(file.outputStream()).use { z ->
            for ((name, data) in entries) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
        }
    }

    fun epub(dir: File): File {
        val f = File(dir, "sample.epub")
        val chapter1 = """<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><body>
            <h1 id="c1">Chapter One</h1><h2>The Storm</h2>
            <p>It was a dark night. Mr. Smith opened the door, and the wind rushed in!</p>
            <p>"Who is there?" he asked.<sup>1</sup></p>
            <div><img src="../images/pic.png" alt="A storm"/></div>
            <p>Nobody answered.</p><hr/><p>Morning came slowly.</p></body></html>"""
        val chapter2 = """<html xmlns="http://www.w3.org/1999/xhtml"><body><p>Second chapter text begins here.</p>
            <h3 id="sec">A smaller part</h3><p>More words follow now.</p></body></html>"""
        val cover = """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:svg="http://www.w3.org/2000/svg"><body><svg viewBox="0 0 1 1"><image xlink:href="../images/pic.png"/></svg></body></html>"""
        val nav = """<html xmlns:epub="http://www.idpf.org/2007/ops"><body><nav epub:type="toc"><ol>
            <li><a href="ch1.xhtml#c1">Chapter One</a></li>
            <li><a href="ch2.xhtml">Chapter Two</a><ol><li><a href="ch2.xhtml#sec">A smaller part</a></li></ol></li></ol></nav></body></html>"""
        val opf = """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>Test Book</dc:title><dc:creator>Ada Writer</dc:creator><meta name="cover" content="img"/></metadata>
            <manifest><item id="nav" href="text/nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
            <item id="cov" href="text/cover.xhtml" media-type="application/xhtml+xml"/>
            <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
            <item id="c2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>
            <item id="img" href="images/pic.png" media-type="image/png"/></manifest>
            <spine><itemref idref="cov"/><itemref idref="c1"/><itemref idref="c2"/></spine></package>"""
        val container = """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
        zip(f, linkedMapOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to container.toByteArray(),
            "OEBPS/content.opf" to opf.toByteArray(),
            "OEBPS/text/nav.xhtml" to nav.toByteArray(),
            "OEBPS/text/cover.xhtml" to cover.toByteArray(),
            "OEBPS/text/ch1.xhtml" to chapter1.toByteArray(),
            "OEBPS/text/ch2.xhtml" to chapter2.toByteArray(),
            "OEBPS/images/pic.png" to png,
        ))
        return f
    }
}
