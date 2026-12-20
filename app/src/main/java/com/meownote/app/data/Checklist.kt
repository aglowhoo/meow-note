package com.meownote.app.data

/*
 * チェックリスト。本文の「- [ ] 」「- [x] 」で始まる行をチェック項目として扱う（保存はただのテキストのまま）。
 * 画面に依存しない処理をここにまとめ、単体テスト（ChecklistTest）で確かめる
 */

private const val OPEN = "- [ ] "
private const val DONE = "- [x] "
private val ITEM = Regex("^([ 　]*)- \\[([ xX])] (.*)$", RegexOption.DOT_MATCHES_ALL)

/** いちばん深い段（0 から数える）。これより深く書かれた項目も、この段として扱う */
const val MAX_LEVEL = 2

/** 1 行。行頭の空白・記法・残りの文字に分けたもの。marker が空なら普通の行 */
private data class Row(val indent: String, val marker: String, val content: String) {
    val isItem get() = marker.isNotEmpty()
    val done get() = isItem && marker != OPEN
    val prefix get() = indent.length + marker.length
    val length get() = prefix + content.length
    val text get() = indent + marker + content

    /** 半角スペース 2 つか、全角スペース 1 つで 1 段 */
    val level: Int
        get() {
            val raw = indent.count { it == ' ' } / 2 + indent.count { it == '　' }
            return if (isItem) minOf(raw, MAX_LEVEL) else raw
        }
}

private fun parseRow(line: String): Row {
    val m = ITEM.find(line)
    if (m != null) {
        val (indent, mark, content) = m.destructured
        return Row(indent, if (mark == " ") OPEN else DONE, content)
    }
    val indent = line.takeWhile { it == ' ' || it == '　' }
    return Row(indent, "", line.substring(indent.length))
}

private fun rowsOf(text: String) = text.split('\n').map(::parseRow)

/** 本文の中のチェック項目の位置。contentStart が項目の文字の始まり */
data class CheckItem(val row: Int, val start: Int, val contentStart: Int, val end: Int, val level: Int, val done: Boolean)

fun findCheckItems(text: String): List<CheckItem> {
    var start = 0
    return buildList {
        rowsOf(text).forEachIndexed { i, r ->
            if (r.isItem) add(CheckItem(i, start, start + r.prefix, start + r.length, r.level, r.done))
            start += r.length + 1
        }
    }
}

/** 一覧・ウィジェット・通知で見せる文字列。記法を ☐ / ☑ に置き換える */
fun checklistDisplayText(text: String): String {
    if ("- [" !in text) return text
    return rowsOf(text).joinToString("\n") { r ->
        if (r.isItem) r.indent + (if (r.done) "☑ " else "☐ ") + r.content else r.text
    }
}

/** 違いがチェックの切り替え（と、それによる並び替え）だけか。更新日時を変えるかどうかの判断に使う */
fun differsOnlyInChecks(a: String, b: String): Boolean {
    fun key(text: String) = rowsOf(text).map { if (it.isItem) it.copy(marker = OPEN).text else it.text }.sorted()
    return a != b && key(a) == key(b)
}

/** 入力欄の中身とカーソル（選んでいるときは start と end が違う。後ろから選ぶと start のほうが大きい） */
data class TextEdit(val text: String, val start: Int, val end: Int = start) {
    val collapsed get() = start == end
    val min get() = minOf(start, end)
    val max get() = maxOf(start, end)
}

// ---- 入力 ----

/** キーボードなどからの変更に、チェック項目のための調整を加える */
fun adjustInput(old: TextEdit, new: TextEdit): TextEdit =
    snapCursor(continueItem(old, new) ?: removeMarker(old, new) ?: leaveMarker(old, new) ?: new)

