package com.textcap.app

/**
 * Offline formatter for the daily MORNING/EVENING hospital report.
 *
 * Turns ALL-CAPS OCR text into WhatsApp-ready text:
 *  - bold title, bold section headings, bold Diag and Ward
 *  - names / ranks in Title Case, remarks in sentence case
 *  - medical & service abbreviations kept in CAPITALS
 *  - service numbers and units left exactly as printed
 * Nothing is sent anywhere — it runs entirely on the phone.
 */
object ReportFormatter {

    /** Words always kept in capitals. Users can add more via [extraCaps]. */
    private val KEEP_CAPS = """
        DIL SIL MLC ECHS ICU ICCU CCU HDU NICU PICU MICU SICU OT ER DOA DOD BID ECG EKG CT MRI PET USG CXR HB
        HBA1C TLC DLC ESR CRP LFT KFT RFT ABG CBC PCI CABG CAD ACS AWMI IWMI NSTEMI STEMI UA LV LVEF RV COPD ADHF
        PPI HTN DM CKD AKI ESRD CVA TIA GBS UTI URTI LRTI TB HIV HBSAG HCV PAOD DVT PE AF SVT VT HL NHL CML CLL AML
        GI GERD IBS IBD CSF CNS SAH SDH EDH ICH RCA LAD LCX OM TVD DVD SVD US RTA GSW NOS II III IV VI MH BH CH HQ
        EME ASC AMC AOC MES INHS IAF NCC OPD IPD DMO RMO SM VSM AVSM PVSM YSM UYSM SC KC MC ECHO DSC PL FOD NE JCO
        NCO OR AFMS RECAT LMA NSAID OA RA SLE ITP DKA HHS CHF MI IHD
    """.trim().split(Regex("\\s+")).toSet()

    /** Words written with only the first letter capital (ranks, titles). */
    private val CAP_WORDS = "RT LT NK SGT DVR CPL SPR GNR RFN CFN SWR CDR MR MRS DR SMT LNK HAV".split(" ").toSet()

    /** Words always lower case. */
    private val LOWER = "HRS YRS HR YR INV TFR WITH".split(" ").toSet()

    private val VOWELS = "AEIOUY".toSet()

    /** Extra abbreviations the user adds in Settings (upper case). */
    var extraCaps: Set<String> = emptySet()

    private fun wordCase(w: String, title: Boolean): String {
        if (w.any { it.isDigit() }) return w.uppercase()
        val u = w.uppercase()
        return when {
            u in KEEP_CAPS || u in extraCaps -> u
            u in CAP_WORDS -> cap(u.lowercase())
            u in LOWER -> u.lowercase()
            u.length <= 4 && u.none { it in VOWELS } -> u // looks like an abbreviation: DSC, PL, HQ
            title -> cap(u.lowercase())
            else -> u.lowercase()
        }
    }

    private fun cap(s: String) = s.replaceFirstChar { it.uppercaseChar() }

    private val WORD = Regex("[A-Za-z0-9]+")
    private val SENTENCE_START = Regex("(^|[.!?]\\s+|\\d\\.\\s*)([a-z])")

    /** Sentence case (or Title Case) that keeps abbreviations. */
    fun smartCase(text: String, title: Boolean = false): String {
        var out = WORD.replace(text) { wordCase(it.value, title) }
        if (!title) out = SENTENCE_START.replace(out) { it.groupValues[1] + it.groupValues[2].uppercase() }
        return out
    }

    private fun tidy(s: String): String = s.replace("*", "")
        .replace(Regex("\\s+"), " ")
        .replace(Regex("\\(\\s+"), "(")
        .replace(Regex("\\s+\\)"), ")")
        .trim(' ', ',')

    private val KEYS = listOf(
        "age" to "AGE", "no" to "NO", "rank" to "RANK", "name" to "NAME", "unit" to "UNIT",
        "diag" to "DIAG", "placed" to "PLACED\\s+ON\\s*-?\\s*(?:SIL|DIL)",
        "doa" to "DOA(?:\\s*\\+\\s*(?:SIL|DIL))?", "ward" to "WARD",
    )
    private val KEY_RE = Regex(
        "(?:^|(?<=[,\\s]))(" + KEYS.joinToString("|") { (k, p) -> "(?<$k>$p)" } +
            ")\\b(?:\\s*[-:]\\s*|\\s+(?=\\d))",
        RegexOption.IGNORE_CASE
    )

    private fun formatRelation(raw: String): String {
        val s = tidy(raw)
        val m = Regex("([A-Z]/O)\\s*\\((.*)\\)", RegexOption.IGNORE_CASE).matchEntire(s)
        return if (m != null) "${m.groupValues[1].uppercase()} (${smartCase(m.groupValues[2], true)})"
        else smartCase(s, true)
    }

