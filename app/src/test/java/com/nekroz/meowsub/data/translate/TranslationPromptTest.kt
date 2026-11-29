package com.nekroz.meowsub.data.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationPromptTest {

    @Test
    fun parsesAPlainArray() {
        assertEquals(listOf("你好", "再見"), TranslationPrompt.parse("""["你好", "再見"]""", 2))
    }

    @Test
    fun keepsLineBreaksAndTrims() {
        assertEquals(listOf("第一行\n第二行"), TranslationPrompt.parse("""[" 第一行 \r\n 第二行 "]""", 1))
    }

    @Test
    fun toleratesFencesProseAndWrappingObjects() {
        assertEquals(listOf("a", "b"), TranslationPrompt.parse("```json\n[\"a\", \"b\"]\n```", 2))
        assertEquals(listOf("a", "b"), TranslationPrompt.parse("Here you go:\n[\"a\",\"b\"]", 2))
        assertEquals(listOf("a", "b"), TranslationPrompt.parse("""{"translations": ["a", "b"]}""", 2))
    }

    @Test
    fun dropsThinking() {
        val reply = "<think>maybe [\"x\"] or [\"y\"]</think>\n[\"答案\"]"
        assertEquals(listOf("答案"), TranslationPrompt.parse(reply, 1))
        assertEquals("答案", TranslationPrompt.plain("<think>hmm</think>答案"))
    }

    @Test
    fun rejectsWrongCountsAndNonStrings() {
        assertNull(TranslationPrompt.parse("""["a"]""", 2))
        assertNull(TranslationPrompt.parse("""["a", 1]""", 2))
        assertNull(TranslationPrompt.parse("no array here", 1))
        assertNull(TranslationPrompt.parse("[broken", 1))
    }

    @Test
    fun plainRepliesAreUnwrapped() {
        assertEquals("你好", TranslationPrompt.plain("  \"你好\"  "))
        assertEquals("你好\n世界", TranslationPrompt.plain("```\n你好\n世界\n```"))
    }

    @Test
    fun userMessageRoundTrips() {
        val texts = listOf("こんにちは", "改行\nあり", "\"quoted\"")
        assertEquals(texts, TranslationPrompt.parse(TranslationPrompt.user(texts), texts.size))
    }

    @Test
    fun systemPromptNamesLanguagesCountAndInstructions() {
        val s = TranslateSettings(sourceLanguage = "日文", targetLanguage = "繁體中文", instructions = "人名保留原文")
        val prompt = TranslationPrompt.system(s, 7)
        assertTrue("日文" in prompt)
        assertTrue("繁體中文" in prompt)
        assertTrue("exactly 7 strings" in prompt)
        assertTrue(prompt.endsWith("人名保留原文"))
        assertFalse("Additional" in TranslationPrompt.system(s.copy(instructions = " "), 1))
    }

    @Test
    fun endpointsAcceptBaseOrFullUrls() {
        assertEquals("https://api.openai.com/v1/chat/completions", OpenAiTranslator.endpoint("https://api.openai.com/v1/", "chat/completions"))
        assertEquals("http://10.0.0.2:11434/v1/models", OpenAiTranslator.endpoint(" http://10.0.0.2:11434/v1/chat/completions ", "models"))
        // A bare server address gets the usual /v1; one with a path is left alone.
        assertEquals("http://10.0.0.2:8080/v1/models", OpenAiTranslator.endpoint("http://10.0.0.2:8080/", "models"))
        assertEquals("https://openrouter.ai/api/v1/models", OpenAiTranslator.endpoint("https://openrouter.ai/api/v1", "models"))
    }
}