/** 項目の行で改行したら次の行も項目にする。空の項目なら普通の行に戻す */
private fun continueItem(old: TextEdit, new: TextEdit): TextEdit? {
    if (!new.collapsed || new.end != old.min + 1) return null
    if (new.text != old.text.replaceRange(old.min, old.max, "\n")) return null
    val start = lineStart(old.text, old.min)
    val end = lineEnd(old.text, old.min)
    val row = parseRow(old.text.substring(start, end))
    if (!row.isItem || old.min < start + row.prefix) return null
    if (old.collapsed && row.content.isBlank()) return TextEdit(old.text.removeRange(start, end), start)
    val prefix = row.indent + OPEN
    return TextEdit(new.text.replaceRange(new.end, new.end, prefix), new.end + prefix.length)
}

/** チェックボックスのすぐ後ろで消したら、記法をまとめて消す */
private fun removeMarker(old: TextEdit, new: TextEdit): TextEdit? {
    if (!old.collapsed || !new.collapsed || new.end >= old.end) return null
    if (new.text != old.text.removeRange(new.end, old.end)) return null
    val start = lineStart(old.text, old.end)
    val row = parseRow(old.text.substring(start, lineEnd(old.text, old.end)))
    if (!row.isItem || old.end != start + row.prefix || new.end < start) return null
    val marker = start + row.indent.length
    return TextEdit(old.text.removeRange(marker, old.end), marker)
}

/** 項目の先頭からカーソルを左へ動かしたら、前の行の終わりへ移る */
private fun leaveMarker(old: TextEdit, new: TextEdit): TextEdit? {
    if (old.text != new.text || !old.collapsed || !new.collapsed || new.end != old.end - 1) return null
    val start = lineStart(old.text, old.end)
    val row = parseRow(old.text.substring(start, lineEnd(old.text, old.end)))
    if (!row.isItem || old.end != start + row.prefix || start == 0) return null
    return TextEdit(old.text, start - 1)
}

/** カーソルが記法の途中に入らないようにする。範囲を選んでいるときは、記法をまるごと含める */
fun snapCursor(edit: TextEdit): TextEdit {
    fun prefixAt(offset: Int): IntRange? {
        val start = lineStart(edit.text, offset)
        val row = parseRow(edit.text.substring(start, lineEnd(edit.text, offset)))
        return if (row.isItem && offset < start + row.prefix) start..start + row.prefix else null
    }
    if (edit.collapsed) return prefixAt(edit.end)?.let { TextEdit(edit.text, it.last) } ?: edit
    val min = prefixAt(edit.min)?.first ?: edit.min
    val max = prefixAt(edit.max)?.let { if (edit.max == it.first) it.first else it.last } ?: edit.max
    return if (edit.start <= edit.end) TextEdit(edit.text, min, max) else TextEdit(edit.text, max, min)
}

private fun lineStart(text: String, offset: Int) = if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1

private fun lineEnd(text: String, offset: Int) = text.indexOf('\n', offset).let { if (it < 0) text.length else it }

// ---- ボタンとタップ ----

/** チェックを切り替えた結果。order は次に切り替えるときに渡す、項目の元の並び */
data class Checked(val edit: TextEdit, val order: List<String>)

/**
 * row 行目の項目の完了 / 未完了を、子孫ごと切り替える。
 * 子がすべて完了になったら親も完了にし、完了した親の子を外したら親も外す（ほかの子はそのまま）
 */
fun toggleCheck(edit: TextEdit, row: Int, order: List<String>): Checked {
    val rows = rowsOf(edit.text)
    val item = rows.getOrNull(row)?.takeIf { it.isItem } ?: return Checked(edit, order)
    var result = switchItem(edit, row, order, withChildren = true)
    // 項目は親の下の範囲でしか動かないので、親の行番号は変わらない
    for (parent in ancestorsOf(rows, row)) {
        val now = rowsOf(result.edit.text)
        val children = now.subList(parent + 1, treeEnd(now, parent) + 1)
        if (now[parent].done != item.done || (!item.done && !children.all { it.done })) break
        result = switchItem(result.edit, parent, result.order, withChildren = false)
    }
    return result
}

/**
 * 1 つの項目を切り替えて、下の項目ごと動かす。完了にしたら、同じ親の項目の中でいちばん下へ移す。
 * 外したら order（チェックで動かす前の並び）をもとに元の場所へ戻す。withChildren なら、子孫も同じ状態と元の並びにする
 */
