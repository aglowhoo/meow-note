package com.meownote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「|」をカーソル、「<」「>」を選んでいる範囲の始まりと終わりとして書く */
class ChecklistTest {
    private fun at(s: String): TextEdit =
        if ('|' in s) TextEdit(s.replace("|", ""), s.indexOf('|'))
        else TextEdit(s.replace("<", "").replace(">", ""), s.indexOf('<'), s.indexOf('>') - 1)

    private fun show(e: TextEdit): String =
        if (e.collapsed) StringBuilder(e.text).insert(e.end, "|").toString()
        else StringBuilder(e.text).insert(e.max, ">").insert(e.min, "<").toString()

    private fun type(before: String, s: String): String {
        val old = at(before)
        return show(adjustInput(old, TextEdit(old.text.replaceRange(old.min, old.max, s), old.min + s.length)))
    }

    private fun backspace(before: String, count: Int = 1): String {
        val old = at(before)
        return show(adjustInput(old, TextEdit(old.text.removeRange(old.end - count, old.end), old.end - count)))
    }

    private fun moveCursor(before: String, after: String) = show(adjustInput(at(before), at(after)))

    private fun check(text: String, row: Int) = toggleCheck(TextEdit(text, 0), row, emptyList()).edit.text

    /** 名前の項目を順に切り替える。並び順は切り替えのたびに引き継ぐ */
    private fun tap(text: String, vararg names: String, order: List<String> = emptyList()): String {
        var now = Checked(TextEdit(text, 0), order)
        for (name in names) {
            now = toggleCheck(now.edit, now.edit.text.split('\n').indexOfFirst { it.endsWith("] $name") }, now.order)
        }
        return now.edit.text
    }

    private val shopping = """
        今週の買い物
        - [ ] 牛乳
        - [ ] 卵
        - [ ] 洗剤
          - [ ] 詰め替え用
          - [ ] 本体が空なら本体も
        メモ: 洗剤はドラッグストアのほうが安い
    """.trimIndent()

    // ---- 読み取り ----

    @Test fun findsItemsAndLevels() {
        val items = findCheckItems("a\n- [ ] b\n  - [x] c\n　　- [X] d\n          - [ ] e\n-[ ] f\n- [ ]")
        assertEquals(listOf(1, 2, 3, 4), items.map { it.row })
        assertEquals(listOf(0, 1, 2, 2), items.map { it.level })
        assertEquals(listOf(false, true, true, false), items.map { it.done })
        assertEquals(CheckItem(1, 2, 8, 9, 0, false), items[0])
    }

    @Test fun displayReplacesMarkers() =
        assertEquals("a\n☐ b\n  ☑ c\n- d", checklistDisplayText("a\n- [ ] b\n  - [x] c\n- d"))

    // ---- 入力 ----

    @Test fun enterContinuesItem() = assertEquals("- [ ] 牛乳\n- [ ] |", type("- [ ] 牛乳|", "\n"))
    @Test fun enterKeepsLevelAndUnchecks() = assertEquals("　- [x] 牛乳\n　- [ ] |\nb", type("　- [x] 牛乳|\nb", "\n"))
    @Test fun enterSplitsItem() = assertEquals("- [ ] 牛\n- [ ] |乳", type("- [ ] 牛|乳", "\n"))
    @Test fun enterOnEmptyItemEndsList() = assertEquals("- [ ] a\n|\nb", type("- [ ] a\n  - [ ] |\nb", "\n"))
    @Test fun enterOnPlainLine() = assertEquals("a\n|\n- [ ] b", type("a|\n- [ ] b", "\n"))
    @Test fun enterReplacesSelection() = assertEquals("- [ ] a\n- [ ] |d", type("- [ ] a<bc>d", "\n"))
    @Test fun pasteIsLeftAlone() = assertEquals("- [ ] ax\ny\n|", type("- [ ] a|", "x\ny\n"))
    @Test fun typingMarkerMakesItem() = assertEquals("- [ ] |a", type("- [ ]|a", " "))

