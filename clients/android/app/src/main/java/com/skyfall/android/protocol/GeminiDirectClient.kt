package com.skyfall.android.protocol

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GeminiResult(
    val ok: Boolean,
    val summary: String,
    val action: String = "note",
    val risky: Boolean = false,
    val error: String? = null
)

/**
 * Direct REST client for Google Gemini using the user's own Google API key.
 * Lets the Android app plan and respond without requiring a desktop brain server.
 */
object GeminiDirectClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun planCommand(
        apiKey: String,
        modelSpec: String,
        command: String,
        visibleElements: List<String> = emptyList()
    ): GeminiResult {
        val modelId = modelSpec.removePrefix("gemini:").ifBlank { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"

        val contextBlock = if (visibleElements.isNotEmpty()) {
            "\nVisible screen items: " + visibleElements.take(30).joinToString(" | ")
        } else ""

        val prompt = """
            You are Sky-Fall, a voice-and-screen Android assistant.
            The user said: "$command"$contextBlock
            Respond with a short JSON object ONLY (no markdown fences):
            {"summary": "one clear sentence of what to do", "action": "tap|scroll_down|scroll_up|type|open|ask", "risky": true|false}
            Set risky=true for deleting data, sending messages, payments, or uninstalling apps.
        """.trimIndent()

        val bodyJson = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", prompt) })
                    })
                })
            })
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey.trim())
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = try {
                        JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Exception) { "" }
                    return GeminiResult(
                        ok = false,
                        summary = "",
                        error = errMsg.ifBlank { "Gemini API error (HTTP ${response.code})" }
                    )
                }

                val root = JSONObject(raw)
                val text = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                    .trim()

                val cleaned = text
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()

                try {
                    val parsed = JSONObject(cleaned)
                    GeminiResult(
                        ok = true,
                        summary = parsed.optString("summary", cleaned.ifBlank { "Planned action for: $command" }),
                        action = parsed.optString("action", "note"),
                        risky = parsed.optBoolean("risky", false)
                    )
                } catch (_: Exception) {
                    GeminiResult(
                        ok = true,
                        summary = text.ifBlank { "Gemini responded for: $command" },
                        action = "note",
                        risky = false
                    )
                }
            }
        } catch (e: Exception) {
            GeminiResult(
                ok = false,
                summary = "",
                error = e.message ?: "Network error contacting Google Gemini API"
            )
        }
    }
}
