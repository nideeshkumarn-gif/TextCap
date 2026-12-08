package com.textcap.app

/*
 * Document formatting model.
 *
 * The text itself stays a plain String (one paragraph per line). Formatting is kept in a
 * parallel list with one [ParaFormat] per line, which is kept in sync as the user edits.
 */

enum class Align { Left, Center, Right, Justify }

enum class ParaKind(val label: String) { Normal("Normal text"), Heading1("Heading 1"), Heading2("Heading 2") }

enum class ListKind { None, Bullet, Number }

enum class CaseMode(val label: String) {
    Sentence("Sentence case"), Lower("lowercase"), Upper("UPPERCASE"), Title("Title Case")
}

enum class LineSpacing(val label: String, val factor: Float) {
    Single("1.0", 1f), Comfort("1.15", 1.15f), OneHalf("1.5", 1.5f), Double("2.0", 2f)
}

enum class ParaSpacing(val label: String, val gapSp: Int, val wordPt: Int) {
    None("None", 0, 0), Small("Small", 6, 6), Medium("Medium", 12, 12), Large("Large", 18, 18)
}

const val MAX_LEVEL = 4

data class ParaFormat(
    val kind: ParaKind = ParaKind.Normal,
    val align: Align = Align.Left,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val list: ListKind = ListKind.None,
    val level: Int = 0,
) {
    /** Format given to a new line created by pressing Enter after this one. */
    fun continuation(): ParaFormat =
        if (kind == ParaKind.Normal) this else ParaFormat(align = align, list = list, level = level)

    fun encode(): String =
        "${kind.ordinal},${align.ordinal},${bold.bit},${italic.bit},${underline.bit},${list.ordinal},$level"

    companion object {
        val Default = ParaFormat()

        fun decode(s: String): ParaFormat = runCatching {
            val p = s.split(',').map { it.toInt() }
            ParaFormat(
                kind = ParaKind.entries[p[0]],
                align = Align.entries[p[1]],
                bold = p[2] == 1,
                italic = p[3] == 1,
                underline = p[4] == 1,
                list = ListKind.entries[p[5]],
                level = p[6].coerceIn(0, MAX_LEVEL),
            )
        }.getOrDefault(Default)
    }
}

private val Boolean.bit get() = if (this) 1 else 0

data class DocSettings(
    val lineSpacing: LineSpacing = LineSpacing.Single,
    val paraSpacing: ParaSpacing = ParaSpacing.None,
) {
    fun encode() = "${lineSpacing.ordinal},${paraSpacing.ordinal}"

    companion object {
        fun decode(s: String): DocSettings = runCatching {
            val p = s.split(',').map { it.toInt() }
            DocSettings(LineSpacing.entries[p[0]], ParaSpacing.entries[p[1]])
        }.getOrDefault(DocSettings())
    }
}

/** A text + its per-line formatting + word-level (inline) styles. */
data class Doc(val text: String, val formats: List<ParaFormat>, val spans: List<InlineSpan> = emptyList())

enum class InlineStyle { Bold, Italic, Underline }

/** Bold / italic / underline applied to characters [start, end) of the text. */
data class InlineSpan(val start: Int, val end: Int, val style: InlineStyle)

/** Word-level formatting helpers. Spans of one style never overlap (they are merged). */
object InlineSpans {

    fun encode(list: List<InlineSpan>) = list.joinToString(";") { "${it.start},${it.end},${it.style.ordinal}" }

    fun decode(s: String): List<InlineSpan> = s.split(';').mapNotNull { part ->
        runCatching {
            val p = part.split(',').map { it.toInt() }
            InlineSpan(p[0], p[1], InlineStyle.entries[p[2]])
        }.getOrNull()
    }.filter { it.end > it.start }

    private fun normalize(list: List<InlineSpan>, textLength: Int): List<InlineSpan> =
        InlineStyle.entries.flatMap { style ->
            val sorted = list.filter { it.style == style }
                .map { InlineSpan(it.start.coerceIn(0, textLength), it.end.coerceIn(0, textLength), style) }
                .filter { it.end > it.start }
                .sortedBy { it.start }
            val merged = ArrayList<InlineSpan>()
            for (sp in sorted) {
                val last = merged.lastOrNull()
                if (last != null && sp.start <= last.end) merged[merged.lastIndex] = last.copy(end = maxOf(last.end, sp.end))
                else merged += sp
            }
            merged
        }

    /** True if every character in [start, end) has the style. */
    fun covers(list: List<InlineSpan>, style: InlineStyle, start: Int, end: Int): Boolean {
        if (end <= start) return false
        var pos = start
        for (sp in list.filter { it.style == style }.sortedBy { it.start }) {
            if (sp.start > pos) break
            if (sp.end > pos) pos = sp.end
            if (pos >= end) return true
        }
        return pos >= end
    }

