package com.meownote.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    @Test fun hiraganaFindsKatakana() = assertTrue(matchesSearch("パスタのレシピ", "ぱすた", true))
    @Test fun katakanaFindsHiragana() = assertTrue(matchesSearch("ねこのごはん", "ネコ", true))
    @Test fun mixedQuery() = assertTrue(matchesSearch("ルーター", "るーター", true))
    @Test fun offIsStrict() = assertFalse(matchesSearch("パスタ", "ぱすた", false))
    @Test fun ignoreCase() = assertTrue(matchesSearch("Wi-Fi", "wi", false))
    @Test fun noMatch() = assertFalse(matchesSearch("牛乳", "ぱん", true))
}
