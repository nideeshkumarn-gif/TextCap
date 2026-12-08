package com.textcap.app

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.sp

/**
 * Renders the plain editor text with its paragraph formatting (headings, bold, alignment,
 * list numbers/bullets, indentation, line and paragraph spacing) while it is being edited.
 *
 * List labels and paragraph gaps are display-only insertions; they are never part of the
 * edited text, and the cursor skips over them.
 */
class FormattedTransformation(
    private val formats: List<ParaFormat>,
    private val settings: DocSettings,
    private val baseSp: Float,
    private val spans: List<InlineSpan> = emptyList(),
) : VisualTransformation {

    private class Insert(val pos: Int, val len: Int, val beforeCursor: Boolean)

    override fun filter(text: AnnotatedString): TransformedText {
        val src = text.text
        val lines = src.split('\n')
        val labels = DocLayout.labels(lines, formats)
        val gapSp = settings.paraSpacing.gapSp
        val out = AnnotatedString.Builder()
        val inserts = ArrayList<Insert>()
        var pos = 0

        for (i in lines.indices) {
            val line = lines[i]
            val f = formats.getOrElse(i) { ParaFormat.Default }
            val isLast = i == lines.lastIndex
            val pStart = out.length

            val label = if (labels[i].isEmpty()) "" else labels[i] + " "
            if (label.isNotEmpty()) {
                out.append(label)
                inserts += Insert(pos, label.length, beforeCursor = true)
            }
            out.append(line)
            val textEnd = out.length

            val sizeSp = baseSp * sizeFactor(f.kind)
            if (textEnd > pStart) {
                out.addStyle(
                    SpanStyle(
                        fontSize = sizeSp.sp,
                        fontWeight = if (f.bold) FontWeight.Bold else null,
                        fontStyle = if (f.italic) FontStyle.Italic else null,
                        textDecoration = if (f.underline) TextDecoration.Underline else null,
                    ),
                    pStart, textEnd
                )
            }

            val gap = gapSp > 0 && DocLayout.gapAfter(lines, i)
            if (!isLast) out.append('\n') // original newline, or the gap's leading newline
            val pEnd = out.length
            if (pEnd > pStart) {
                val indentSp = f.level * INDENT_SP
                val hangSp = if (label.isEmpty()) 0f else label.length * baseSp * 0.55f
                out.addStyle(
                    ParagraphStyle(
                        // Justified text is shown left-aligned while editing: Android places the cursor,
                        // selection highlight and handles wrongly on justified lines. Exports stay justified.
                        textAlign = if (f.align == Align.Justify) TextAlign.Start else f.align.toTextAlign(),
                        lineHeight = (sizeSp * 1.2f * settings.lineSpacing.factor).sp,
                        textIndent = TextIndent(firstLine = indentSp.sp, restLine = (indentSp + hangSp).sp),
                    ),
                    pStart, pEnd
                )
            }
            if (gap) {
                // A tiny one-character paragraph acts as the paragraph gap.
                val g = out.length
                out.append("​\n")
                out.addStyle(SpanStyle(fontSize = gapSp.sp), g, g + 1)
                out.addStyle(ParagraphStyle(lineHeight = gapSp.sp), g, g + 2)
                // Inserted text is "\n​" (the original newline is the last char).
                inserts += Insert(pos + line.length, 2, beforeCursor = false)
            }
            pos += line.length + 1
        }

        val mapping = InsertMapping(inserts, src.length, out.length)
        // Word-level bold / italic / underline
        for (sp in spans) {
            val a = sp.start.coerceIn(0, src.length)
            val b = sp.end.coerceIn(0, src.length)
            if (b <= a) continue
            val style = when (sp.style) {
                InlineStyle.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
                InlineStyle.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
                InlineStyle.Underline -> SpanStyle(textDecoration = TextDecoration.Underline)
            }
            out.addStyle(style, mapping.originalToTransformed(a), mapping.originalToTransformed(b))
        }
        val transformed = out.toAnnotatedString()
        return TransformedText(transformed, mapping)
    }

    private class InsertMapping(
        private val inserts: List<Insert>,
        private val originalLength: Int,
        private val transformedLength: Int,
    ) : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            var shift = 0
            for (ins in inserts) {
                if (ins.pos < offset || (ins.pos == offset && ins.beforeCursor)) shift += ins.len else break
            }
            return (offset + shift).coerceIn(0, transformedLength)
        }

        override fun transformedToOriginal(offset: Int): Int {
            var shift = 0
            for (ins in inserts) {
                val start = ins.pos + shift
                if (offset < start) break
                if (offset < start + ins.len) return ins.pos.coerceIn(0, originalLength)
                shift += ins.len
            }
            return (offset - shift).coerceIn(0, originalLength)
        }
    }

    // Equality lets Compose skip re-filtering when nothing relevant changed.
    override fun equals(other: Any?) = other is FormattedTransformation &&
        other.formats == formats && other.settings == settings && other.baseSp == baseSp && other.spans == spans

    override fun hashCode() = ((formats.hashCode() * 31 + settings.hashCode()) * 31 + baseSp.hashCode()) * 31 + spans.hashCode()

    companion object {
        const val INDENT_SP = 24f

        fun sizeFactor(kind: ParaKind) = when (kind) {
            ParaKind.Normal -> 1f
            ParaKind.Heading1 -> 1.5f
            ParaKind.Heading2 -> 1.25f
        }
    }
}

fun Align.toTextAlign() = when (this) {
    Align.Left -> TextAlign.Start
    Align.Center -> TextAlign.Center
    Align.Right -> TextAlign.End
    Align.Justify -> TextAlign.Justify
}