    /** Adds the style to [start, end), or removes it if the whole range already has it. */
    fun toggle(list: List<InlineSpan>, style: InlineStyle, start: Int, end: Int, textLength: Int): List<InlineSpan> {
        if (end <= start) return list
        return if (covers(list, style, start, end)) {
            val out = ArrayList<InlineSpan>()
            for (sp in list) {
                if (sp.style != style || sp.end <= start || sp.start >= end) { out += sp; continue }
                if (sp.start < start) out += sp.copy(end = start)
                if (sp.end > end) out += sp.copy(start = end)
            }
            normalize(out, textLength)
        } else normalize(list + InlineSpan(start, end, style), textLength)
    }

    /**
     * Moves the spans to follow an edit from [old] to [new].
     * Typing at the end of a bold word continues in bold; typing just before it does not.
     */
    fun adjust(list: List<InlineSpan>, old: String, new: String): List<InlineSpan> {
        if (list.isEmpty() || old == new) return list
        var p = 0
        val maxPrefix = minOf(old.length, new.length)
        while (p < maxPrefix && old[p] == new[p]) p++
        var s = 0
        while (s < old.length - p && s < new.length - p && old[old.length - 1 - s] == new[new.length - 1 - s]) s++
        val delEnd = old.length - s          // deleted: [p, delEnd)
        val insLen = new.length - s - p      // inserted text length at p
        val delta = new.length - old.length

        fun mapStart(x: Int) = when {
            x < p -> x
            x >= delEnd -> x + delta
            else -> p + insLen
        }
        fun mapEnd(x: Int) = when {
            x < p -> x
            x >= delEnd -> x + delta
            else -> p
        }
        return normalize(list.map { InlineSpan(mapStart(it.start), mapEnd(it.end), it.style) }, new.length)
    }

    private val STAR_BOLD = Regex("\\*([^*\\n]*[^*\\s][^*\\n]*?)\\*")

    /**
     * Turns WhatsApp-style "*bold*" markup into real bold: asterisks removed, bold kept as spans.
     * Lines starting with a section number like "(1)" are also underlined.
     */
    fun fromWhatsApp(marked: String, underlineNumberedTitles: Boolean = true): Pair<String, List<InlineSpan>> {
        val out = StringBuilder()
        val spans = ArrayList<InlineSpan>()
        var last = 0
        for (m in STAR_BOLD.findAll(marked)) {
            out.append(marked, last, m.range.first)
            val start = out.length
            out.append(m.groupValues[1])
            spans += InlineSpan(start, out.length, InlineStyle.Bold)
            last = m.range.last + 1
        }
        out.append(marked, last, marked.length)
        val text = out.toString()
        if (underlineNumberedTitles) {
            var pos = 0
            for (line in text.split('\n')) {
                if (Regex("^\\s*\\(\\d{1,2}\\)").containsMatchIn(line) && line.isNotBlank()) {
                    val a = pos + (line.length - line.trimStart().length)
                    val b = pos + line.trimEnd().length
                    if (b > a) spans += InlineSpan(a, b, InlineStyle.Underline)
                }
                pos += line.length + 1
            }
        }
        return text to normalize(spans, text.length)
    }

    /** Text for WhatsApp: list labels kept, bold words/paragraphs wrapped in *asterisks*. */
    fun whatsAppText(doc: Doc): String {
        val lines = doc.text.split('\n')
        val labels = DocLayout.labels(lines, doc.formats)
        val bold = doc.spans.filter { it.style == InlineStyle.Bold }
        val out = StringBuilder()
        var lineStart = 0
        lines.forEachIndexed { i, line ->
            val f = doc.formats.getOrElse(i) { ParaFormat.Default }
            val lineEnd = lineStart + line.length
            var body = if (f.bold || f.kind != ParaKind.Normal) {
                if (line.isBlank()) line else "*${line.trim()}*"
            } else {
                val sb = StringBuilder()
                var pos = lineStart
                for (sp in bold.filter { it.end > lineStart && it.start < lineEnd }.sortedBy { it.start }) {
                    val a = maxOf(sp.start, lineStart)
                    val b = minOf(sp.end, lineEnd)
                    if (a > pos) sb.append(doc.text, pos, a)
                    val seg = doc.text.substring(a, b)
                    val lead = seg.length - seg.trimStart().length
                    val trail = seg.length - seg.trimEnd().length
                    if (seg.isBlank()) sb.append(seg)
                    else sb.append(seg, 0, lead).append('*').append(seg.trim()).append('*').append(seg, seg.length - trail, seg.length)
                    pos = b
                }
                if (pos < lineEnd) sb.append(doc.text, pos, lineEnd)
                sb.toString()
            }
            val indent = "    ".repeat(f.level)
            if (labels[i].isNotEmpty()) body = labels[i] + " " + body
            out.append(indent).append(body)
            if (i < lines.lastIndex) out.append('\n')
            lineStart = lineEnd + 1
        }
        return out.toString()
    }
}

