package com.textcap.app

import android.content.Context
import android.net.Uri
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/** Writes the document as a plain .txt file or a formatted Word .docx file. */
object Exporter {

    fun writeTxt(context: Context, uri: Uri, doc: Doc) = open(context, uri).use { writeTxt(it, doc) }

    fun writeDocx(context: Context, uri: Uri, doc: Doc, settings: DocSettings) =
        open(context, uri).use { writeDocx(it, doc, settings) }

    fun writeTxt(out: OutputStream, doc: Doc) {
        out.write(DocLayout.plainText(doc.text, doc.formats).toByteArray(Charsets.UTF_8))
    }

    fun writeDocx(out: OutputStream, doc: Doc, settings: DocSettings) {
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry("[Content_Types].xml", CONTENT_TYPES)
            entry("_rels/.rels", ROOT_RELS)
            entry("word/_rels/document.xml.rels", DOC_RELS)
            entry("word/styles.xml", STYLES)
            entry("word/document.xml", documentXml(doc, settings))
        }
    }

    private fun open(context: Context, uri: Uri): OutputStream =
        context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Could not open the file for writing")

    private fun documentXml(doc: Doc, settings: DocSettings): String {
        val lines = doc.text.split("\n")
        val labels = DocLayout.labels(lines, doc.formats)
        val lineTwips = (240 * settings.lineSpacing.factor).roundToInt()
        val gapTwips = settings.paraSpacing.wordPt * 20
        val body = StringBuilder()
        var lineStart = 0

        lines.forEachIndexed { i, line ->
            val f = doc.formats.getOrElse(i) { ParaFormat.Default }
            val label = labels[i]
            val after = if (DocLayout.gapAfter(lines, i)) gapTwips else 0

            body.append("<w:p><w:pPr>")
            when (f.kind) {
                ParaKind.Heading1 -> body.append("<w:pStyle w:val=\"Heading1\"/>")
                ParaKind.Heading2 -> body.append("<w:pStyle w:val=\"Heading2\"/>")
                ParaKind.Normal -> {}
            }
            body.append("<w:spacing w:before=\"0\" w:after=\"$after\" w:line=\"$lineTwips\" w:lineRule=\"auto\"/>")
            if (label.isNotEmpty()) {
                body.append("<w:ind w:left=\"${720 * f.level + 360}\" w:hanging=\"360\"/>")
            } else if (f.level > 0) {
                body.append("<w:ind w:left=\"${720 * f.level}\"/>")
            }
            val jc = when (f.align) {
                Align.Left -> "left"; Align.Center -> "center"
                Align.Right -> "right"; Align.Justify -> "both"
            }
            body.append("<w:jc w:val=\"$jc\"/></w:pPr>")

            val rPr = buildString {
                if (f.bold) append("<w:b/>")
                if (f.italic) append("<w:i/>")
                if (f.underline) append("<w:u w:val=\"single\"/>")
            }.let { if (it.isEmpty()) "" else "<w:rPr>$it</w:rPr>" }

            if (label.isNotEmpty()) {
                body.append("<w:r>$rPr<w:t xml:space=\"preserve\">${escape(label)}</w:t></w:r>")
                body.append("<w:r>$rPr<w:tab/></w:r>")
            }
            if (line.isNotEmpty()) {
                // Split the line into runs where word-level styles start or stop
                val lineEnd = lineStart + line.length
                val inLine = doc.spans.filter { it.end > lineStart && it.start < lineEnd }
                val cuts = sortedSetOf(lineStart, lineEnd)
                inLine.forEach { cuts += it.start.coerceIn(lineStart, lineEnd); cuts += it.end.coerceIn(lineStart, lineEnd) }
                cuts.zipWithNext().forEach { (a, b) ->
                    if (b > a) {
                        val on = inLine.filter { it.start <= a && it.end >= b }.map { it.style }.toSet()
                        val props = buildString {
                            if (f.bold || InlineStyle.Bold in on) append("<w:b/>")
                            if (f.italic || InlineStyle.Italic in on) append("<w:i/>")
                            if (f.underline || InlineStyle.Underline in on) append("<w:u w:val=\"single\"/>")
                        }.let { if (it.isEmpty()) "" else "<w:rPr>$it</w:rPr>" }
                        body.append("<w:r>$props<w:t xml:space=\"preserve\">${escape(doc.text.substring(a, b))}</w:t></w:r>")
                    }
                }
            }
            body.append("</w:p>")
            lineStart += line.length + 1
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""" +
            body +
            """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
            """<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/>""" +
            """</w:sectPr></w:body></w:document>"""
    }

    private fun escape(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when {
                c == '&' -> sb.append("&amp;")
                c == '<' -> sb.append("&lt;")
                c == '>' -> sb.append("&gt;")
                c == '"' -> sb.append("&quot;")
                c == '\t' -> sb.append(' ')
                c.code < 0x20 -> {} // drop control chars that are invalid in XML
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
        """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
        """<Default Extension="xml" ContentType="application/xml"/>""" +
        """<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""" +
        """<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""" +
        """</Types>"""

    private const val ROOT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>""" +
        """</Relationships>"""

    private const val DOC_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
        """</Relationships>"""

    private const val STYLES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
        """<w:docDefaults><w:rPrDefault><w:rPr>""" +
        """<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Calibri" w:cs="Calibri"/>""" +
        """<w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr></w:rPrDefault>""" +
        """<w:pPrDefault><w:pPr/></w:pPrDefault></w:docDefaults>""" +
        """<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>""" +
        """<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/>""" +
        """<w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/>""" +
        """<w:pPr><w:keepNext/><w:outlineLvl w:val="0"/></w:pPr>""" +
        """<w:rPr><w:sz w:val="33"/><w:szCs w:val="33"/></w:rPr></w:style>""" +
        """<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/>""" +
        """<w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/>""" +
        """<w:pPr><w:keepNext/><w:outlineLvl w:val="1"/></w:pPr>""" +
        """<w:rPr><w:sz w:val="28"/><w:szCs w:val="28"/></w:rPr></w:style>""" +
        """</w:styles>"""
}
