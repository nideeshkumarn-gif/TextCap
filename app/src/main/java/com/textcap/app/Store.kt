package com.textcap.app

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One item in the Recent list. */
data class Entry(
    val id: String,
    val created: Long,
    val updated: Long,
    val kind: String,          // "Scan", "Daily report", or the AI prompt name
    val text: String,
    val formats: String,       // DocLayout.formatsToString(...)
    val thumb: String?,        // file name of the thumbnail, if any
    val spans: String = "",    // InlineSpans.encode(...) — word-level bold/italic/underline
) {
    val title: String
        get() = text.lineSequence().map { it.replace("*", "").trim() }.firstOrNull { it.isNotEmpty() }?.take(60) ?: "(empty)"

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("created", created).put("updated", updated).put("kind", kind)
        .put("text", text).put("formats", formats).put("thumb", thumb ?: "").put("spans", spans)

    companion object {
        fun fromJson(o: JSONObject) = Entry(
            id = o.getString("id"),
            created = o.optLong("created"),
            updated = o.optLong("updated"),
            kind = o.optString("kind", "Scan"),
            text = o.optString("text"),
            formats = o.optString("formats"),
            thumb = o.optString("thumb").ifBlank { null },
            spans = o.optString("spans"),
        )
    }
}

/** Keeps the Recent list as small JSON files inside the app's private storage. */
object HistoryStore {
    private fun dir(ctx: Context) = File(ctx.filesDir, "history").apply { mkdirs() }

    fun list(ctx: Context): List<Entry> =
        dir(ctx).listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { Entry.fromJson(JSONObject(it.readText())) }.getOrNull() }
            .sortedByDescending { it.updated }

    fun save(ctx: Context, e: Entry) {
        File(dir(ctx), "${e.id}.json").writeText(e.toJson().toString())
    }

    fun delete(ctx: Context, e: Entry) {
        File(dir(ctx), "${e.id}.json").delete()
        e.thumb?.let { File(dir(ctx), it).delete() }
    }

    fun thumbFile(ctx: Context, name: String) = File(dir(ctx), name)

    /** Saves a small JPEG preview and returns its file name. */
    fun saveThumb(ctx: Context, id: String, bmp: Bitmap): String {
        val scale = 240f / maxOf(bmp.width, bmp.height)
        val small = if (scale < 1f)
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
        else bmp
        val name = "$id.jpg"
        File(dir(ctx), name).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        return name
    }

    fun newId() = System.currentTimeMillis().toString()
}

/** A saved AI instruction ("My prompts"). */
data class Prompt(val id: String, val name: String, val instruction: String, val mask: Boolean = true) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("instruction", instruction).put("mask", mask)

    companion object {
        fun fromJson(o: JSONObject) = Prompt(o.getString("id"), o.getString("name"), o.getString("instruction"), o.optBoolean("mask", true))

        val DEFAULTS = listOf(
            Prompt(
                "history", "Clinical history (paragraphs)",
                """
                Write the clinical history for a PET/CT report from the documents below.
                Write 2 to 3 concise paragraphs of continuous clinical prose. No headings, no bullet points, no title.
                Paragraph 1: diagnosis, histopathology / staging and all treatment so far, with dates.
                Paragraph 2: relevant previous imaging and laboratory results in date order, with dates and values.
                Paragraph 3: current complaints and the indication for this PET/CT, only if stated.
                Use standard medical abbreviations. Leave out names, ID numbers, addresses and phone numbers.
                """.trimIndent()
            ),
            Prompt(
                "headings", "Headings & normal case",
                """
                Reformat the text below. Convert ALL CAPITALS to normal sentence case, keeping medical and military
                abbreviations (e.g. CT, PET/CT, ICU, COPD, DIL, SIL, ECHS, Lt Col) in their usual capitals.
                Organise it under short clear headings, each heading on its own line wrapped in single asterisks
                like *Heading* (WhatsApp bold). Keep every fact, number and date exactly as given. Do not add anything.
                """.trimIndent()
            ),
        )
    }
}

/** Simple settings storage. */
class AppPrefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("textcap", Context.MODE_PRIVATE)

    var apiKey: String
        get() = p.getString("apiKey", "") ?: ""
        set(v) = p.edit().putString("apiKey", v.trim()).apply()

    var model: String
        get() = p.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) = p.edit().putString("model", v.trim().ifBlank { DEFAULT_MODEL }).apply()

    var autoDrive: Boolean
        get() = p.getBoolean("autoDrive", false)
        set(v) = p.edit().putBoolean("autoDrive", v).apply()

    /** Text added at the start / end of every formatted daily report. */
    var reportHeader: String
        get() = p.getString("reportHeader", null) ?: ReportFormatter.DEFAULT_HEADER
        set(v) = p.edit().putString("reportHeader", v).apply()

    var reportFooter: String
        get() = p.getString("reportFooter", null) ?: ReportFormatter.DEFAULT_FOOTER
        set(v) = p.edit().putString("reportFooter", v).apply()

    var themeMode: ThemeMode
        get() = p.getString("themeMode", null)?.let { s -> ThemeMode.entries.firstOrNull { it.name == s } } ?: ThemeMode.System
        set(v) = p.edit().putString("themeMode", v.name).apply()

    var palette: AppPalette
        get() = p.getString("palette", null)?.let { s -> AppPalette.entries.firstOrNull { it.name == s } } ?: AppPalette.Wallpaper
        set(v) = p.edit().putString("palette", v.name).apply()

    /** How scanned text is arranged (paragraphs / keep lines / keep layout). */
    var layoutMode: LayoutMode
        get() = p.getString("layoutMode", null)
            ?.let { s -> LayoutMode.entries.firstOrNull { it.name == s } }
            ?: if (p.getBoolean("joinLines", true)) LayoutMode.Paragraphs else LayoutMode.Lines
        set(v) = p.edit().putString("layoutMode", v.name).apply()

    /** Extra words containing "/" that OCR should repair (e.g. "NB/SUB"). */
    var slashWords: String
        get() = p.getString("slashWords", "") ?: ""
        set(v) = p.edit().putString("slashWords", v).apply()

    fun slashWordList(): List<String> =
        slashWords.split(Regex("[\\s,]+")).map { it.trim() }.filter { '/' in it }

    var cropFirst: Boolean
        get() = p.getBoolean("cropFirst", true)
        set(v) = p.edit().putBoolean("cropFirst", v).apply()

    var driveFolderId: String
        get() = p.getString("driveFolderId", "") ?: ""
        set(v) = p.edit().putString("driveFolderId", v).apply()

    var extraCaps: String
        get() = p.getString("extraCaps", "") ?: ""
        set(v) = p.edit().putString("extraCaps", v).apply()

    var prompts: List<Prompt>
        get() {
            val s = p.getString("prompts", null) ?: return Prompt.DEFAULTS
            return runCatching {
                val a = JSONArray(s); (0 until a.length()).map { Prompt.fromJson(a.getJSONObject(it)) }
            }.getOrDefault(Prompt.DEFAULTS)
        }
        set(v) = p.edit().putString("prompts", JSONArray().apply { v.forEach { put(it.toJson()) } }.toString()).apply()

    fun extraCapsSet(): Set<String> =
        extraCaps.split(Regex("[\\s,]+")).map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-latest"
    }
}