    private fun formatEntry(letter: String, rawBody: String): String {
        val body = tidy(rawBody)
        val matches = KEY_RE.findAll(body).toList()
        if (matches.isEmpty()) return "(${letter.lowercase()}) ${smartCase(body)}"

        val parts = mutableListOf<String>()
        val pre = body.substring(0, matches.first().range.first).trim(' ', ',')
        pre.split(Regex(",\\s*(?![^()]*\\))")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { p ->
            if (p.startsWith("(") && p.endsWith(")") && !p.uppercase().contains("/O"))
                parts += "(" + smartCase(p.substring(1, p.length - 1), true) + ")"
            else parts += formatRelation(p)
        }

        matches.forEachIndexed { i, m ->
            val key = KEYS.first { (k, _) -> m.groups[k] != null }.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else body.length
            var v = body.substring(m.range.last + 1, end).trim(' ', ',')
            val label = tidy(m.groupValues[1]).uppercase()
            when (key) {
                "age" -> parts += "Age – " + v.replace(Regex("(\\d+)\\s*YRS?", RegexOption.IGNORE_CASE), "$1 yrs")
                "no" -> parts += "No – ${v.uppercase()}"
                "rank" -> parts += "Rank – ${smartCase(v, true)}"
                "name" -> parts += "Name – ${smartCase(v, true)}"
                "unit" -> parts += "Unit – ${v.uppercase()}"
                "diag" -> parts += "*Diag – ${smartCase(v).trimEnd('.', ',', ' ')}*"
                "doa", "placed" -> {
                    val lab = if (key == "doa") "DOA" + label.replace(Regex("\\s*\\+\\s*"), " + ").substring(3)
                    else "Placed on " + Regex("SIL|DIL").findAll(label).last().value
                    v = v.replace(Regex("(\\d{3,4})\\s*HRS", RegexOption.IGNORE_CASE), "$1 hrs")
                        .replace(Regex("\\sAT\\s", RegexOption.IGNORE_CASE), " at ")
                    parts += "$lab – $v"
                }
                "ward" -> {
                    val idx = v.indexOf('(')
                    val ward = (if (idx >= 0) v.substring(0, idx) else v).trim(' ', '.', ',')
                    val extra = (if (idx >= 0) v.substring(idx) else "").trim(' ', '.', ',')
                    var w = "*Ward – ${smartCase(ward, true)}*"
                    if (extra.isNotEmpty()) {
                        w += " " + Regex("\\(\\s*([a-z])").replace(smartCase(extra)) { "(" + it.groupValues[1].uppercase() }
                    }
                    parts += w
                }
            }
        }
        return "(${letter.lowercase()}) " + parts.joinToString(", ") + "."
    }

    private fun formatHeader(num: String, raw: String): String {
        var r = tidy(raw).replace(Regex("\\s*/\\s*"), "/")
            .replace(Regex("\\s+-\\s*|\\s*-\\s+"), " – ")
        var s = smartCase(r)
        s = cap(s)
        s = Regex("\\(([^)]*)\\)").replace(s) { m ->
            "(" + m.groupValues[1].split("/").joinToString("/") { cap(it) } + ")"
        }
        s = s.replace("– nil", "– Nil")
        return "*($num) $s*"
    }

    /** Main entry point: raw OCR text in, WhatsApp-ready text out. */
    fun format(raw: String): String {
        val lines = raw.replace("\r", "").replace("*", "").split("\n")
        val tailIndex = lines.indexOfFirst { Regex("\\s*(REGARDS|WITH REGARDS|THANKS)", RegexOption.IGNORE_CASE).containsMatchIn(it.take(20)) && it.trim().length < 20 }
            .let { if (it < 0) lines.size else it }
        val bodyLines = lines.subList(0, tailIndex)
        val tail = lines.subList(tailIndex, lines.size)

        var stream = bodyLines.joinToString("\n") { it.trim() }
            .replace(Regex("-\\s*\\n\\s*"), "-")      // re-join words split at a hyphen
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
        stream = stream.replace(Regex("\\s*(\\(\\d{1,2}\\)\\.?)\\s"), "\n$1 ")
        stream = stream.replace(
            Regex("\\s*\\(([A-Za-z])\\)\\s*(?=\\(|SELF|[A-Z]/O)", RegexOption.IGNORE_CASE), "\n($1) "
        )
        for (kw in listOf("(?:MORNING|EVENING|DAILY)\\S*\\s+(?:\\S+\\s+)?REPORT", "TOTAL ADMISSION", "TOTAL DISCHARGE")) {
            stream = Regex("\\s*\\b($kw)", RegexOption.IGNORE_CASE).replaceFirst(stream, "\n$1")
        }

        val out = mutableListOf<String>()
        for (seg in stream.split("\n").map { it.trim() }.filter { it.isNotEmpty() }) {
            val sec = Regex("\\((\\d{1,2})\\)\\.?\\s*(.*)").matchEntire(seg)
            val ent = Regex("\\(([A-Za-z])\\)\\s*(.*)").matchEntire(seg)
            when {
                sec != null -> { out += ""; out += formatHeader(sec.groupValues[1], sec.groupValues[2]) }
                ent != null -> { out += ""; out += formatEntry(ent.groupValues[1], ent.groupValues[2]) }
                Regex("REPORT", RegexOption.IGNORE_CASE).containsMatchIn(seg) -> {
                    val s = smartCase(tidy(seg), true).replace(" As On", " as on").replace(" - ", " ")
                    out += ""; out += "*$s*"
                }
                Regex("^TOTAL", RegexOption.IGNORE_CASE).containsMatchIn(seg) -> {
                    if (out.isEmpty() || !out.last().startsWith("Total")) out += ""
                    out += smartCase(seg).replace(Regex("\\s+"), " ")
                }
                else -> out += smartCase(tidy(seg), true)
            }
        }
        if (tail.isNotEmpty()) {
            out += ""
            tail.filter { it.isNotBlank() }.forEach { out += smartCase(tidy(it), true).replace(" Of ", " of ") }
        }
        return out.joinToString("\n").trim() + "\n"
    }
}