    @Test fun backspaceRemovesWholeMarker() = assertEquals("a\n|牛乳", backspace("a\n- [x] |牛乳"))
    @Test fun backspaceKeepsIndent() = assertEquals("  |牛乳", backspace("  - [ ] |牛乳"))
    @Test fun backspaceWordRemovesWholeMarker() = assertEquals("|牛乳", backspace("- [ ] |牛乳", 2))
    @Test fun backspaceInContent() = assertEquals("- [ ] |乳", backspace("- [ ] 牛|乳"))
    @Test fun backspaceAfterItemJoins() = assertEquals("- [ ] a|b", backspace("- [ ] a\n|b"))

    @Test fun cursorSkipsMarker() = assertEquals("a\n- [ ] |b", moveCursor("|a\n- [ ] b", "a\n- |[ ] b"))
    @Test fun cursorLeavesMarkerToTheLeft() = assertEquals("a|\n- [ ] b", moveCursor("a\n- [ ] |b", "a\n- [ ]| b"))
    @Test fun cursorStaysAtFirstItem() = assertEquals("- [ ] |b", moveCursor("- [ ] |b", "- [ ]| b"))
    @Test fun selectAllKeepsMarker() = assertEquals("<- [ ] b>", moveCursor("- [ ] b|", "<- [ ] b>"))
    @Test fun selectionTakesWholeMarker() = assertEquals("<- [ ] a\n- [ ] >b", moveCursor("|- [ ] a\n- [ ] b", "- <[ ] a\n- [> ] b"))

    // ---- チェックと並び替え ----

    @Test fun checkedItemSinksInBlock() = assertEquals(
        """
        今週の買い物
        - [ ] 卵
        - [ ] 洗剤
          - [ ] 詰め替え用
          - [ ] 本体が空なら本体も
        - [x] 牛乳
        メモ: 洗剤はドラッグストアのほうが安い
        """.trimIndent(),
        check(shopping, 1),
    )

    @Test fun parentMovesWithChildren() =
        assertEquals("- [ ] c\n- [x] a\n  - [x] b", check("- [ ] a\n  - [ ] b\n- [ ] c", 0))

    @Test fun parentSwitchesAllDescendants() {
        val open = "- [ ] a\n  - [ ] b\n    - [ ] c\n  - [ ] d\n- [ ] e"
        val done = "- [ ] e\n- [x] a\n  - [x] b\n    - [x] c\n  - [x] d"
        assertEquals(done, tap(open, "a"))
        assertEquals(open, tap(open, "a", "a"))
        // 並びの記録がなくても、子は全部外れる
        assertEquals("- [ ] e\n- [ ] a\n  - [ ] b\n    - [ ] c\n  - [ ] d", tap(done, "a"))
    }

    @Test fun lastChildSwitchesParent() {
        val open = "- [ ] a\n  - [ ] b\n  - [ ] c\n- [ ] d"
        assertEquals("- [ ] a\n  - [ ] c\n  - [x] b\n- [ ] d", tap(open, "b"))
        assertEquals("- [ ] d\n- [x] a\n  - [x] b\n  - [x] c", tap(open, "b", "c"))
        // 付け間違えた子を外すと、親だけ外れて元の場所に戻る
        assertEquals(tap(open, "b"), tap(open, "b", "c", "c"))
        assertEquals(open, tap(open, "b", "c", "c", "b"))
        assertEquals(open, tap(open, "b", "c", "a"))
    }

    @Test fun grandchildSwitchesAllAncestors() {
        val open = "- [ ] a\n  - [ ] b\n    - [ ] c\n- [ ] d"
        assertEquals("- [ ] d\n- [x] a\n  - [x] b\n    - [x] c", tap(open, "c"))
        assertEquals(open, tap(open, "c", "c"))
        // 途中の親にまだ終わっていない子があれば、そこで止まる
        val more = "- [ ] a\n  - [ ] b\n    - [ ] c\n  - [ ] e\n- [ ] d"
        assertEquals("- [ ] a\n  - [ ] e\n  - [x] b\n    - [x] c\n- [ ] d", tap(more, "c"))
        assertEquals(more, tap(more, "c", "c"))
    }

