package com.textcap.app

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
                p.text.trimEnd().endsWith(":") -> true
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
                val endsWithHyphen = sb.endsWith("-") && sb.length > 1 && sb[sb.length - 2].isLetter()
                if (endsWithHyphen && text.first().isLowerCase()) {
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
}
