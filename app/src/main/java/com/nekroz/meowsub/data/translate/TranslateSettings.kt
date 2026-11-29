package com.nekroz.meowsub.data.translate

import android.content.Context
import androidx.core.content.edit

/** User settings for translating subtitles with an OpenAI-compatible chat completions API. */
data class TranslateSettings(
    /** API root, e.g. `https://api.openai.com/v1`; `/chat/completions` and `/models` are appended. */
    val baseUrl: String = DEFAULT_BASE_URL,
    /** Sent as a bearer token; may be empty for local servers that need none. */
    val apiKey: String = "",
    val model: String = "",
    /** Language of the text to translate, in any wording the model understands; empty = detect it. */
    val sourceLanguage: String = "",
    val targetLanguage: String = DEFAULT_TARGET,
    /** Extra instructions added to the system prompt (names, tone, wording…). */
    val instructions: String = "",
    /** Lines sent in one request: more gives the model context and is faster. */
    val batchSize: Int = DEFAULT_BATCH,
    /**
     * When [targetLanguage] is Traditional Chinese, convert any Simplified characters in the
     * model's output (see [ChineseConverter]).
     */
    val convertToTraditional: Boolean = true,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && targetLanguage.isNotBlank()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_TARGET = "繁體中文（台灣）"
        const val DEFAULT_BATCH = 10
        const val MAX_BATCH = 50
    }
}

/**
 * Stores [TranslateSettings] in SharedPreferences. The file holds the API key, so it is
 * excluded from cloud backups (see `res/xml/backup_rules.xml`).
 */
class TranslateSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): TranslateSettings {
        val d = TranslateSettings()
        return TranslateSettings(
            baseUrl = prefs.getString(KEY_BASE_URL, null) ?: d.baseUrl,
            apiKey = prefs.getString(KEY_API_KEY, null).orEmpty(),
            model = prefs.getString(KEY_MODEL, null).orEmpty(),
            sourceLanguage = prefs.getString(KEY_SOURCE, null).orEmpty(),
            targetLanguage = prefs.getString(KEY_TARGET, null) ?: d.targetLanguage,
            instructions = prefs.getString(KEY_INSTRUCTIONS, null).orEmpty(),
            batchSize = prefs.getInt(KEY_BATCH, d.batchSize).coerceIn(1, TranslateSettings.MAX_BATCH),
            convertToTraditional = prefs.getBoolean(KEY_TO_TRADITIONAL, d.convertToTraditional),
        )
    }

    fun save(s: TranslateSettings) {
        prefs.edit {
            putString(KEY_BASE_URL, s.baseUrl.trim())
            putString(KEY_API_KEY, s.apiKey.trim())
            putString(KEY_MODEL, s.model.trim())
            putString(KEY_SOURCE, s.sourceLanguage.trim())
            putString(KEY_TARGET, s.targetLanguage.trim())
            putString(KEY_INSTRUCTIONS, s.instructions.trim())
            putInt(KEY_BATCH, s.batchSize)
            putBoolean(KEY_TO_TRADITIONAL, s.convertToTraditional)
        }
    }

    private companion object {
        /** Also named in the backup exclusion rules. */
        const val PREFS_NAME = "translate"
        const val KEY_BASE_URL = "baseUrl"
        const val KEY_API_KEY = "apiKey"
        const val KEY_MODEL = "model"
        const val KEY_SOURCE = "sourceLanguage"
        const val KEY_TARGET = "targetLanguage"
        const val KEY_INSTRUCTIONS = "instructions"
        const val KEY_BATCH = "batchSize"
        const val KEY_TO_TRADITIONAL = "convertToTraditional"
    }
}
