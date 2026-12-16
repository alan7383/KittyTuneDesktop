package com.alananasss.kittytune.data.lyrics.clients

import kotlin.test.Test
import kotlin.test.assertEquals

class ChineseScriptTest {
    @Test
    fun `toSimple converts traditional characters and phrases accurately`() {
        assertEquals("", ChineseScript.toSimple(""))
        assertEquals("plain ascii 123", ChineseScript.toSimple("plain ascii 123"))
        assertEquals("简体中文转换测试", ChineseScript.toSimple("簡體中文轉換測試"))
        // Phrase conversions from TSPhrases
        assertEquals("情有独钟", ChineseScript.toSimple("情有獨鍾"))
        assertEquals("一目了然", ChineseScript.toSimple("一目瞭然"))
        assertEquals("上链", ChineseScript.toSimple("上鍊"))
        // Credit/title matching scenario from KuGouClient
        assertEquals("周杰伦 - 晴天 (作词：方文山)", ChineseScript.toSimple("周杰倫 - 晴天 (作詞：方文山)"))
    }
}
