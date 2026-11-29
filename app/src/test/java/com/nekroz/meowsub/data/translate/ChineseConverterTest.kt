package com.nekroz.meowsub.data.translate

import com.nekroz.meowsub.data.translate.ChineseConverter.Variant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChineseConverterTest {

    private val traditional = ChineseConverter.of(Variant.TRADITIONAL)
    private val taiwan = ChineseConverter.of(Variant.TAIWAN)

    @Test
    fun convertsByPhraseBeforeCharacter() {
        assertEquals("頭髮", traditional.convert("头发"))
        assertEquals("發展", traditional.convert("发展"))
        assertEquals("皇后", traditional.convert("皇后"))
        assertEquals("然後", traditional.convert("然后"))
    }

    @Test
    fun taiwanUsesTaiwanWording() {
        assertEquals("軟體", taiwan.convert("软件"))
        assertEquals("滑鼠", taiwan.convert("鼠标"))
        assertEquals("軟件", traditional.convert("软件"))
    }

    @Test
    fun leavesTraditionalAndOtherTextAlone() {
        val text = "這裡的頭髮，我們明天再說吧！\nOK? 123"
        assertEquals(text, taiwan.convert(text))
        assertEquals("ありがとう", taiwan.convert("ありがとう"))
        assertEquals("", taiwan.convert(""))
    }

    @Test
    fun convertsWholeSubtitleLines() {
        assertEquals("我們今天要去學校，你來不來？", taiwan.convert("我们今天要去学校，你来不来？"))
    }

    @Test
    fun detectsTraditionalTargets() {
        assertEquals(Variant.TAIWAN, ChineseConverter.variantOf("繁體中文（台灣）"))
        assertEquals(Variant.TAIWAN, ChineseConverter.variantOf("Traditional Chinese (Taiwan)"))
        assertEquals(Variant.TAIWAN, ChineseConverter.variantOf("zh-TW"))
        assertEquals(Variant.TRADITIONAL, ChineseConverter.variantOf("繁體中文"))
        assertEquals(Variant.TRADITIONAL, ChineseConverter.variantOf("正體中文"))
        assertEquals(Variant.TRADITIONAL, ChineseConverter.variantOf("粵語"))
        assertNull(ChineseConverter.variantOf("简体中文"))
        assertNull(ChineseConverter.variantOf("English"))
        assertNull(ChineseConverter.variantOf("日文"))
    }
}
