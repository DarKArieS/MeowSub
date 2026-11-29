package com.nekroz.meowsub.data.translate

import org.json.JSONArray
import org.json.JSONException

/**
 * Builds the chat messages for translating subtitle lines and reads the model's reply.
 *
 * Lines go out as a JSON array of strings and must come back as an array of the same length,
 * so several consecutive lines can share one request (and serve as context for each other).
 */
object TranslationPrompt {

    fun system(s: TranslateSettings, count: Int): String = buildString {
        val from = s.sourceLanguage.trim().ifEmpty { "the language they are written in (detect it)" }
        appendLine("You are a professional subtitle translator.")
        appendLine("Translate subtitle lines from $from into ${s.targetLanguage.trim()}.")
        appendLine(
            "The user message is a JSON array of $count consecutive subtitle lines of one video, in order; " +
                "read them together as context for each other."
        )
        appendLine(
            "Reply with only a JSON array of exactly $count strings, where item i is the translation of item i. " +
                "Do not merge, split, reorder or skip lines, and add no notes, comments or code fences."
        )
        append(
            "Translate naturally and concisely, as subtitles. Keep a line break (\\n) inside an item " +
                "only where the original line has one."
        )
        val extra = s.instructions.trim()
        if (extra.isNotEmpty()) {
            appendLine()
            appendLine()
            appendLine("Additional instructions:")
            append(extra)
        }
    }

    fun user(texts: List<String>): String = JSONArray(texts).toString()

    /**
     * The [expected] translations in [reply], or null when it is not a JSON array of that many
     * strings (models sometimes wrap it in prose, code fences or an object; those are tolerated).
     */
    fun parse(reply: String, expected: Int): List<String>? {
        val text = stripThinking(reply)
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        val array = try {
            JSONArray(text.substring(start, end + 1))
        } catch (e: JSONException) {
            return null
        }
        if (array.length() != expected) return null
        return List(expected) { i -> (array.opt(i) as? String)?.let(::normalize) ?: return null }
    }

    /** A reply to a single line that did not come back as a JSON array: take it as plain text. */
    fun plain(reply: String): String {
        var text = stripThinking(reply).trim()
        if (text.startsWith("```")) {
            text = text.substringAfter('\n', "").substringBeforeLast("```").trim()
        }
        if (text.length >= 2 && text.first() == '"' && text.last() == '"') text = text.substring(1, text.length - 1)
        return normalize(text)
    }

    /** Drops the `<think>…</think>` reasoning that some local models put before their answer. */
    private fun stripThinking(reply: String): String =
        reply.replace(THINKING, "").let { if (it.contains("</think>")) it.substringAfterLast("</think>") else it }

    private fun normalize(text: String): String =
        text.replace("\r\n", "\n").lines().joinToString("\n") { it.trim() }.trim()

    private val THINKING = Regex("<think>.*?</think>", RegexOption.DOT_MATCHES_ALL)
}
