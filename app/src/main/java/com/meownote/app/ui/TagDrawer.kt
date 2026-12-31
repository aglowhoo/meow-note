package com.meownote.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.data.Tag

/** サイドバーの中身。「すべて」かタグを選ぶ。onSelect の null は「すべて」 */
@Composable
fun TagDrawer(total: Int, tags: List<Tag>, selected: String?, onSelect: (String?) -> Unit) {
    val c = LocalMeowColors.current
    ModalDrawerSheet(Modifier.width(300.dp), drawerContainerColor = c.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                "MEOW NOTE", color = c.textSub, fontSize = 13.sp, letterSpacing = 3.sp,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp),
            )
            TagRow("すべて", total, selected == null) { onSelect(null) }
            HorizontalDivider(color = c.background, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            if (tags.isEmpty()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("タグはまだありません", color = c.text, fontSize = 14.sp)
                    Text(
                        "メモを開いて、下の「＋」から付けられます",
                        color = c.textSub, fontSize = 12.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            tags.forEach { tag ->
                TagRow("#${tag.name}", tag.count, tag.name == selected) { onSelect(tag.name) }
            }
        }
    }
}

@Composable
private fun TagRow(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    NavigationDrawerItem(
        label = { Text(label, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        badge = { Text(count.toString(), fontSize = 12.sp) },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = c.accent.copy(alpha = 0.18f).compositeOver(c.card),
            unselectedContainerColor = Color.Transparent,
            selectedTextColor = c.text,
            unselectedTextColor = c.text,
            selectedBadgeColor = c.textSub,
            unselectedBadgeColor = c.textSub,
        ),
    )
}