object DocLayout {

    fun formatsToString(list: List<ParaFormat>) = list.joinToString(";") { it.encode() }
    fun formatsFromString(s: String) = s.split(';').map { ParaFormat.decode(it) }

    /** List labels ("1.", "a.", "•", …) for each line, empty for non-list lines. */
    fun labels(lines: List<String>, formats: List<ParaFormat>): List<String> {
        val counters = IntArray(MAX_LEVEL + 1)
        return lines.indices.map { i ->
            val f = formats.getOrElse(i) { ParaFormat.Default }
            val lvl = f.level.coerceIn(0, MAX_LEVEL)
            when (f.list) {
                ListKind.Number -> {
                    counters[lvl]++
                    for (l in lvl + 1..MAX_LEVEL) counters[l] = 0
                    numberLabel(counters[lvl], lvl)
                }
                ListKind.Bullet -> {
                    for (l in lvl + 1..MAX_LEVEL) counters[l] = 0
                    BULLETS[lvl % BULLETS.size]
                }
                ListKind.None -> {
                    // A normal paragraph ends the list; blank lines don't.
                    if (lines[i].isNotBlank()) counters.fill(0)
                    ""
                }
            }
        }
    }

    /** Whether a paragraph gap is shown after line [i] (blank lines already act as gaps). */
    fun gapAfter(lines: List<String>, i: Int): Boolean =
        i < lines.lastIndex && lines[i].isNotBlank() && lines[i + 1].isNotBlank()

    /** Plain-text rendering including list numbers and indentation (for copy/share/.txt). */
    fun plainText(text: String, formats: List<ParaFormat>): String {
        val lines = text.split('\n')
        val labels = labels(lines, formats)
        return lines.indices.joinToString("\n") { i ->
            val f = formats.getOrElse(i) { ParaFormat.Default }
            val indent = "    ".repeat(f.level)
            if (labels[i].isEmpty()) indent + lines[i] else indent + labels[i] + " " + lines[i]
        }
    }

    /** Line indices covered by the character range [start, end]. */
    fun lineRange(text: String, start: Int, end: Int): IntRange {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        var first = 0
        for (k in 0 until s) if (text[k] == '\n') first++
        var last = first
        for (k in s until e) if (text[k] == '\n') last++
        return first..last
    }

    /**
     * Re-aligns [formats] after the text changed from [old] to [new].
     * Unchanged lines at the start and end keep their format; edited lines keep the format
     * of the line they replaced; brand-new lines continue the previous line's format
     * (or get the default if [inherit] is false, e.g. for newly scanned text).
     */
    fun syncFormats(old: String, new: String, formats: List<ParaFormat>, inherit: Boolean): List<ParaFormat> {
        val o = old.split('\n')
        val n = new.split('\n')
        val f = List(o.size) { formats.getOrElse(it) { ParaFormat.Default } }
        if (old == new) return f

        val min = minOf(o.size, n.size)
        var p = 0
        while (p < min && o[p] == n[p]) p++
        var s = 0
        while (s < min - p && o[o.size - 1 - s] == n[n.size - 1 - s]) s++

        val result = ArrayList<ParaFormat>(n.size)
        for (i in 0 until p) result += f[i]
        val oldMid = o.size - p - s
        val newMid = n.size - p - s
        for (k in 0 until newMid) {
            result += when {
                k < oldMid -> f[p + k]
                !inherit -> ParaFormat.Default
                else -> result.lastOrNull()?.continuation() ?: ParaFormat.Default
            }
        }
        for (i in o.size - s until o.size) result += f[i]
        return result
    }

    // --- Capitalisation -----------------------------------------------------

