package com.meownote.app.data

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** タグは本文とは別に持つ（DB の TAG_TB）。ここは Android に依存しない名前の扱い */

const val TAG_NAME_MAX = 20

/** 入力されたものをタグの名前にする。空白と先頭の # を除いて 20 文字まで。何も残らなければ空 */
fun cleanTagName(input: String): String {
    val name = input.filterNot { it.isWhitespace() }.trimStart('#', '＃').take(TAG_NAME_MAX)
    // 絵文字などを 2 つに割らない
    return if (name.isNotEmpty() && name.last().isHighSurrogate()) name.dropLast(1) else name
}

/** 同じタグかを比べる形。全角と半角、大文字と小文字は区別しない */
fun tagKey(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

/** サイドバーの 1 行 */
data class Tag(val name: String, val count: Int)

/** 入力中に出す候補。まだ付いていないタグのうち、打った文字を含むもの（何も打っていなければ全部） */
fun tagCandidates(all: List<Tag>, attached: List<String>, input: String): List<String> {
    val typed = tagKey(cleanTagName(input))
    val used = attached.map(::tagKey).toSet()
    return all.map { it.name }.filter { tagKey(it) !in used && tagKey(it).contains(typed) }
}

/** メモごとのタグから、件数を付けて名前順に並べる */
fun countTags(tagsOfNotes: List<List<String>>): List<Tag> {
    val collator = Collator.getInstance(Locale.JAPANESE)
    return tagsOfNotes.flatten()
        .groupBy(::tagKey)
        .map { (_, names) -> Tag(names.first(), names.size) }
        .sortedWith { a, b -> collator.compare(a.name, b.name) }
}
