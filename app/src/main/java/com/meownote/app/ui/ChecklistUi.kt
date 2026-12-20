package com.meownote.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.data.CheckItem

// 編集画面のチェックボックスの寸法。どれも文字サイズに対する比率（em）

/** チェックボックスの欄の幅。記法の 6 文字をこの幅の空白に見せて、その上に箱を描く */
private const val BOX_COLUMN = 1.5f

/** 1 段ぶんの字下げ */
private const val LEVEL_STEP = 1.3f

private const val BOX_SIZE = 0.95f

/** Gen Interface JP Light の半角スペースの幅。フォントを替えたら合わせて変える */
private const val SPACE_WIDTH = 0.281f

/** 行頭の空白と記法（length 文字）を、段に合わせた幅の空白に見せるための字間 */
fun checkPrefixSpacing(item: CheckItem): Float =
    (item.level * LEVEL_STEP + BOX_COLUMN) / (item.contentStart - item.start) - SPACE_WIDTH

/** 押した位置にあるチェックボックス。押しやすいように、左は箱の外まで少し広く受ける */
fun checkItemAt(layout: TextLayoutResult, position: Offset, items: List<CheckItem>, fontPx: Float): CheckItem? {
    val length = layout.layoutInput.text.length
    return items.firstOrNull { item ->
        if (item.contentStart > length) return@firstOrNull false
        val line = layout.getLineForOffset(item.start)
        val left = item.level * LEVEL_STEP * fontPx
        position.y >= layout.getLineTop(line) && position.y < layout.getLineBottom(line) &&
            position.x >= left - BOX_SIZE * fontPx && position.x < left + BOX_COLUMN * fontPx
    }
}

/** 記法を空白に見せたところへ、チェックボックスを描く */
fun DrawScope.drawCheckBoxes(layout: TextLayoutResult, items: List<CheckItem>, fontPx: Float, c: MeowColors) {
    val size = BOX_SIZE * fontPx
    val stroke = 0.08f * fontPx
    val length = layout.layoutInput.text.length
    for (item in items) {
        if (item.contentStart > length) continue
        val left = item.level * LEVEL_STEP * fontPx + stroke / 2
        // 文字のまん中の高さに合わせる
        val top = layout.getLineBaseline(layout.getLineForOffset(item.start)) - 0.36f * fontPx - size / 2
        val corner = CornerRadius(size * 0.26f)
        if (item.done) {
            drawRoundRect(c.accent, Offset(left, top), Size(size, size), corner)
            val check = Path().apply {
                moveTo(left + size * 0.24f, top + size * 0.52f)
                lineTo(left + size * 0.43f, top + size * 0.70f)
                lineTo(left + size * 0.76f, top + size * 0.32f)
            }
            drawPath(check, c.onAccent, style = Stroke(stroke * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawRoundRect(
                c.textSub,
                Offset(left + stroke / 2, top + stroke / 2),
                Size(size - stroke, size - stroke),
                corner,
                style = Stroke(stroke),
            )
        }
    }
}

/** 入力中だけキーボードのすぐ上に出すボタン。onOutdent / onIndent が null なら押せない（薄く表示する） */
@Composable
fun ChecklistToolbar(isItem: Boolean, onToggle: () -> Unit, onOutdent: (() -> Unit)?, onIndent: (() -> Unit)?) {
    val c = LocalMeowColors.current
    Row(Modifier.fillMaxWidth().height(44.dp)) {
        val cell = Modifier.weight(1f).fillMaxHeight()
        ToolbarButton(MeowIcons.CheckBox, if (isItem) "戻す" else "項目にする", if (isItem) c.accent else c.text, onToggle, cell)
        ToolbarButton(MeowIcons.Outdent, "上げる", c.text, onOutdent, cell)
        ToolbarButton(MeowIcons.Indent, "下げる", c.text, onIndent, cell)
    }
}

@Composable
private fun ToolbarButton(icon: ImageVector, label: String, color: Color, onClick: (() -> Unit)?, modifier: Modifier) {
    val tint = if (onClick != null) color else color.copy(alpha = 0.3f)
    Row(
        modifier.clickable(enabled = onClick != null) { onClick?.invoke() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, fontSize = 13.sp)
    }
}
