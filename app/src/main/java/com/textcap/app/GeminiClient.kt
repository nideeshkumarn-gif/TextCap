package com.textcap.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Gemini API client (text in, text out). */
object GeminiClient {

    private const val SYSTEM = """You are a careful medical documentation assistant.
Use only facts that appear in the user's text. Never invent, guess or add findings.
Tags like [P1], [P2] stand for hidden person names and [ID1], [ID2] for hidden ID numbers: copy them exactly as written wherever needed, never change or explain them.
If something is unclear or illegible, write it followed by [?].
Reply with the finished text only — no introduction, no notes, no markdown except *single asterisks* for bold where asked."""

    suspend fun generate(apiKey: String, model: String, instruction: String, text: String): String =
        withContext(Dispatchers.IO) {
            try {
                call(apiKey, model, instruction, text, lowThinking = true)
            } catch (e: IOException) {
                // Older models don't accept the thinking setting — retry without it
                if (e.message.orEmpty().contains("thinking", ignoreCase = true)) call(apiKey, model, instruction, text, lowThinking = false)
                else throw e
            }
        }

    private fun call(apiKey: String, model: String, instruction: String, text: String, lowThinking: Boolean): String {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${model.trim()}:generateContent")
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
                .put(
                    "contents", JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "parts", JSONArray().put(JSONObject().put("text", "$instruction\n\n--- TEXT ---\n$text"))
                        )
                    )
                )
                .put("generationConfig", JSONObject().put("temperature", 0.2).apply {
                    // Summaries don't need deep reasoning: keep "thinking" short for a much faster answer
                    if (lowThinking) put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
                })

            val c = url.openConnection() as HttpURLConnection
            return try {
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 20_000
                c.readTimeout = 180_000
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.setRequestProperty("x-goog-api-key", apiKey.trim())
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = c.responseCode
                val resp = (if (code in 200..299) c.inputStream else c.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(resp).getJSONObject("error").getString("message") }
                        .getOrDefault(resp.take(200))
                    throw IOException("Gemini ($code): $msg")
                }
                val candidates = JSONObject(resp).optJSONArray("candidates")
                if (candidates == null || candidates.length() == 0) throw IOException("Gemini gave no answer (it may have been blocked).")
                val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
                    ?: throw IOException("Gemini gave an empty answer.")
                (0 until parts.length())
                    .map { parts.getJSONObject(it) }
                    .filter { !it.optBoolean("thought", false) }
                    .joinToString("") { it.optString("text") }
                    .trim()
            } finally {
                c.disconnect()
            }
        }
}