    @Test fun childStaysUnderParent() =
        assertEquals("- [ ] a\n  - [ ] c\n  - [x] b\n- [ ] d", check("- [ ] a\n  - [ ] b\n  - [ ] c\n- [ ] d", 1))

    @Test fun lastCheckedIsAtBottom() =
        assertEquals("- [ ] c\n- [x] a\n- [x] b", check(check("- [ ] a\n- [ ] b\n- [ ] c", 0), 0))

    @Test fun blankLineSplitsBlock() = assertEquals("- [x] a\n\n- [ ] b", check("- [ ] a\n\n- [ ] b", 0))
    @Test fun plainChildSplitsBlock() = assertEquals("- [x] a\n  補足\n- [ ] b", check("- [ ] a\n  補足\n- [ ] b", 0))
    @Test fun uncheckStaysInPlace() = assertEquals("- [ ] a\n- [ ] b\n- [x] c", check("- [ ] a\n- [x] b\n- [x] c", 1))
    @Test fun checkPlainLineDoesNothing() = assertEquals("a", check("a", 0))

    @Test fun cursorFollowsMovedLine() =
        assertEquals("- [ ] cd\n- [x] a|b", show(toggleCheck(at("- [ ] a|b\n- [ ] cd"), 0, emptyList()).edit))

    @Test fun cursorStaysInOtherLine() =
        assertEquals("- [ ] c|d\n- [x] ab", show(toggleCheck(at("- [ ] ab\n- [ ] c|d"), 0, emptyList()).edit))

    // ---- チェックを外したときの戻り先 ----

    private val abc = "- [ ] a\n- [ ] b\n- [ ] c"

    @Test fun uncheckReturnsHome() {
        assertEquals(abc, tap(abc, "a", "a"))
        assertEquals(abc, tap(abc, "b", "b"))
        assertEquals(abc, tap(abc, "c", "c"))
        assertEquals("- [ ] a\n- [ ] c\n- [x] b", tap(abc, "a", "b", "a"))
    }

    @Test fun uncheckAllInAnyOrderRestores() {
        val orders = listOf("abc", "acb", "bac", "bca", "cab", "cba").map { o -> o.map { it.toString() } }
        for (on in orders) for (off in orders) assertEquals("$on $off", abc, tap(abc, *(on + off).toTypedArray()))
    }

    @Test fun uncheckReturnsTreeWithChildren() {
        val text = "x\n- [ ] a\n  - [ ] a1\n  - [ ] a2\n- [ ] b\n  - [ ] b1\ny"
        assertEquals(text, tap(text, "a", "a"))
        assertEquals(text, tap(text, "a1", "a", "b", "a", "b"))
        assertEquals(text, tap(text, "a1", "a", "a1", "a2"))
    }

    @Test fun sameNameUnderOtherParentIsSeparate() {
        val text = "- [ ] a\n  - [ ] 本体\n- [ ] b\n  - [ ] 袋\n  - [ ] 本体"
        val checked = toggleCheck(TextEdit(text, 0), 0, emptyList())
        // a が下に移ったあと、b の下の「本体」を付けて外す
        val on = toggleCheck(checked.edit, 2, checked.order)
        assertEquals("- [ ] b\n  - [ ] 袋\n  - [ ] 本体\n- [x] a\n  - [x] 本体", toggleCheck(on.edit, 2, on.order).edit.text)
    }

    @Test fun sameNameInOtherBlockIsSeparate() {
        val text = "肉\n- [ ] 塩\n- [ ] 油\n魚\n- [ ] 酒\n- [ ] 塩"
        val on = toggleCheck(TextEdit(text, 0), 5, emptyList())
        val on2 = toggleCheck(on.edit, 1, on.order)
        val off = toggleCheck(on2.edit, 2, on2.order)
        assertEquals(text, toggleCheck(off.edit, 5, off.order).edit.text)
    }