private fun switchItem(edit: TextEdit, row: Int, order: List<String>, withChildren: Boolean): Checked {
    val rows = rowsOf(edit.text)
    val item = rows[row]
    val paths = pathsOf(rows)
    val ranks = ranksOf(paths, order)
    val siblings = siblingsOf(rows, row)
    val original = originalOrder(rows, ranks)
    var tree = (row..treeEnd(rows, row)).toList()
    val newOrder: List<String>
    val before: Int
    if (item.done) {
        if (withChildren) tree = original.filter { it in tree }
        newOrder = order
        before = homeOf(rows, row, siblings, ranks)
    } else {
        newOrder = original.map { paths.getValue(it) }
        before = treeEnd(rows, siblings.last()) + 1
    }
    val (head, tail) = (rows.indices - tree.toSet()).partition { it < before }
    val marker = if (item.done) OPEN else DONE
    val toggled = rows.mapIndexed { i, r -> if (i == row || (withChildren && i in tree)) r.copy(marker = marker) else r }
    // 並び替えで範囲の前後が入れ替わることがあるので、選択は解除する
    return Checked(rebuild(edit.copy(start = edit.end), rows, toggled, head + tree + tail), newOrder)
}

/** チェックを外した項目の戻り先（この行の前に入れる） */
private fun homeOf(rows: List<Row>, row: Int, siblings: List<Int>, ranks: Map<Int, Int>): Int {
    val open = siblings.filter { !rows[it].done }
    val rank = ranks[row]
    if (rank == null && open.any { it > row }) return row // 動かしていない項目
    val next = open.firstOrNull { rank != null && (ranks[it] ?: -1) > rank }
    // 元の場所がわからない、または元からいちばん下なら、終わっていない項目のすぐ下
    return next ?: open.lastOrNull()?.let { treeEnd(rows, it) + 1 } ?: siblings.first()
}

/** 完了して下に移った項目を、覚えている場所（ranks）に戻したと考えたときの、項目の行番号の並び */
private fun originalOrder(rows: List<Row>, ranks: Map<Int, Int>): List<Int> {
    fun arrange(siblings: List<Int>): List<Int> {
        val (moved, placed) = siblings.partition { rows[it].done && it in ranks }
        val result = placed.toMutableList()
        for (i in moved.sortedByDescending { ranks.getValue(it) }) {
            val next = result.indexOfFirst { (ranks[it] ?: -1) > ranks.getValue(i) }
            result.add(if (next < 0) result.size else next, i)
        }
        return result.flatMap { i ->
            listOf(i) + if (treeEnd(rows, i) > i) arrange(siblingsOf(rows, i + 1)) else emptyList()
        }
    }
    return rows.indices.filter { rows[it].isItem && !(it > 0 && rows[it - 1].isItem) }
        .flatMap { first ->
            // ブロックの先頭が深い段で始まっていても、いちばん浅い段の並びから見る
            val block = (first until rows.size).takeWhile { rows[it].isItem }
            arrange(siblingsOf(rows, block.minBy { rows[it].level }))
        }
}

/** 項目の行番号 → 親からたどった文字。同じ名前の項目が別の親の下にあっても区別できるように */
private fun pathsOf(rows: List<Row>): Map<Int, String> = buildMap {
    val parents = ArrayDeque<Int>()
    rows.forEachIndexed { i, r ->
        if (!r.isItem) {
            parents.clear()
        } else {
            while (parents.isNotEmpty() && rows[parents.last()].level >= r.level) parents.removeLast()
            put(i, (parents.lastOrNull()?.let { get(it) + "\t" } ?: "") + r.content)
            parents.addLast(i)
        }
    }
}

/** 項目の行番号 → order の中での順番。同じ文字の項目がいくつもあれば、上から順に対応させる */
private fun ranksOf(paths: Map<Int, String>, order: List<String>): Map<Int, Int> {
    val places = order.withIndex().groupBy({ it.value }, { it.index })
    return paths.entries.groupBy({ it.value }, { it.key }).flatMap { (path, rows) ->
        rows.sorted().zip(places[path].orEmpty())
    }.toMap()
}

