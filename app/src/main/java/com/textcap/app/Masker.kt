package com.textcap.app

/**
 * Hides patient names and ID numbers before text is sent to an AI service,
 * and puts them back afterwards. Runs entirely on the phone.
 *
 * Names are found from their labels (NAME -, PATIENT:, M/O (...), MR/SMT ...),
 * IDs from their shape (JC678431W, 15443500X, MR02435H, 10-digit phone numbers,
 * UHID / MRN / IP NO values). Every later mention of a found name is hidden too.
 */
class MaskResult(val text: String, val map: Map<String, String>) {
    val count get() = map.size
}

object Masker {

    private val IC = RegexOption.IGNORE_CASE
    private val NAME_STOP = "(?=\\s*(?:,|;|\\n|$|\\bRANK\\b|\\bUNIT\\b|\\bAGE\\b|\\bNO\\b|\\bSEX\\b|\\bDOB\\b))"

    private val NAME_PATTERNS = listOf(
        // NAME - XYZ / PATIENT NAME: XYZ / PT NAME XYZ
        Regex("((?:PATIENT'?S?\\s+|PT\\.?\\s+)?NAME\\s*[-:.]\\s*)([A-Za-z][A-Za-z .']{1,60}?)$NAME_STOP", IC),
        // PATIENT: XYZ
        Regex("((?:PATIENT|PT)\\s*[-:]\\s*)([A-Za-z][A-Za-z .']{1,60}?)$NAME_STOP", IC),
        // M/O (XYZ), F/O (XYZ), S/O, W/O, D/O
        Regex("(\\b[MFSWD]/O\\s*\\(\\s*)([^)]{2,60}?)(?=\\s*\\))", IC),
        // MR / MRS / SHRI / SMT / KUM / MASTER XYZ ABC
        Regex("(\\b(?:MR|MRS|MS|SHRI|SMT|KUM|MASTER|BABY)\\.?\\s+)([A-Za-z]{2,}(?:\\s+[A-Za-z]{2,}){0,2})", IC),
    )

    private val ID_PATTERNS = listOf(
        // labelled hospital numbers
        Regex("((?:UHID|MRN|IP\\s*NO|OP\\s*NO|REG(?:N|ISTRATION)?\\s*NO|CR\\s*NO|SCAN\\s*ID|PET\\s*ID|PATIENT\\s*ID|HOSP(?:ITAL)?\\s*NO)\\.?\\s*[-:.]?\\s*)([A-Za-z0-9/-]*\\d[A-Za-z0-9/-]*)", IC),
        // service / ID numbers: letters + 4 or more digits (+ letter), e.g. JC678431W, MR02435H
        Regex("()(\\b[A-Za-z]{1,4}-?\\d{4,}[A-Za-z]?\\b)"),
        // digits + check letter, e.g. 15443500X, 034567K
        Regex("()(\\b\\d{5,}[A-Za-z]\\b)"),
        // Indian mobile numbers
        Regex("()(\\b(?:\\+?91[- ]?)?[6-9]\\d{9}\\b)"),
        // Aadhaar-style 12 digits in groups
        Regex("()(\\b\\d{4}\\s\\d{4}\\s\\d{4}\\b)"),
    )

    fun mask(input: String): MaskResult {
        val map = LinkedHashMap<String, String>()          // tag -> original
        val byOriginal = HashMap<String, String>()          // ORIGINAL -> tag
        var names = 0
        var ids = 0

        fun tagFor(original: String, isName: Boolean): String {
            val clean = original.trim().replace(Regex("\\s+"), " ")
            return byOriginal.getOrPut(clean.uppercase()) {
                val tag = if (isName) "[P${++names}]" else "[ID${++ids}]"
                map[tag] = clean
                tag
            }
        }

        var t = input
        for (re in NAME_PATTERNS) {
            t = re.replace(t) { m ->
                val name = m.groupValues[2].trim()
                if (name.isBlank() || name.startsWith("[")) m.value
                else m.groupValues[1] + tagFor(name, true)
            }
        }
        // Hide every other mention of the names already found (longest first)
        map.filterKeys { it.startsWith("[P") }.entries.sortedByDescending { it.value.length }.forEach { (tag, name) ->
            if (name.length >= 3) {
                val re = Regex("\\b" + Regex.escape(name).replace(" ", "\\E\\s+\\Q") + "\\b", IC)
                t = re.replace(t, tag)
            }
        }
        for (re in ID_PATTERNS) {
            t = re.replace(t) { m ->
                val id = m.groupValues[2]
                if (id.isBlank()) m.value else m.groupValues[1] + tagFor(id, false)
            }
        }
        return MaskResult(t, map)
    }

    /** Puts the hidden names (in Title Case) and IDs back into the AI's answer. */
    fun unmask(text: String, map: Map<String, String>): String {
        var t = text
        for ((tag, original) in map) {
            val restored = if (tag.startsWith("[P")) ReportFormatter.smartCase(original, title = true) else original
            val inner = Regex.escape(tag.trim('[', ']'))
            t = Regex("\\[\\s*$inner\\s*]").replace(t, Regex.escapeReplacement(restored))
        }
        return t
    }
}
