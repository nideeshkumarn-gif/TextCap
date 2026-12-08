package com.textcap.app

/** How scanned text is arranged. */
enum class LayoutMode(val label: String) {
    Paragraphs("Paragraphs"),   // printed lines re-joined into flowing paragraphs
    Lines("Keep lines"),        // one printed line per line
    Layout("Keep layout"),      // rows and columns rebuilt from positions (tables, forms)
}

/** One line of OCR text with its position on the page (pixels). */
data class OcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val block: Int,
)

/**
 * Turns OCR lines (one per printed line) back into flowing paragraphs.
 *
 * A new paragraph starts when:
 *  - the next line is a list item ("1.", "(a)", "-", "•" …) or the previous line ends with ":"
 *  - the next line is indented (first-line indent)
 *  - the previous line is short and ends a sentence
 *  - there is a clear vertical gap between the lines
 *  - a new OCR block starts (unless the sentence obviously continues)
 * Words split with a hyphen at the end of a line are joined back ("Briga-" + "dier" = "Brigadier").
 */
object TextReflow {

    private val LIST_START = Regex("^(\\(?\\d{1,3}[.)]|\\(?[a-zA-Z][.)]|\\([ivxIVX]{1,4}\\)|[-•*–▪●])\\s")
    private val SENTENCE_END = Regex("[.!?:;\"”’')]$")

    fun reflow(lines: List<OcrLine>): String {
        val ls = lines.filter { it.text.isNotBlank() }
        if (ls.isEmpty()) return ""
        val heights = ls.map { it.bottom - it.top }.filter { it > 0 }.sorted()
        val h = if (heights.isEmpty()) 20 else heights[heights.size / 2]

        // Column edges per block
        val blockLeft = ls.groupBy { it.block }.mapValues { (_, v) -> v.minOf { it.left } }
        val blockRight = ls.groupBy { it.block }.mapValues { (_, v) -> v.maxOf { it.right } }

        val paras = ArrayList<StringBuilder>()
        var prev: OcrLine? = null
        for (line in ls) {
            val text = line.text.trim()
            val p = prev
            val newPara = when {
                p == null -> true
                LIST_START.containsMatchIn(text) -> true
                p.text.trimEnd().endsWith(":") &&
                    p.right < (blockRight[p.block] ?: p.right) - h * 3 -> true       // short "Heading:" line
                line.block != p.block ->
                    // new block: continue only if the sentence clearly runs on
                    SENTENCE_END.containsMatchIn(p.text.trimEnd()) || !text.first().isLowerCase()
                line.top - p.bottom > h * 0.8 -> true
                line.left - (blockLeft[line.block] ?: line.left) > h * 1.2 -> true          // indented first line
                p.right < (blockRight[p.block] ?: p.right) - h * 3 &&
                    SENTENCE_END.containsMatchIn(p.text.trimEnd()) -> true                  // short last line
                else -> false
            }
            if (newPara) {
                paras += StringBuilder(text)
            } else {
                val sb = paras.last()
                // a full-width line ending in ":" is almost always a misread line-end hyphen
                if (sb.endsWith(":") && text.first().isUpperCase() && sb.length > 1 && sb[sb.length - 2].isUpperCase()) {
                    sb.setLength(sb.length - 1); sb.append('-')
                }
                val endsWithHyphen = sb.endsWith("-") && sb.length > 1 && sb[sb.length - 2].isLetter()
                if (endsWithHyphen && sb[sb.length - 2].isUpperCase() && text.first().isUpperCase()) {
                    sb.append(text)                  // CAPITALS: keep the hyphen ("NAME-PRASANTA", "BURN-SECOND")
                } else if (endsWithHyphen && text.first().isLowerCase()) {
                    sb.setLength(sb.length - 1)      // re-join a word broken across lines
                    sb.append(text)
                } else {
                    sb.append(' ').append(text)
                }
            }
            prev = line
        }
        return paras.joinToString("\n") { it.toString() }
    }

    /** One printed line per line, top to bottom, left column before right column. */
    fun keepLines(lines: List<OcrLine>): String = keepLayout(lines, align = false)

    /**
     * Rebuilds the page as rows: pieces of text at the same height go on one line,
     * with spaces standing in for the horizontal gaps (tables, forms, label/value pairs).
     */
    fun keepLayout(lines: List<OcrLine>, align: Boolean = true): String {
        val ls = lines.filter { it.text.isNotBlank() }
        if (ls.isEmpty()) return ""
        val heights = ls.map { it.bottom - it.top }.filter { it > 0 }.sorted()
        val h = if (heights.isEmpty()) 20 else heights[heights.size / 2]
        val widths = ls.filter { it.text.trim().length >= 3 && it.right > it.left }
            .map { (it.right - it.left).toFloat() / it.text.trim().length }.sorted()
        val charW = if (widths.isEmpty()) h * 0.5f else widths[widths.size / 2]
        val minLeft = ls.minOf { it.left }

        // Group into rows by vertical centre
        val rows = ArrayList<MutableList<OcrLine>>()
        for (l in ls.sortedBy { (it.top + it.bottom) / 2 }) {
            val c = (l.top + l.bottom) / 2
            val row = rows.lastOrNull()
            val rc = row?.let { r -> r.sumOf { (it.top + it.bottom) / 2 } / r.size }
            if (row != null && rc != null && kotlin.math.abs(c - rc) < h * 0.55) row += l else rows += mutableListOf(l)
        }

        val out = StringBuilder()
        var prevBottom: Int? = null
        for (row in rows) {
            val top = row.minOf { it.top }
            if (align && prevBottom != null && top - prevBottom > h * 1.2) out.append('\n')  // keep visible gaps
            val sb = StringBuilder()
            for (l in row.sortedBy { it.left }) {
                val col = if (align) ((l.left - minLeft) / charW).toInt() else 0
                if (sb.isNotEmpty() && !align) sb.append("   ")
                else if (sb.isNotEmpty()) sb.append(if (col - sb.length > 1) " ".repeat(col - sb.length) else "   ")
                else if (col > 0) sb.append(" ".repeat(minOf(col, 40)))
                sb.append(l.text.trim())
            }
            out.append(sb.toString().trimEnd()).append('\n')
            prevBottom = row.maxOf { it.bottom }
        }
        return out.toString().trimEnd('\n')
    }
}