/** row 行目の項目の親、その親、… の行番号 */
private fun ancestorsOf(rows: List<Row>, row: Int): List<Int> = buildList {
    var level = rows[row].level
    for (i in row - 1 downTo 0) {
        if (!rows[i].isItem) break
        if (rows[i].level < level) {
            add(i)
            level = rows[i].level
        }
    }
}

/** row 行目と同じ親を持つ項目（自分も含む） */
private fun siblingsOf(rows: List<Row>, row: Int): List<Int> {
    val level = rows[row].level
    fun inGroup(i: Int) = i in rows.indices && rows[i].isItem && rows[i].level >= level
    var first = row
    while (inGroup(first - 1)) first--
    return generateSequence(first) { treeEnd(rows, it) + 1 }.takeWhile(::inGroup).toList()
}

/** 選んでいる行が、すべてチェック項目か */
fun isItemSelected(edit: TextEdit): Boolean {
    val rows = rowsOf(edit.text)
    return selectedRows(edit, rows).all { rows[it].isItem }
}

/** 選んでいる行を項目にする。すべて項目なら普通の行に戻す */
fun toggleItem(edit: TextEdit): TextEdit {
    val rows = rowsOf(edit.text)
    val targets = selectedRows(edit, rows)
    val marker = if (isItemSelected(edit)) "" else OPEN
    return rebuild(edit, rows, rows.mapIndexed { i, r ->
        if (i in targets && r.isItem == marker.isEmpty()) r.copy(marker = marker) else r
    })
}

/** 段を上げる（by = -1）/ 下げる（by = 1）。できないときは null */
fun shiftLevel(edit: TextEdit, by: Int): TextEdit? {
    val rows = rowsOf(edit.text)
    val selected = selectedRows(edit, rows)
    val targets = selected.singleOrNull()?.takeIf { rows[it].isItem }?.let { (it..treeEnd(rows, it)).toList() } ?: selected
    if (targets.isEmpty()) return null
    val shifted = rows.toMutableList()
    for (i in targets) {
        val level = rows[i].level + by
        if (level < 0 || (by > 0 && level > MAX_LEVEL)) return null
        // 項目は、1 つ上の項目より 2 段以上深くできない
        if (by > 0 && rows[i].isItem) {
            val above = shifted.getOrNull(i - 1)?.takeIf { it.isItem }?.level ?: -1
            if (level > above + 1) return null
        }
        shifted[i] = rows[i].copy(indent = "  ".repeat(level))
    }
    return rebuild(edit, rows, shifted)
}

/** row 行目の項目の子孫の、最後の行 */
private fun treeEnd(rows: List<Row>, row: Int): Int {
    var end = row
    while (end + 1 < rows.size && rows[end + 1].isItem && rows[end + 1].level > rows[row].level) end++
    return end
}

/** カーソルのある行。複数行を選んでいるときは、空の行を除いた全部 */
private fun selectedRows(edit: TextEdit, rows: List<Row>): List<Int> {
    val first = edit.text.substring(0, edit.min).count { it == '\n' }
    val last = edit.text.substring(0, edit.max).count { it == '\n' }
    return if (first == last) listOf(first) else (first..last).filter { rows[it].text.isNotBlank() }
}

/** 行頭の書き換えと並び替え（order は元の行番号の並び）を本文に反映し、カーソルを同じ文字の所に保つ */
private fun rebuild(edit: TextEdit, old: List<Row>, new: List<Row>, order: List<Int> = old.indices.toList()): TextEdit {
    fun move(offset: Int): Int {
        val row = edit.text.substring(0, offset).count { it == '\n' }
        val column = offset - lineStart(edit.text, offset)
        val newColumn = if (column >= old[row].prefix) new[row].prefix + column - old[row].prefix else minOf(column, new[row].prefix)
        return order.takeWhile { it != row }.sumOf { new[it].length + 1 } + newColumn
    }
    return snapCursor(TextEdit(order.joinToString("\n") { new[it].text }, move(edit.start), move(edit.end)))
}
