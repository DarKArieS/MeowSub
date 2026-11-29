package com.nekroz.meowsub.data.translate

import kotlin.math.min

/**
 * Simplified → Traditional Chinese with OpenCC's dictionaries (bundled in `resources/opencc/`,
 * Apache-2.0). Phrases are matched before single characters, so e.g. 头发 becomes 頭髮, not 頭發.
 * The Taiwan variant also uses Taiwan wording and character forms (软件 → 軟體), like OpenCC's s2twp.
 *
 * Text that is already Traditional passes through essentially unchanged.
 */
class ChineseConverter private constructor(private val steps: List<Dictionary>) {

    fun convert(text: String): String = steps.fold(text) { t, dict -> dict.convert(t) }

    /** Which Traditional Chinese a target language asks for. */
    enum class Variant { TRADITIONAL, TAIWAN }

    /** A dictionary applied by forward maximum matching: the longest key at each position wins. */
    private class Dictionary(private val map: Map<String, String>) {
        private val maxKey = map.keys.maxOfOrNull { it.length } ?: 0

        fun convert(text: String): String {
            val out = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                var len = min(maxKey, text.length - i)
                var value: String? = null
                while (len > 0) {
                    value = map[text.substring(i, i + len)]
                    if (value != null) break
                    len--
                }
                if (value != null) {
                    out.append(value)
                    i += len
                } else {
                    out.append(text[i])
                    i++
                }
            }
            return out.toString()
        }
    }

    companion object {
        private val TAIWAN_HINTS = listOf("台灣", "臺灣", "台湾", "taiwan", "zh-tw", "zh_tw")
        private val TRADITIONAL_HINTS = listOf(
            "繁", "正體", "正体", "traditional", "zh-hant", "zh_hant",
            "香港", "hong kong", "zh-hk", "zh_hk", "粵語", "粤语", "廣東話", "广东话", "cantonese",
        )

        /** The Traditional Chinese [targetLanguage] names, or null when it is something else. */
        fun variantOf(targetLanguage: String): Variant? {
            val t = targetLanguage.lowercase()
            return when {
                TAIWAN_HINTS.any { it in t } -> Variant.TAIWAN
                TRADITIONAL_HINTS.any { it in t } -> Variant.TRADITIONAL
                else -> null
            }
        }

        /** Loaded on first use (≈50k phrases; call off the main thread). */
        private val simplifiedToTraditional by lazy {
            Dictionary(load("STCharacters.txt") + load("STPhrases.txt"))
        }
        private val taiwanPhrases by lazy { Dictionary(load("TWPhrases.txt")) }
        private val taiwanVariants by lazy { Dictionary(load("TWVariants.txt")) }

        fun of(variant: Variant): ChineseConverter = when (variant) {
            Variant.TRADITIONAL -> ChineseConverter(listOf(simplifiedToTraditional))
            Variant.TAIWAN -> ChineseConverter(listOf(simplifiedToTraditional, taiwanPhrases, taiwanVariants))
        }

        /** The converter [targetLanguage] calls for, or null when it is not Traditional Chinese. */
        fun forTarget(targetLanguage: String): ChineseConverter? = variantOf(targetLanguage)?.let(::of)

        /** `key<TAB>value [alternatives…]` lines; `#` starts a comment. The first value is used. */
        private fun load(name: String): Map<String, String> {
            val stream = checkNotNull(ChineseConverter::class.java.getResourceAsStream("/opencc/$name")) {
                "Missing OpenCC dictionary $name"
            }
            val map = HashMap<String, String>()
            stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (line.isEmpty() || line.startsWith('#')) continue
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val value = line.substring(tab + 1).substringBefore(' ').trim()
                    if (value.isNotEmpty()) map[line.substring(0, tab)] = value
                }
            }
            return map
        }
    }
}
