package com.meownote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.data.Tag
import com.meownote.app.data.tagCandidates

/**
 * 編集画面の下のタグの欄。付いているタグは「×」で外し、「＋」で欄にそのまま入力して足す。
 * 入力中は、今あるタグの候補を上に出す。決定せずに欄を離れたら、打ちかけは捨てる
 */
@Composable
fun TagBar(attached: List<String>, all: List<Tag>, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    val c = LocalMeowColors.current
    var adding by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val close = {
        adding = false
        input = ""
    }
    Column(Modifier.fillMaxWidth()) {
        val candidates = if (adding) tagCandidates(all, attached, input) else emptyList()
        if (candidates.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 6.dp),
            ) {
                candidates.forEach { name ->
                    Chip(onClick = { onAdd(name); close() }) {
                        Text("#$name", color = c.textSub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            attached.forEach { name ->
                Chip {
                    Text("#$name", color = c.text, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { onRemove(name) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(MeowIcons.Close, contentDescription = "「$name」を外す", tint = c.textSub, modifier = Modifier.size(14.dp))
                    }
                }
            }
            if (adding) {
                val focus = remember { FocusRequester() }
                var focused by remember { mutableStateOf(false) }
                Chip {
                    Text("#", color = c.textSub, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle(color = c.text, fontSize = 13.sp, fontFamily = GenInterface),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onAdd(input); close() }),
                        modifier = Modifier
                            .width(140.dp)
                            .padding(start = 2.dp, end = 12.dp)
                            .focusRequester(focus)
                            .onFocusChanged {
                                if (it.isFocused) focused = true else if (focused) close()
                            },
                    )
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                IconButton(onClick = { adding = true }, modifier = Modifier.size(32.dp)) {
                    Icon(MeowIcons.Add, contentDescription = "タグを追加", tint = c.textSub, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun Chip(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier
            .padding(end = 8.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(c.background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
