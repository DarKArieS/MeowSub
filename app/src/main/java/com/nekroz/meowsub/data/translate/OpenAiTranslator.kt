package com.nekroz.meowsub.data.translate

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class TranslateException(message: String) : Exception(message)

/** Translates subtitle text through an OpenAI-compatible `/chat/completions` endpoint. */
class OpenAiTranslator {

    /**
     * Translates [texts] (consecutive lines) in one request. When the reply does not hold one
     * translation per line, each line is sent again on its own. Cancelling the caller aborts
     * the request in flight. Simplified characters are converted when the target is
     * Traditional Chinese (see [TranslateSettings.convertToTraditional]).
     */
    suspend fun translate(texts: List<String>, s: TranslateSettings): List<String> {
        if (texts.isEmpty()) return emptyList()
        val translated = request(texts, s)
        val converter = if (s.convertToTraditional) ChineseConverter.forTarget(s.targetLanguage) else null
        return if (converter == null) translated
        else withContext(Dispatchers.Default) { translated.map(converter::convert) }
    }

    private suspend fun request(texts: List<String>, s: TranslateSettings): List<String> {
        if (texts.size > 1) {
            TranslationPrompt.parse(complete(texts, s), texts.size)?.let { return it }
        }
        return texts.map { text ->
            val reply = complete(listOf(text), s)
            TranslationPrompt.parse(reply, 1)?.single() ?: TranslationPrompt.plain(reply)
        }
    }

    /** Model ids the server offers (`GET /models`), sorted. */
    suspend fun listModels(s: TranslateSettings): List<String> {
        val body = request(endpoint(s.baseUrl, "models"), s.apiKey, null)
        val data = try {
            JSONObject(body).getJSONArray("data")
        } catch (e: JSONException) {
            throw TranslateException("Unexpected reply from /models")
        }
        return List(data.length()) { i -> data.optJSONObject(i)?.optString("id").orEmpty() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    private suspend fun complete(texts: List<String>, s: TranslateSettings): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", TranslationPrompt.system(s, texts.size)))
            .put(JSONObject().put("role", "user").put("content", TranslationPrompt.user(texts)))
        val payload = JSONObject()
            .put("model", s.model.trim())
            .put("messages", messages)
            .put("stream", false)
        val body = request(endpoint(s.baseUrl, "chat/completions"), s.apiKey, payload.toString())
        return try {
            JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
        } catch (e: JSONException) {
            throw TranslateException("Unexpected reply: ${body.take(MAX_ERROR_CHARS)}")
        }
    }

    /** GET when [body] is null, otherwise POST it as JSON. Returns the response body. */
    private suspend fun request(url: String, apiKey: String, body: String?): String = withContext(Dispatchers.IO) {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw TranslateException("Invalid API address: $url")
        }
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Accept", "application/json")
        if (apiKey.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        if (body != null) {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        // Blocking socket calls ignore coroutine cancellation; disconnecting makes them throw.
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                conn.disconnect()
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw TranslateException("HTTP $code" + (errorMessage(text)?.let { ": $it" } ?: ""))
            }
            text
        } catch (e: IOException) {
            coroutineContext.ensureActive() // cancelled: report that, not the broken connection
            throw TranslateException(e.message ?: e.javaClass.simpleName)
        } finally {
            watcher.cancel()
        }
    }

    /** The `error.message` of an error reply (OpenAI and most compatible servers), or its start. */
    private fun errorMessage(body: String): String? {
        if (body.isBlank()) return null
        val json = runCatching { JSONObject(body) }.getOrNull()
        val message = json?.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: json?.optString("error")?.takeIf { it.isNotBlank() && !it.startsWith("{") }
            ?: json?.optString("message")?.takeIf { it.isNotBlank() }
            ?: body
        return message.trim().take(MAX_ERROR_CHARS)
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 180_000
        private const val MAX_ERROR_CHARS = 300

        /**
         * [baseUrl] with [path] appended. A pasted full `/chat/completions` URL is accepted too,
         * and a bare server address gets the usual `/v1`.
         */
        fun endpoint(baseUrl: String, path: String): String {
            var base = baseUrl.trim().trimEnd('/').removeSuffix("/chat/completions").removeSuffix("/models")
            if (BARE_SERVER.matches(base)) base += "/v1"
            return "$base/$path"
        }

        /** `scheme://host[:port]` with no path. */
        private val BARE_SERVER = Regex("^[A-Za-z][A-Za-z0-9+.-]*://[^/]+$")
    }
}