    /** Changes case without changing the text length (so formatting and selection stay valid). */
    fun changeCase(s: String, mode: CaseMode): String {
        val c = s.toCharArray()
        when (mode) {
            CaseMode.Upper -> for (i in c.indices) c[i] = Character.toUpperCase(c[i])
            CaseMode.Lower -> for (i in c.indices) c[i] = Character.toLowerCase(c[i])
            CaseMode.Title -> for (i in c.indices) {
                val wordStart = i == 0 || c[i - 1].isWhitespace() || c[i - 1] in "(\"“‘'-/"
                c[i] = if (wordStart) Character.toTitleCase(c[i]) else Character.toLowerCase(c[i])
            }
            CaseMode.Sentence -> {
                var startOfSentence = true
                for (i in c.indices) {
                    val ch = c[i]
                    if (ch.isLetter()) {
                        val standaloneI = (ch == 'i' || ch == 'I') &&
                            (i == 0 || !c[i - 1].isLetterOrDigit()) &&
                            (i == c.lastIndex || !c[i + 1].isLetterOrDigit())
                        c[i] = if (startOfSentence || standaloneI) Character.toUpperCase(ch)
                        else Character.toLowerCase(ch)
                        startOfSentence = false
                    } else if (ch == '\n' || ch in ".!?") {
                        startOfSentence = true
                    } else if (ch.isDigit()) {
                        startOfSentence = false
                    }
                }
            }
        }
        return String(c)
    }

    // --- Auto spacing / tidy ------------------------------------------------

    private val bulletRegex = Regex("""^[•●○◦▪■►\-*–]\s+(.+)$""")
    private val numberRegex = Regex("""^\(?\d{1,3}[.)]\s+(.+)$""")
    private val spacesRegex = Regex("""[ \t ]+""")
    private val spaceBeforePunct = Regex(""" +([,.;:!?)])""")

    /**
     * Cleans up OCR text: joins lines that were wrapped mid-sentence into proper paragraphs,
     * re-joins hyphenated words, removes duplicate spaces and empty lines (paragraph spacing
     * is handled by the spacing setting instead), and turns "•", "-", "1." markers into lists.
     */
    fun tidy(text: String, formats: List<ParaFormat>): Doc {
        val lines = text.split('\n')
        val outLines = ArrayList<StringBuilder>()
        val outFmt = ArrayList<ParaFormat>()
        var open = false // can the last paragraph take a wrapped continuation line?

        for (i in lines.indices) {
            var line = lines[i].replace(spacesRegex, " ").trim().replace(spaceBeforePunct, "$1")
            var f = formats.getOrElse(i) { ParaFormat.Default }
            if (line.isEmpty()) { open = false; continue }

            var detectedList = false
            if (f.list == ListKind.None) {
                bulletRegex.find(line)?.let {
                    f = f.copy(list = ListKind.Bullet); line = it.groupValues[1]; detectedList = true
                } ?: numberRegex.find(line)?.let {
                    f = f.copy(list = ListKind.Number); line = it.groupValues[1]; detectedList = true
                }
            }

            val prev = outLines.lastOrNull()
            val canJoin = open && prev != null && !detectedList &&
                f.list == ListKind.None && f.kind == ParaKind.Normal &&
                outFmt.last().kind == ParaKind.Normal && looksWrapped(prev, line)

            if (canJoin) {
                val hyphenated = prev!!.length > 1 && prev.last() == '-' &&
                    prev[prev.length - 2].isLetter() && line.first().isLowerCase()
                if (hyphenated) prev.setLength(prev.length - 1) else prev.append(' ')
                prev.append(line)
            } else {
                outLines += StringBuilder(line)
                outFmt += f
            }
            open = true
        }
        if (outLines.isEmpty()) return Doc("", listOf(ParaFormat.Default))
        return Doc(outLines.joinToString("\n"), outFmt)
    }

    private fun looksWrapped(prev: CharSequence, next: String): Boolean {
        val endsSentence = prev.lastOrNull()?.let { it in ".!?:;" } ?: true
        return !endsSentence || next.first().isLowerCase()
    }

    // --- Labels ---------------------------------------------------------------

    private val BULLETS = listOf("•", "◦", "▪")

    private fun numberLabel(n: Int, level: Int): String = when (level % 3) {
        0 -> "$n."
        1 -> "${letters(n)}."
        else -> "${roman(n)}."
    }

    private fun letters(n: Int): String {
        var x = n
        val sb = StringBuilder()
        while (x > 0) {
            x--
            sb.append('a' + x % 26)
            x /= 26
        }
        return sb.reverse().toString()
    }

    private fun roman(n: Int): String {
        if (n <= 0 || n >= 4000) return n.toString()
        val values = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
        val symbols = arrayOf("m", "cm", "d", "cd", "c", "xc", "l", "xl", "x", "ix", "v", "iv", "i")
        var x = n
        val sb = StringBuilder()
        for (k in values.indices) while (x >= values[k]) { sb.append(symbols[k]); x -= values[k] }
        return sb.toString()
    }
}
