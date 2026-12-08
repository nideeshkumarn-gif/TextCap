package com.textcap.app

/**
 * Fixes common on-device OCR mistakes, mainly "/" read as "I", "l", "|" or "1".
 * Only changes text where the pattern is unambiguous (dates, known abbreviations).
 */
object OcrFixes {

    /** Known terms that contain "/". Users can add more in Settings (words with "/"). */
    private val SLASH_TERMS = listOf(
        "DIL/SIL", "M/O", "F/O", "S/O", "W/O", "D/O", "C/O", "H/O", "K/C/O", "R/O", "N/A", "A/C",
        "PET/CT", "SPECT/CT", "NK/DVR", "SEP/DVR", "HAV/DVR", "NK/CLK", "HAV/CLK", "SEP/CLK", "L/NK", "NB/SUB",
        "SERVING/ECHS", "ECHS/SERVING", "SERVING/ECHS/NON", "MLC/CONNECTING", "OFFRS/OFFRS", "STAFF/STAFF",
        "B/L", "U/L", "L/E", "U/E", "B/W", "I/V", "I/M", "S/C", "P/A", "P/R", "P/V", "O/E", "C/S", "H/E",
        "TDS/BD", "MG/DL", "MMOL/L", "G/DL", "U/L", "IU/L", "NG/ML", "MBQ/KG", "MCI/KG", "ML/MIN",
        "AND/OR", "Y/O", "YRS/M", "M/F",
    )

    var extraTerms: List<String> = emptyList()

    private val SLASHISH = "[/Il|1]"

    private fun termRegex(term: String): Regex {
        val parts = term.split('/').map { Regex.escape(it) }
        // e.g. DIL/SIL -> \bDIL[/Il|1]SIL\b (case-insensitive)
        return Regex("(?<![A-Za-z0-9])" + parts.joinToString(SLASHISH) + "(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
    }

    private val compiled by lazy { SLASH_TERMS.distinct().sortedByDescending { it.length }.map { it to termRegex(it) } }

    // 28I06I2026, 28|06|26, 28l06l2026 -> 28/06/2026  (day/month/year)
    private val DATE = Regex("(?<!\\d)(\\d{1,2})[Il|](\\d{1,2})[Il|](\\d{2,4})(?!\\d)")
    // 02I04, 01I00I00 (counts like "02/04" in reports) — a letter between digits is never right
    private val BETWEEN_DIGITS = Regex("(?<=\\d)[I|](?=\\d)")
    // Report words often joined by "/": SERVINGIECHS -> SERVING/ECHS, ECHSI NON -> ECHS/ NON
    private const val JOIN_WORDS = "SERVING|ECHS|NON|CADET|STAFF|FAMS?|OFFRS|DIL|SIL|CONNECTING|FRESH|FOREIGN|ENTITLED|SELF|RETD"
    private val BEFORE_WORD = Regex("(?<=[A-Z]{2})[I|](?=(?:$JOIN_WORDS)(?:\\b|[I|/]))")
    private val AFTER_WORD = Regex("(?<=SERVING|ECHS|CADET|STAFF|FAMS|OFFRS)[I|](?=[\\s)/])")

    fun apply(text: String): String {
        var t = DATE.replace(text) { "${it.groupValues[1]}/${it.groupValues[2]}/${it.groupValues[3]}" }
        t = BETWEEN_DIGITS.replace(t, "/")
        t = AFTER_WORD.replace(t, "/")
        t = BEFORE_WORD.replace(t, "/")
        val terms = compiled + extraTerms.filter { '/' in it }.map { it.uppercase() to termRegex(it) }
        for ((term, re) in terms) {
            t = re.replace(t) { m -> matchCase(term, m.value) }
        }
        return t
    }

    /** Keeps the case style of what was read (UPPER / lower / Title) while fixing the slashes. */
    private fun matchCase(term: String, found: String): String {
        val letters = found.filter { it.isLetter() && it != 'I' && it != 'l' }
        return when {
            letters.isEmpty() || letters.all { it.isUpperCase() } -> term.uppercase()
            letters.all { it.isLowerCase() } -> term.lowercase()
            else -> term
        }
    }
}
