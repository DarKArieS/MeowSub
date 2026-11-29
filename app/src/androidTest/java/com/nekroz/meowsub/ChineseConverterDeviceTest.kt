package com.nekroz.meowsub

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nekroz.meowsub.data.translate.ChineseConverter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The OpenCC dictionaries ship as Java resources: check they are packaged and load on a device. */
@RunWith(AndroidJUnit4::class)
class ChineseConverterDeviceTest {

    @Test
    fun loadsBundledDictionaries() {
        val converter = checkNotNull(ChineseConverter.forTarget("繁體中文（台灣）"))
        assertEquals("頭髮和軟體", converter.convert("头发和软件"))
    }
}
