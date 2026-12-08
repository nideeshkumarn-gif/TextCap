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
        DOI TOI MOI POI PS PIN FMN WD BDE REGT RR EC SC EAC CC RWSC FBSU AMW SOL HTN BMT OPTD WO JC AV I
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
        "mlcno" to "MLC\\s*NO\\.?", "mlcat" to "MLC\\s+INITIATED\\s+AT",
        "removed" to "(?:AND\\s+)?REMOVED\\s+FROM\\s*-?\\s*(?:SIL|DIL)",
        "age" to "AGE", "no" to "NO", "rank" to "RANK", "name" to "NAME", "unit" to "UNIT", "fmn" to "FMN",
        "diag" to "DIAG|DIA", "placed" to "PLACED\\s+ON\\s*-?\\s*(?:SIL|DIL)",
        "doa" to "DOA(?:\\s*\\+\\s*(?:SIL|DIL))?", "ward" to "WARD",
        "doi" to "DOI", "toi" to "TOI", "moi" to "MOI", "poi" to "POI", "ps" to "PS",
        "distt" to "DISTT", "state" to "STATE", "pin" to "PIN",
    )
    private val SPACE_OK = setOf("name", "rank", "fmn", "unit")
    private val KEY_RE = Regex(
        "(?:^|(?<=[,\\s.]))(?:" + KEYS.joinToString("|") { (k, p) ->
            val sep = if (k in SPACE_OK) "(?:\\s*[-:]\\s*|\\s+(?=[A-Za-z0-9]))" else "(?:\\s*[-:]\\s*|\\s+(?=\\d))"
            "(?<$k>$p)(?![A-Za-z])$sep"
        } + ")",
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
        val preParts = pre.replace(Regex("^\\(\\s*[A-Za-z]\\s*\\)\\s*"), "")       // drop "(a)" — renumbered
            .replace(Regex("\\)\\s*(?=[MFSWD]\\s*/\\s*O)", RegexOption.IGNORE_CASE), "), ")
            .split(Regex("[,.]\\s*(?![^()]*\\))")).map { it.trim() }.filter { it.isNotEmpty() }
        preParts.forEach { p ->
            val isRelation = Regex("^(?:SELF|SELE|SEL|SLF|[MFSWD]\\s*/\\s*O\\b.*)$", RegexOption.IGNORE_CASE).matches(p)
            when {
                isRelation && p.uppercase().startsWith("SE") || p.uppercase() == "SLF" -> parts += "Self"
                isRelation -> parts += formatRelation(p)
                else -> parts += fixCategory(p) ?: smartCase(p, true)
            }
        }

        matches.forEachIndexed { i, m ->
            val key = KEYS.first { (k, _) -> m.groups[k] != null }.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else body.length
            var v = body.substring(m.range.last + 1, end).trim(' ', ',', '.')
            val label = tidy(m.groups[key]!!.value).uppercase()
            when (key) {
                "age" -> parts += "Age – " + v.replace(Regex("(\\d+)\\s*YRS?", RegexOption.IGNORE_CASE), "$1 yrs")
                "no" -> parts += "No – ${v.uppercase()}"
                "rank" -> parts += "Rank – ${smartCase(v, true)}"
                "name" -> parts += "Name – ${smartCase(v, true)}"
                "unit" -> parts += "Unit – ${v.uppercase()}"
                "diag" -> {
                    val d = smartCase(v).trimEnd('.', ',', ' ')
                        .replace(Regex("(\\d)\\.(?=[A-Za-z])"), "$1. ")     // "1.Head" -> "1. Head"
                        .replace(Regex("\\s+,"), ",")
                        .replace(Regex(",(?=\\S)"), ", ")
                    parts += "*Diag – $d*"
                }
                "doa", "placed", "removed" -> {
                    val lab = when (key) {
                        "doa" -> "DOA" + label.replace(Regex("\\s*\\+\\s*"), " + ").substring(3)
                        "placed" -> "Placed on " + Regex("SIL|DIL").findAll(label).last().value
                        else -> "Removed from " + Regex("SIL|DIL").findAll(label).last().value
                    }
                    parts += "$lab – ${timeText(v)}"
                }
                "fmn" -> parts += "Fmn – ${v.uppercase()}"
                "mlcno" -> parts += "*MLC No – ${v.trim('-', ' ')}*"
                "mlcat" -> parts += "MLC initiated at – " + smartCase(v, true).replace(" On ", " on ")
                "doi" -> parts += "DOI – ${timeText(v)}"
                "toi" -> parts += "TOI – ${timeText(v)}"
                "moi" -> parts += "MOI – ${smartCase(v).trimEnd('.')}"
                "poi" -> parts += "POI – ${smartCase(v, true)}"
                "ps" -> parts += "PS – ${smartCase(v, true)}"
                "distt" -> parts += "Distt – ${smartCase(v, true)}"
                "state" -> parts += "State – ${v.uppercase()}"
                "pin" -> parts += "PIN – $v"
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

    /** "07/12/26 AT1201 HRS" -> "07/12/26 at 1201 hrs" */
    private fun timeText(v: String): String =
        v.replace(Regex("\\bAT\\s*(?=\\d)", RegexOption.IGNORE_CASE), "at ")
            .replace(Regex("(\\d{3,4})\\s*HRS", RegexOption.IGNORE_CASE), "$1 hrs")
            .replace(Regex("\\bHRS\\b", RegexOption.IGNORE_CASE), "hrs")
            .replace(Regex("\\sAT\\s", RegexOption.IGNORE_CASE), " at ")
            .trimEnd('.', ',', ' ')

    // ---- Entry repair: categories and relations garbled by OCR --------------------------------
    private val CATEGORIES = listOf("SERVING", "ECHS", "NON ENTITLED", "CADET", "RETD", "FOREIGN NATIONAL")

    private fun distance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    /** "(aENVNO)", "(D(ERVING)", "EO" -> "(Serving)" / "(ECHS)" when close enough. */
    private fun fixCategory(raw: String): String? {
        var letters = raw.replace(Regex("[^A-Za-z ]"), "").trim()
        if (letters.isNotEmpty() && letters[0].isLowerCase()) letters = letters.drop(1)   // stray "(a" marker
        val u = letters.uppercase()
        if (u.isEmpty() || u.length > 20) return null
        val best = CATEGORIES.minByOrNull { distance(u, it) } ?: return null
        val d = distance(u, best)
        val ok = d == 0 || d.toFloat() / maxOf(u.length, best.length) <= 0.6f ||
            (u.length >= 4 && best.contains(u.takeLast(4)))
        if (!ok && u.length in 2..3) {
            // very short garble ("EO"): accept the only category starting with that letter
            val same = CATEGORIES.filter { it.first() == u.first() }
            if (same.size == 1) return "(" + smartCase(same[0], true).replace("Echs", "ECHS") + ")"
        }
        return if (ok) "(" + smartCase(best, true).replace("Echs", "ECHS") + ")" else null
    }

    private val ENTRY_PREFIX = Regex(
        "(?:\\(\\s*[A-Za-z]\\s*\\)\\s*)?" +                                  // (a)
            "(?:(\\([A-Za-z(/ ]{1,20}\\)|[A-Za-z]{2,10})\\s*,?\\s*)?" +           // (SERVING) / EO
            "(SELF|SELE|SEL|SLF|[MFSWD]\\s*/\\s*O\\s*\\([^)]{1,60}\\))\\s*[,.]?\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val AGE_KEY = Regex("(?<![A-Z])AGE\\s*[-:]", RegexOption.IGNORE_CASE)

    /**
     * Splits a section's text into patient entries. Every entry has exactly one "AGE-" field,
     * so each AGE marks one entry; the entry starts at the category/relation just before it.
     * This works even when OCR loses or garbles the "(a)", "(b)" markers.
     */
    private fun splitEntries(section: String): Pair<String, List<String>> {
        val ages = AGE_KEY.findAll(section).map { it.range.first }.toList()
        if (ages.isEmpty()) return section to emptyList()
        val starts = ages.mapIndexed { i, p ->
            val from = maxOf(if (i == 0) 0 else ages[i - 1], p - 90)
            val window = section.substring(from, p)
            val m = ENTRY_PREFIX.find(window)
            var start = if (m != null) from + m.range.first else p
            // also take a "(x)" marker that sits right before the prefix
            val before = section.substring(maxOf(0, start - 6), start)
            Regex("\\(\\s*[A-Za-z]\\s*\\)\\s*$").find(before)?.let { start -= before.length - it.range.first }
            start
        }
        val head = section.substring(0, starts[0]).trim()
        val entries = starts.mapIndexed { i, st ->
            section.substring(st, if (i + 1 < starts.size) starts[i + 1] else section.length).trim()
        }
        return head to entries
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
    /** Default text put at the start of the formatted report ({SESSION} and {date} are filled in). */
    const val DEFAULT_HEADER = "Jai Hind Sir\n\n{SESSION} REPORT as on {date}\n\nAvl beds: 760\nRemd: __\nNew admission: __\n" +
        "Discharge: __\nBed occupancy: __%\nDeath- __\nMLC- __\nAir evacuation -Nil\nHospital staff- __"

    /** Default text put at the end of the formatted report. */
    const val DEFAULT_FOOTER = "Regards\nLt Col Harish Kumar P\nDMO"

    private val MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    /** "AS ON - 07/12/2026" -> "7 December 2026" (today's date if the report has none). */
    fun reportDate(raw: String): String {
        val m = Regex("AS\\s*ON\\s*[-:]?\\s*(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})", RegexOption.IGNORE_CASE).find(raw)
        val (d, mo, y) = if (m != null) {
            val yy = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
            Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), yy)
        } else {
            val c = java.util.Calendar.getInstance()
            Triple(c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.YEAR))
        }
        return if (mo in 1..12) "$d ${MONTHS[mo - 1]} $y" else "$d/$mo/$y"
    }

    /** MORNING or EVENING: from the report title, else from the time of day (before 3 pm = morning). */
    fun reportSession(raw: String): String {
        val title = raw.lineSequence().firstOrNull { Regex("REPORT", RegexOption.IGNORE_CASE).containsMatchIn(it) }?.uppercase() ?: ""
        val morning = "MORNING" in title
        val evening = "EVENING" in title
        return when {
            morning && !evening -> "MORNING"
            evening && !morning -> "EVENING"
            else -> if (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) < 15) "MORNING" else "EVENING"
        }
    }

    private fun fillTemplate(t: String, raw: String): String {
        val session = reportSession(raw)
        return t.replace("{SESSION}", session)
            .replace("{Session}", session.lowercase().replaceFirstChar { it.uppercase() })
            .replace("{session}", session.lowercase())
            .replace("{date}", reportDate(raw))
    }

    /**
     * Formats the report and wraps it in the start / end texts.
     * The report's own title, greeting and sign-off are dropped so nothing appears twice.
     */
    fun format(raw: String, header: String, footer: String): String {
        val body = format(raw, dropTitle = header.isNotBlank(), dropSignOff = footer.isNotBlank()).trim()
        val parts = listOfNotNull(
            fillTemplate(header, raw).trim().takeIf { it.isNotEmpty() },
            body.takeIf { it.isNotEmpty() },
            fillTemplate(footer, raw).trim().takeIf { it.isNotEmpty() },
        )
        return parts.joinToString("\n\n") + "\n"
    }

    fun format(raw: String, dropTitle: Boolean = false, dropSignOff: Boolean = false): String {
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
        // Split each section into patient entries using the AGE fields (robust to lost "(a)" markers)
        stream = stream.split("\n").joinToString("\n") { seg ->
            if (!Regex("^\\(\\d{1,2}\\)").containsMatchIn(seg.trim())) return@joinToString seg
            val (head, entries) = splitEntries(seg)
            (listOf(head) + entries.map { "\u0001$it" }).joinToString("\n")
        }
        for (kw in listOf("(?:MORNING|EVENING|DAILY)\\S*\\s+(?:\\S+\\s+)?REPORT", "TOTAL ADMISSION", "TOTAL DISCHARGE")) {
            stream = Regex("\\s*\\b($kw)", RegexOption.IGNORE_CASE).replaceFirst(stream, "\n$1")
        }

        val out = mutableListOf<String>()
        var letter = 'a'
        for (seg in stream.split("\n").map { it.trim() }.filter { it.isNotEmpty() }) {
            val sec = Regex("\\((\\d{1,2})\\)\\.?\\s*(.*)").matchEntire(seg)
            val isEntry = seg.startsWith("\u0001")
            when {
                isEntry -> {
                    out += ""; out += formatEntry(letter.toString(), seg.drop(1))
                    letter++
                }
                sec != null -> {
                    letter = 'a'
                    out += ""; out += formatHeader(sec.groupValues[1], sec.groupValues[2])
                }
                Regex("REPORT", RegexOption.IGNORE_CASE).containsMatchIn(seg) -> {
                    if (!dropTitle) {
                        val s = smartCase(tidy(seg), true).replace(" As On", " as on").replace(" - ", " ")
                        out += ""; out += "*$s*"
                    }
                }
                dropTitle && Regex("^\\s*JAI\\s+HIND", RegexOption.IGNORE_CASE).containsMatchIn(seg) -> {}
                Regex("^TOTAL", RegexOption.IGNORE_CASE).containsMatchIn(seg) -> {
                    if (out.isEmpty() || !out.last().startsWith("Total")) out += ""
                    out += smartCase(seg).replace(Regex("\\s+"), " ")
                }
                else -> out += smartCase(tidy(seg), true)
            }
        }
        if (tail.isNotEmpty() && !dropSignOff) {
            out += ""
            tail.filter { it.isNotBlank() }.forEach { out += smartCase(tidy(it), true).replace(" Of ", " of ") }
        }
        return out.joinToString("\n").trim() + "\n"
    }
}
