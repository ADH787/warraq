package com.foobnix.ii.core

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes OCR results as plain text or as a reflowable, RTL-aware EPUB. */
object OcrExport {
    fun escapeXml(s: String): String = buildString(s.length + 16) {
        for (c in s) when (c) {
            '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;")
            else -> append(c)
        }
    }

    fun saveTxt(file: File, title: String, pages: List<OcrPage>): File {
        val sb = StringBuilder()
        for (p in pages) {
            val text = OcrTextFormatter.paragraphs(p)
            if (pages.size > 1) sb.append("—— صفحة ${p.index + 1} ——\n\n")
            sb.append(text).append("\n\n")
        }
        file.parentFile?.mkdirs()
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun saveEpub(file: File, title: String, author: String, pages: List<OcrPage>, language: String = "ar"): File {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val modified = sdf.format(Date())
        val uuid = "urn:uuid:" + java.util.UUID.nameUUIDFromBytes((title + pages.size + modified).toByteArray())
        val safeTitle = escapeXml(title.ifBlank { "OCR Book" })
        val safeAuthor = escapeXml(author.ifBlank { "Unknown" })
        file.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            // mimetype must be first and stored uncompressed
            zip.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = "application/epub+zip".toByteArray().size.toLong()
                compressedSize = size
                crc = CRC32().apply { update("application/epub+zip".toByteArray()) }.value
            })
            zip.write("application/epub+zip".toByteArray())
            zip.closeEntry()

            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            put("META-INF/container.xml", """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>""")

            put("OEBPS/style.css", """
@charset "UTF-8";
html { direction: rtl; }
body { direction: rtl; text-align: justify; line-height: 1.7; margin: 1em; font-family: serif; }
h1, h2 { text-align: center; }
p { text-indent: 1.2em; margin: 0.35em 0; }
p.first { text-indent: 0; }
.pagebreak { page-break-after: always; }
""".trimIndent())

            val chapterFiles = ArrayList<String>()
            pages.forEachIndexed { idx, page ->
                val name = "page_%04d.xhtml".format(idx + 1)
                chapterFiles.add(name)
                val body = StringBuilder()
                val text = OcrTextFormatter.paragraphs(page)
                val paras = text.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
                if (idx == 0) body.append("<h1>").append(safeTitle).append("</h1>\n")
                paras.forEachIndexed { pi, para ->
                    body.append("<p").append(if (pi == 0) " class=\"first\"" else "").append(">")
                        .append(escapeXml(para).replace("\n", "<br/>")).append("</p>\n")
                }
                put("OEBPS/$name", """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="$language" lang="$language" dir="rtl">
<head><title>$safeTitle</title><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body>$body</body>
</html>""")
            }

            val manifest = StringBuilder()
            manifest.append("""<item id="css" href="style.css" media-type="text/css"/>""")
            chapterFiles.forEachIndexed { i, n -> manifest.append("""<item id="p${i + 1}" href="$n" media-type="application/xhtml+xml"/>""") }
            val spine = chapterFiles.indices.joinToString("") { """<itemref idref="p${it + 1}"/>""" }
            put("OEBPS/content.opf", """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid" xml:lang="$language">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="bookid">$uuid</dc:identifier>
    <dc:title>$safeTitle</dc:title>
    <dc:creator>$safeAuthor</dc:creator>
    <dc:language>$language</dc:language>
    <meta property="dcterms:modified">$modified</meta>
  </metadata>
  <manifest>$manifest</manifest>
  <spine page-progression-direction="rtl">$spine</spine>
</package>""")

            val nav = StringBuilder()
            chapterFiles.forEachIndexed { i, n -> nav.append("""<li><a href="$n">${i + 1}</a></li>""") }
            put("OEBPS/nav.xhtml", """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="$language" dir="rtl">
<head><title>Contents</title></head>
<body><nav epub:type="toc" id="toc"><h1>Contents</h1><ol>$nav</ol></nav></body>
</html>""")
        }
        return file
    }
}
