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

    // ---- General letter / digit mix-ups in CAPITALS text ----------------------------------
    private val PIPE_IN_WORD = Regex("(?<=[A-Z-])\\|(?=[A-Z])|(?<=[A-Z])\\|(?=[A-Z-])")     // |CU -> ICU
    private val ZERO_IN_WORD = Regex("(?<=[A-Z]{2})0(?=[A-Z])|(?<=[A-Z])0(?=[A-Z]{2})")        // HO0GLY -> HOOGLY
    private val REPORT_LABELS = listOf(
        // misread label -> correct label (only when followed by "-" or ":")
        Regex("\\b(?:D|T|M|P)O[1Il|]?(?=\\s*[-:])") to null,    // DO1-, TO-, PO- -> DOI-, TOI-, POI-
        Regex("\\bEMN(?=\\s*[-:])") to "FMN",
        Regex("\\bFMM(?=\\s*[-:])") to "FMN",
        Regex("\\bDIA(?=\\s*[-:])") to "DIAG",
        Regex("\\bDIAG\\.(?=\\s)") to "DIAG-",
        Regex("\\bUNTI(?=\\s*[-:])") to "UNIT",
        Regex("\\bRANX(?=\\s*[-:])") to "RANK",
        Regex("\\bNAMF(?=\\s*[-:])") to "NAME",
        Regex("\\bWARO(?=\\s*[-:])") to "WARD",
    )
    private val HO_TO_HQ = Regex("\\bHO\\b(?=\\s+(?:\\d|[A-Z]{2}\\b))")         // HO 3 SECTOR, HO SC -> HQ
    private val DIL_SIL = Regex("\\bDI[LUI1|][/Il|1U]?S[IL1|]L\\b")                   // DIUSIL, DILISIL -> DIL/SIL
    private val SPACED_SLASH = Regex("(?<=\\b(?:MLC|DIL|SIL|SERVING|ECHS|STAFF|FAMS|CADET))\\s+[I|l]\\s+(?=(?:CONNECTING|ECHS|SERVING|SIL|STAFF|CADET|NON)\\b)")

    /** É -> E etc., only for capital letters (reports are in CAPITALS). */
    private fun stripCapitalAccents(t: String): String = buildString(t.length) {
        for (ch in t) {
            if (ch.isUpperCase() && ch.code > 127) {
                val base = java.text.Normalizer.normalize(ch.toString(), java.text.Normalizer.Form.NFD)[0]
                append(if (base in 'A'..'Z') base else ch)
            } else append(ch)
        }
    }

    fun apply(text: String): String {
        var t = stripCapitalAccents(text)
        t = PIPE_IN_WORD.replace(t, "I")
        t = ZERO_IN_WORD.replace(t, "O")
        t = DIL_SIL.replace(t, "DIL/SIL")
        t = SPACED_SLASH.replace(t, " / ")
        for ((re, fix) in REPORT_LABELS) {
            t = re.replace(t) { m -> fix ?: (m.value.first() + "OI") }
        }
        t = HO_TO_HQ.replace(t, "HQ")
        t = DATE.replace(t) { "${it.groupValues[1]}/${it.groupValues[2]}/${it.groupValues[3]}" }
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