    @Test fun itemsAddedWhileCheckedAreKept() {
        val on = toggleCheck(TextEdit(abc, 0), 0, emptyList())
        val added = on.edit.text.replace("- [ ] c", "- [ ] c\n- [ ] n")
        assertEquals("- [ ] a\n- [ ] b\n- [ ] c\n- [ ] n", tap(added, "n", "b", "n", "a", "b", order = on.order))
    }

    @Test fun uncheckWithoutOrderGoesBelowOpenItems() {
        assertEquals("- [ ] a\n  - [ ] b\n- [ ] d\n- [x] c", tap("- [ ] a\n  - [ ] b\n- [x] c\n- [x] d", "d"))
        assertEquals("- [ ] d\n- [x] c", tap("- [x] c\n- [x] d", "d"))
    }

    @Test fun uncheckUnmovedItemStays() = assertEquals(abc, tap("- [ ] a\n- [x] b\n- [ ] c", "b"))

    @Test fun onlyChecksDiffer() {
        assertTrue(differsOnlyInChecks(shopping, check(shopping, 1)))
        assertTrue(differsOnlyInChecks("- [X] a", "- [ ] a"))
        assertFalse(differsOnlyInChecks(shopping, shopping))
        assertFalse(differsOnlyInChecks("- [ ] a", "- [x] b"))
        assertFalse(differsOnlyInChecks("a", "- [ ] a"))
    }

    // ---- ボタン ----

    @Test fun makeItem() = assertEquals("- [ ] 牛|乳", show(toggleItem(at("牛|乳"))))
    @Test fun makeItemOnBlankLine() = assertEquals("a\n- [ ] |", show(toggleItem(at("a\n|"))))
    @Test fun makeItemKeepsIndent() = assertEquals("  - [ ] |a", show(toggleItem(at("  |a"))))
    @Test fun unmakeItem() = assertEquals("牛|乳", show(toggleItem(at("- [x] 牛|乳"))))
    @Test fun makeItemsFromSelection() =
        assertEquals("- [ ] <a\n\n- [x] b\n- [ ] c>", show(toggleItem(at("<a\n\n- [x] b\nc>"))))

    private fun shift(before: String, by: Int) = shiftLevel(at(before), by)?.let(::show)

    @Test fun indentItem() = assertEquals("- [ ] a\n  - [ ] b|", shift("- [ ] a\n- [ ] b|", 1))
    @Test fun indentMovesChildren() =
        assertEquals("- [ ] a\n  - [ ] b|\n    - [ ] c\n- [ ] d", shift("- [ ] a\n- [ ] b|\n  - [ ] c\n- [ ] d", 1))
    @Test fun cannotIndentFirstItem() = assertNull(shift("a\n- [ ] b|", 1))
    @Test fun cannotIndentTwoDeeper() = assertNull(shift("- [ ] a\n  - [ ] b|", 1))
    @Test fun cannotIndentChildrenPastMax() =
        assertNull(shift("- [ ] a\n- [ ] b|\n  - [ ] c\n    - [ ] d", 1))
    @Test fun outdentMovesChildren() =
        assertEquals("- [ ] a\n- [ ] b|\n  - [ ] c", shift("- [ ] a\n  - [ ] b|\n    - [ ] c", -1))
    @Test fun cannotOutdentTop() = assertNull(shift("- [ ] a|", -1))
    @Test fun outdentNormalizesFullWidth() = assertEquals("  - [ ] a|", shift("　　- [ ] a|", -1))
    @Test fun shiftPlainLine() {
        assertEquals("  a|", shift("a|", 1))
        assertEquals("|a", shift("  |a", -1))
        assertNull(shift("    a|", 1))
    }
    @Test fun shiftSelection() =
        assertEquals("- [ ] a\n  - [ ] <b\n  - [ ] c>\n- [ ] d", shift("- [ ] a\n- [ ] <b\n- [ ] c>\n- [ ] d", 1))
}
