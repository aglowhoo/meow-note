package com.meownote.app.ui

import android.text.SpannableString
import android.text.style.URLSpan
import android.text.util.Linkify
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import com.meownote.app.data.CheckItem

/** メモの中のリンク（URL・メールアドレス・電話番号）。url は開くときの文字列（mailto: や tel: 付き） */
data class LinkSpan(val start: Int, val end: Int, val url: String)

/** URL・メールアドレス・電話番号などを Linkify で探す */
fun findLinks(text: String): List<LinkSpan> {
    if (text.isEmpty()) return emptyList()
    val s = SpannableString(text)
    @Suppress("DEPRECATION")
    Linkify.addLinks(s, Linkify.ALL)
    return s.getSpans(0, s.length, URLSpan::class.java)
        .map { LinkSpan(s.getSpanStart(it), s.getSpanEnd(it), it.url) }
        .sortedBy { it.start }
}

/** 押した位置にあるリンク。行の右の空いたところを押したときは拾わない */
fun linkAt(layout: TextLayoutResult, position: Offset, links: List<LinkSpan>): LinkSpan? {
    if (links.isEmpty() || layout.layoutInput.text.isEmpty()) return null
    val offset = layout.getOffsetForPosition(position)
    val line = layout.getLineForOffset(offset)
    if (position.y < layout.getLineTop(line) || position.y > layout.getLineBottom(line)) return null
    if (position.x < layout.getLineLeft(line) || position.x > layout.getLineRight(line)) return null
    return links.firstOrNull { offset >= it.start && offset < it.end }
}

/**
 * 入力欄の中の見た目（文字数と位置は変えない）。リンクに色と下線を付け、
 * チェック項目の記法は空白に見せ（上に箱を描く。ChecklistUi）、完了した項目は薄い色と打ち消し線にする
 */
data class NoteHighlight(
    val links: List<LinkSpan>,
    val linkColor: Color,
    val items: List<CheckItem>,
    val doneColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val shown = StringBuilder(text.text)
        for (i in items) {
            if (i.end <= text.length) for (k in i.start until i.contentStart) shown.setCharAt(k, ' ')
        }
        val styled = buildAnnotatedString {
            append(shown.toString())
            for (l in links) {
                if (l.end <= text.length) {
                    addStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline), l.start, l.end)
                }
            }
            for (i in items) {
                if (i.end > text.length) continue
                addStyle(SpanStyle(letterSpacing = checkPrefixSpacing(i).em), i.start, i.contentStart)
                if (i.done) {
                    addStyle(SpanStyle(color = doneColor, textDecoration = TextDecoration.LineThrough), i.contentStart, i.end)
                }
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}
