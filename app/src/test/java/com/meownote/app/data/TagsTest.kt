package com.meownote.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TagsTest {
    @Test
    fun cleanName() {
        assertEquals("雑学", cleanTagName("  #雑学 "))
        assertEquals("雑学", cleanTagName("＃ 雑　学"))
        assertEquals("C#", cleanTagName("C#"))
        assertEquals("", cleanTagName(" ## "))
        assertEquals("あ".repeat(20), cleanTagName("あ".repeat(25)))
        // 20 文字目が絵文字の前半なら、まるごと落とす
        assertEquals("a".repeat(19), cleanTagName("a".repeat(19) + "🐱"))
    }

    @Test
    fun sameTag() {
        assertEquals(tagKey("Cat"), tagKey("ｃａｔ"))
        assertEquals(tagKey("ｶﾒﾗ"), tagKey("カメラ"))
    }

    @Test
    fun countAndOrder() {
        val tags = countTags(listOf(listOf("りょうり", "AI"), listOf("ai"), emptyList(), listOf("ざつがく")))
        assertEquals(listOf(Tag("AI", 2), Tag("ざつがく", 1), Tag("りょうり", 1)), tags)
    }

    @Test
    fun candidates() {
        val all = listOf(Tag("料理", 2), Tag("料理道具", 1), Tag("雑学", 1))
        assertEquals(listOf("料理", "料理道具", "雑学"), tagCandidates(all, emptyList(), ""))
        assertEquals(listOf("料理道具"), tagCandidates(all, listOf("料理"), "#料"))
    }
}
