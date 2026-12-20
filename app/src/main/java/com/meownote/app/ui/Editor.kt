package com.meownote.app.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.data.TextEdit
import com.meownote.app.data.adjustInput
import com.meownote.app.data.displayDate
import com.meownote.app.data.findCheckItems
import com.meownote.app.data.isItemSelected
import com.meownote.app.data.shiftLevel
import com.meownote.app.data.toggleCheck
import com.meownote.app.data.toggleItem
import com.meownote.app.pin.PinNotifier
import java.time.format.DateTimeFormatter

private val EDIT_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

private fun TextFieldValue.toEdit() = TextEdit(text, selection.start, selection.end)

/** 内側の部品が出す「ここが見えるように動かして」を止める。外側（cursorView）から出すものは止めない */
private fun Modifier.ignoreBringIntoView() = this then IgnoreBringIntoView

private data object IgnoreBringIntoView : ModifierNodeElement<IgnoreBringIntoViewNode>() {
    override fun create() = IgnoreBringIntoViewNode()
    override fun update(node: IgnoreBringIntoViewNode) = Unit
}

private class IgnoreBringIntoViewNode : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) = Unit
}

/** 一覧の上に重なって開く編集カード。閉じると自動で保存する */
@Composable
fun EditorOverlay(state: EditorState, vm: MainViewModel) {
    val c = LocalMeowColors.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var value by rememberSaveable(state.key, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(state.initialText, TextRange(state.initialText.length)))
    }
    val setText = { v: TextFieldValue ->
        value = v
        vm.updateDraft(v.text)
    }
    val setEdit = { e: TextEdit -> setText(TextFieldValue(e.text, TextRange(e.start, e.end))) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var shortcutLabel by remember { mutableStateOf<String?>(null) }
    var linkTapped by remember { mutableStateOf<Pair<LinkSpan, Int>?>(null) }
    val focus = remember { FocusRequester() }
    val note = state.id?.let { id -> vm.notes.firstOrNull { it.id == id } }
    val pinned = state.id != null && state.id in vm.pinnedIds
    val changed = value.text != state.initialText && !(state.id == null && value.text.isBlank())
    // 設定「確認ダイアログ：編集」がオンで、内容が変わっていれば保存するか聞く
    val close = {
        if (vm.settings.confirmSave && changed) confirmSave = true else vm.closeEditor(value.text)
    }

    // ---- 外の画面とのやりとり ----
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? -> uri?.let { vm.exportText(it, value.text) } }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!heard.isNullOrBlank()) {
            // カーソルの位置（選んでいる文字があれば置き換え）に入れる
            val start = minOf(value.selection.start, value.selection.end)
            val end = maxOf(value.selection.start, value.selection.end)
            val text = value.text.replaceRange(start, end, heard)
            setText(TextFieldValue(text, TextRange(start + heard.length)))
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.pinEditing(value.text)
        else vm.say("通知が許可されていないため、ピンできません")
    }

    val togglePin = {
        val id = state.id
        when {
            id != null && pinned -> vm.unpin(id)
            Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() ->
                vm.say("通知がオフです。端末の設定で Meow Note の通知を許可してください")
            else -> vm.pinEditing(value.text)
        }
    }

    val share = {
        if (value.text.isBlank()) {
            vm.say("空のメモは共有できません")
        } else {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, value.text)
            context.startActivity(Intent.createChooser(send, null))
        }
    }

    BackHandler(onBack = close)
    LaunchedEffect(state.key) {
        if (state.id == null && state.initialText.isEmpty()) focus.requestFocus()
    }

    val noRipple = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(c.scrim)
            .clickable(interactionSource = noRipple, indication = null, onClick = close),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(8.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(c.card)
                // カードの中のタップは後ろ（閉じる）に通さない
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = close) {
                    Icon(MeowIcons.Back, contentDescription = "閉じる", tint = c.text)
                }
                if (state.id == null) {
                    Text("新しいメモ", color = c.textSub, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
                }
                Spacer(Modifier.weight(1f))
                if (state.id != null) {
                    IconButton(onClick = {
                        if (vm.settings.confirmDelete) confirmDelete = true else vm.deleteEditingNote()
                    }) {
                        Icon(MeowIcons.Delete, contentDescription = "削除", tint = c.text)
                    }
                }
                IconButton(onClick = share) {
                    Icon(MeowIcons.Share, contentDescription = "共有", tint = c.text)
                }
                IconButton(onClick = togglePin) {
                    if (pinned) {
                        Icon(MeowIcons.Pin, contentDescription = "ピンを外す", tint = c.accent)
                    } else {
                        Icon(MeowIcons.PinOutline, contentDescription = "通知にピン", tint = c.text)
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(MeowIcons.More, contentDescription = "メニュー", tint = c.text)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("コピー") }, onClick = {
                            menu = false
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Meow Note", value.text))
                            // Android 13 以降は端末がコピーしたことを表示する
                            if (Build.VERSION.SDK_INT < 33) vm.say("コピーしました")
                        })
                        DropdownMenuItem(text = { Text("音声入力") }, onClick = {
                            menu = false
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                            )
                            try {
                                voiceLauncher.launch(intent)
                            } catch (e: ActivityNotFoundException) {
                                vm.say("この端末は音声入力に対応していません")
                            }
                        })
                        DropdownMenuItem(text = { Text("ファイルに書き出し") }, onClick = {
                            menu = false
                            exportLauncher.launch(vm.editorExportName())
                        })
                        DropdownMenuItem(text = { Text("ホーム画面に追加") }, onClick = {
                            menu = false
                            if (value.text.isBlank()) vm.say("空のメモは追加できません")
                            else shortcutLabel = PinNotifier.splitTitle(value.text).first.take(20)
                        })
                    }
                }
                EarCorner(
                    folded = (vm.editor?.ear ?: state.ear) >= 1,
                    onClick = vm::toggleEditorEar,
                    modifier = Modifier.size(width = 48.dp, height = 52.dp),
                    foldSize = 22f,
                )
            }
            // 上のボタン群と本文の区切り（下の日付の上の線と同じもの）
            HorizontalDivider(color = c.background, modifier = Modifier.padding(horizontal = 16.dp))

            val links = remember(value.text, vm.settings.autoLink) {
                if (vm.settings.autoLink) findLinks(value.text) else emptyList()
            }
            val checkItems = remember(value.text) { findCheckItems(value.text) }
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            // 入力中は、打つ・貼り付ける・カーソルを動かす・キーボードの高さが変わるたびに、カーソルの行が見える位置まで動かす。
            // この入力欄（古い形の BasicTextField）が自分で動かすのはフォーカスを得たときだけで、しかもタップ前の
            // カーソルの位置へ飛ぶので、そちらは ignoreBringIntoView で止めている
            var focused by remember { mutableStateOf(false) }
            val cursorView = remember { BringIntoViewRequester() }
            val density = LocalDensity.current
            val imeBottom = WindowInsets.ime.getBottom(density)
            var lastImeBottom by remember { mutableIntStateOf(0) }
            // チェックを切り替えた直後の中身。カーソルが画面の外にあっても、ここから変わるまでは追いかけない
            var justChecked by remember { mutableStateOf<TextEdit?>(null) }
            LaunchedEffect(layout, value.selection, imeBottom, focused) {
                // キーボードが閉じていくときは動かさない（読んでいる場所が変わらないように）
                val imeShrinking = imeBottom < lastImeBottom
                lastImeBottom = imeBottom
                if (imeShrinking) return@LaunchedEffect
                val l = layout ?: return@LaunchedEffect
                if (!focused || value.toEdit() == justChecked) return@LaunchedEffect
                val cursor = l.getCursorRect(value.selection.end.coerceIn(0, l.layoutInput.text.length))
                // キーボードにぴったり付かないよう、下に 1 行ぶんの余白を残す
                cursorView.bringIntoView(Rect(cursor.left, cursor.top, cursor.right, cursor.bottom + cursor.height))
            }
            // 戻る操作などでキーボードを閉じたら、カーソルも外す。続きを書くときは書きたい所をタップする
            val focusManager = LocalFocusManager.current
            var imeShown by remember { mutableStateOf(false) }
            LaunchedEffect(imeBottom > 0) {
                if (imeBottom > 0) {
                    imeShown = true
                } else if (imeShown) {
                    imeShown = false
                    justChecked = null
                    focusManager.clearFocus()
                }
            }
            val scroll = rememberScrollState()
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // 本文の外の余白をタップしても入力を始められるように。
                    // 本文の横や上の余白なら、その高さの行のいちばん近い文字へ。本文より下の空いたところなら最後へ
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val l = layout
                            val inText = Offset(pos.x - 18.dp.toPx(), pos.y + scroll.value - 14.dp.toPx())
                            val offset = if (l != null && inText.y < l.size.height) {
                                l.getOffsetForPosition(inText)
                            } else {
                                value.text.length
                            }
                            // 変換中の文字があれば確定させる（残すと、そこに続けて入力されてしまう）
                            value = TextFieldValue(value.text, TextRange(offset))
                            focus.requestFocus()
                        }
                    }
                    .verticalScroll(scroll)
                    .padding(end = 18.dp, top = 14.dp, bottom = 8.dp),
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        "メモを入力",
                        color = c.textSub,
                        fontSize = vm.settings.editorFontSize.sp,
                        modifier = Modifier.padding(start = 18.dp),
                    )
                }
                val fontPx = with(density) { vm.settings.editorFontSize.sp.toPx() }
                BasicTextField(
                    value = value,
                    onValueChange = { new ->
                        val typed = new.toEdit()
                        val adjusted = adjustInput(value.toEdit(), typed)
                        when {
                            adjusted == typed -> setText(new)
                            adjusted.text == typed.text -> setText(new.copy(selection = TextRange(adjusted.start, adjusted.end)))
                            else -> setEdit(adjusted)
                        }
                    },
                    textStyle = TextStyle(
                        color = c.text,
                        fontSize = vm.settings.editorFontSize.sp,
                        lineHeight = (vm.settings.editorFontSize * 1.6f).sp,
                        fontFamily = GenInterface,
                    ),
                    cursorBrush = SolidColor(c.accent),
                    visualTransformation = if (links.isEmpty() && checkItems.isEmpty()) {
                        VisualTransformation.None
                    } else {
                        NoteHighlight(links, c.accent, checkItems, c.textSub)
                    },
                    onTextLayout = { layout = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        // リンクとチェックボックスを軽くタップしたときだけ横取りする（リンクは「開く / テキストを編集」を聞く）。
                        // 長押しやドラッグは入力欄にそのまま渡す（文字の選択やスクロールのため）
                        .pointerInput(links, checkItems, fontPx) {
                            if (links.isEmpty() && checkItems.isEmpty()) return@pointerInput
                            // 左の余白もチェックボックスのタップとして受けるため、余白の外側で待つ。文字の位置はその分ずれる
                            val textOrigin = Offset(18.dp.toPx(), 0f)
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val l = layout ?: return@awaitEachGesture
                                val item = checkItemAt(l, down.position - textOrigin, checkItems, fontPx)
                                val link = if (item == null) linkAt(l, down.position - textOrigin, links) else null
                                if (item == null && link == null) return@awaitEachGesture
                                val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    waitForUpOrCancellation(PointerEventPass.Initial)
                                } ?: return@awaitEachGesture
                                if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    return@awaitEachGesture
                                }
                                up.consume()
                                if (link != null) {
                                    linkTapped = link to l.getOffsetForPosition(up.position - textOrigin)
                                } else if (item != null) {
                                    val (checked, order) = toggleCheck(value.toEdit(), item.row, vm.checkOrder)
                                    vm.checkOrder = order
                                    setEdit(checked)
                                    if (focused) justChecked = checked
                                }
                            }
                        }
                        .padding(start = 18.dp)
                        .focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused }
                        .bringIntoViewRequester(cursorView)
                        .ignoreBringIntoView()
                        .drawBehind { layout?.let { drawCheckBoxes(it, checkItems, fontPx, c) } },
                )
            }

            if (note != null) {
                HorizontalDivider(color = c.background, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Icon(MeowIcons.Clock, contentDescription = null, tint = c.textSub, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(note.displayDate(vm.settings.sort).format(EDIT_DATE), color = c.textSub, fontSize = 13.sp)
                }
            }

            if (focused && imeBottom > 0) {
                HorizontalDivider(color = c.background, modifier = Modifier.padding(horizontal = 16.dp))
                val edit = value.toEdit()
                val outdented = remember(edit) { shiftLevel(edit, -1) }
                val indented = remember(edit) { shiftLevel(edit, 1) }
                ChecklistToolbar(
                    isItem = remember(edit) { isItemSelected(edit) },
                    onToggle = { setEdit(toggleItem(value.toEdit())) },
                    onOutdent = outdented?.let { { setEdit(it) } },
                    onIndent = indented?.let { { setEdit(it) } },
                )
            }
        }
    }

    linkTapped?.let { (link, offset) ->
        AlertDialog(
            onDismissRequest = { linkTapped = null },
            title = { Text("リンク") },
            text = { Text(value.text.substring(link.start, link.end.coerceAtMost(value.text.length))) },
            confirmButton = {
                TextButton(onClick = {
                    linkTapped = null
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)))
                    } catch (e: ActivityNotFoundException) {
                        vm.say("開けるアプリがありません")
                    }
                }) { Text("開く") }
            },
            dismissButton = {
                TextButton(onClick = {
                    linkTapped = null
                    value = value.copy(selection = TextRange(offset))
                    focus.requestFocus()
                    keyboard?.show()
                }) { Text("テキストを編集") }
            },
        )
    }

    shortcutLabel?.let { label ->
        AlertDialog(
            onDismissRequest = { shortcutLabel = null },
            title = { Text("ホーム画面に追加") },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { shortcutLabel = it },
                    label = { Text("タイトル") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        focusedLabelColor = c.accent,
                        cursorColor = c.accent,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { shortcutLabel = null; vm.addShortcut(value.text, label.trim()) }) { Text("追加") }
            },
            dismissButton = { TextButton(onClick = { shortcutLabel = null }) { Text("キャンセル") } },
        )
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("編集") },
            text = { Text("変更を保存しますか？") },
            confirmButton = {
                TextButton(onClick = { confirmSave = false; vm.closeEditor(value.text) }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSave = false; vm.discardEditor() }) { Text("変更を破棄") }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("削除") },
            text = { Text("メモを削除しますか？") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteEditingNote() }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}
