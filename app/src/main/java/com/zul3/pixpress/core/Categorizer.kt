package com.zul3.pixpress.core

import android.graphics.Bitmap
import android.util.Base64
import com.zul3.pixpress.data.AiProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Sorts a photo into one category with the user's own AI key.
 * Only a small 512 px copy of the photo is sent, and only to the provider the user picked.
 * Without a key this class is never created, so nothing is sent anywhere.
 */
class Categorizer(
    private val provider: AiProvider,
    private val apiKey: String,
    private val model: String,
) {
    /** Set after a key or model error, so we stop calling the AI for the rest of the run. */
    var fatalError: String? = null
        private set
    var errors = 0
        private set

    /** Returns a folder name, or null if the AI couldn't be reached (the photo is still converted). */
    fun categorize(bmp: Bitmap): String? {
        if (fatalError != null) return null
        return try {
            val reply = ask(jpegBase64(bmp))
            pick(reply)
        } catch (e: AiException) {
            errors++
            if (e.fatal) fatalError = e.message
            null
        } catch (e: IOException) {
            errors++
            null
        }
    }

    /** Throws [AiException] with a readable message. Used by the "Test key" button. */
    fun test(bmp: Bitmap): String = pick(ask(jpegBase64(bmp)))

    private fun ask(b64: String): String = when (provider) {
        AiProvider.GEMINI -> gemini(b64)
        AiProvider.OPENAI -> openai(b64)
        AiProvider.CLAUDE -> claude(b64)
    }

    private fun gemini(b64: String): String {
        val body = JSONObject().put(
            "contents", JSONArray().put(
                JSONObject().put(
                    "parts", JSONArray()
                        .put(JSONObject().put("text", PROMPT))
                        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64))),
                ),
            ),
        )
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody(JSON))
            .build()
        val json = call(req)
        val parts = json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: return ""
        return (0 until parts.length()).joinToString(" ") { parts.optJSONObject(it)?.optString("text").orEmpty() }
    }

    private fun openai(b64: String): String {
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", PROMPT))
            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        val req = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val json = call(req)
        return json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
    }

    private fun claude(b64: String): String {
        val content = JSONArray()
            .put(
                JSONObject().put("type", "image").put(
                    "source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", b64),
                ),
            )
            .put(JSONObject().put("type", "text").put("text", PROMPT))
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("output_config", JSONObject().put("effort", "low"))
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val json = call(req)
        if (json.optString("stop_reason") == "refusal") return "Other"
        val blocks = json.optJSONArray("content") ?: return ""
        return (0 until blocks.length())
            .mapNotNull { blocks.optJSONObject(it) }
            .filter { it.optString("type") == "text" }
            .joinToString(" ") { it.optString("text") }
    }

    private fun call(req: Request): JSONObject {
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching {
                    val j = JSONObject(text)
                    j.optJSONObject("error")?.optString("message") ?: j.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}"
                // Bad key, no access or unknown model: no point retrying every photo.
                val fatal = resp.code == 400 || resp.code == 401 || resp.code == 403 || resp.code == 404
                throw AiException("${provider.label}: $msg", fatal)
            }
            return runCatching { JSONObject(text) }.getOrElse { throw AiException("${provider.label}: odd reply", false) }
        }
    }

    class AiException(msg: String, val fatal: Boolean) : IOException(msg)

    companion object {
        /** Folder names. Order matters only for matching the reply. */
        val CATEGORIES = listOf(
            "Screenshots", "Receipts", "Documents", "People", "Food",
            "Pets", "Nature", "Places", "Memes", "Other",
        )

        private val PROMPT = """
            Sort this photo into exactly one category:
            Screenshots (a phone or computer screen capture),
            Receipts (bills, invoices, payment slips),
            Documents (paper documents, forms, notes, whiteboards),
            People (one or more people or faces are the main subject),
            Food, Pets (pets and other animals), Nature (landscapes, plants, sky),
            Places (buildings, streets, rooms, travel), Memes (memes, graphics, stickers),
            Other.
            Reply with only the category word.
        """.trimIndent()

        private val JSON = "application/json".toMediaType()

        private val http = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        fun pick(reply: String): String {
            val r = reply.lowercase()
            return CATEGORIES.firstOrNull { r.contains(it.lowercase()) } ?: "Other"
        }

        fun jpegBase64(bmp: Bitmap): String {
            val long = maxOf(bmp.width, bmp.height)
            val small = if (long > 512) {
                val f = 512f / long
                Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
            } else bmp
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 75, out)
            if (small !== bmp) small.recycle()
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }
}
