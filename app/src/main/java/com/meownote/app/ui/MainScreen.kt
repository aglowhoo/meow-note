package com.meownote.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.R
import com.meownote.app.data.Note
import com.meownote.app.data.displayDate
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlinx.coroutines.launch

private sealed interface Entry {
    val key: String
    val month: YearMonth

    data class Header(override val month: YearMonth) : Entry {
        override val key get() = "h-$month"
    }

    data class Item(val note: Note, override val month: YearMonth) : Entry {
        override val key get() = "n-${note.id}"
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val CARD_FONT_SIZE = 15.sp
private val CARD_LINE_HEIGHT = 22.sp
private val CARD_TIME_FONT_SIZE = 11.sp
private const val CARD_MAX_LINES = 3
private val CARD_PADDING = 10.dp
private val BACKUP_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")

private fun YearMonth.label() = "%d / %02d".format(year, monthValue)

@Composable
fun MeowApp(vm: MainViewModel) {
    val c = LocalMeowColors.current
    val context = LocalContext.current

    // バックアップの書き出し・読み込み（SAF）
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(vm::exportBackup) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    // 選んだメモの書き出し（1 件ならテキスト、2 件以上なら zip）
    val exportTextLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let(vm::exportSelected) }
    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let(vm::exportSelected) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingImport = uri }

    // 音声入力：結果を本文にして新しいメモを開く
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) vm.openNew(text)
    }
    val startVoice = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        }
        try {
            voiceLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            vm.say("この端末は音声入力に対応していません")
        }
    }

    val sort = vm.settings.sort
    val visible = vm.visibleNotes
    val entries = remember(visible, sort) {
        buildList {
            var last: YearMonth? = null
            for (n in visible) {
                val ym = YearMonth.from(n.displayDate(sort))
                if (ym != last) {
                    add(Entry.Header(ym))
                    last = ym
                }
                add(Entry.Item(n, ym))
            }
        }
    }
    val listState = rememberLazyListState()
    // スクロールしたらロゴの位置に今見ている月を出す
    val rollMonth by remember(entries) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 8) null
            else entries.getOrNull(listState.firstVisibleItemIndex)?.month
        }
    }

    BackHandler(enabled = vm.selecting) { vm.clearSelection() }
    BackHandler(enabled = !vm.selecting && vm.searchActive) { vm.closeSearch() }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    // 引き出し（サイドバー）。上に別の画面があるときや、検索中・複数選択中は、左端から引いても開かない
    val drawer = rememberSideDrawerState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = drawer.isOpen) { drawer.close() }
    val covered = vm.editor != null || vm.showSettings
    // 通知や共有で別の画面が開いたら閉じる
    LaunchedEffect(covered) { if (covered) drawer.close() }
    val swipeable by rememberUpdatedState(!covered && !vm.searchActive && !vm.selecting)
    val edge = rememberEdgeSwipeWidth()

    Box(Modifier.fillMaxSize().background(c.background)) {
        SideDrawer(
            state = drawer,
            drawerWidth = 300.dp,
            drawerContent = {
                TagDrawer(total = vm.notes.size, tags = vm.tags, selected = vm.selectedTag) { tag ->
                    vm.selectTag(tag)
                    scope.launch { listState.scrollToItem(0) }
                    drawer.close()
                }
            },
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .edgeSwipeDrawer(edge, drawer, blocked = { !swipeable })
                // 横に払った動きはここで受け取る。受け取らないと、指を離した所のメモやボタンが押される
                .draggable(rememberDraggableState {}, Orientation.Horizontal)
                .statusBarsPadding().navigationBarsPadding(),
        ) {
            when {
                vm.selecting -> SelectionBar(
                    count = vm.selection.size,
                    onClose = vm::clearSelection,
                    onExport = {
                        val name = vm.selectionExportName()
                        if (vm.selectionExportIsZip) exportZipLauncher.launch(name) else exportTextLauncher.launch(name)
                    },
                    onDelete = {
                        if (vm.settings.confirmDelete) confirmDeleteSelected = true else vm.deleteSelected()
                    },
                )
                vm.searchActive -> SearchBar(
                    tag = vm.selectedTag,
                    query = vm.query,
                    onQuery = vm::updateQuery,
                    onClose = vm::closeSearch,
                )
                else -> TopBar(
                    tag = vm.selectedTag,
                    rollMonth = rollMonth,
                    earFilter = vm.earFilter,
                    onSearch = vm::openSearch,
                    onFilter = vm::toggleEarFilter,
                    onSettings = vm::openSettings,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (vm.loaded && entries.isEmpty()) {
                    EmptyState(
                        when {
                            vm.searchActive && vm.query.isNotBlank() -> EmptyKind.SEARCH
                            vm.earFilter && vm.selectedTag != null -> EmptyKind.TAG_EAR
                            vm.earFilter -> EmptyKind.EAR
                            else -> EmptyKind.DEFAULT
                        }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(entries, key = { it.key }) { e ->
                            when (e) {
                                is Entry.Header -> SectionHeader(e.month)
                                is Entry.Item -> NoteCard(
                                    note = e.note,
                                    sort = sort,
                                    useLineBreaks = vm.settings.useLineBreaks,
                                    selected = e.note.id in vm.selection,
                                    pinned = e.note.id in vm.pinnedIds,
                                    onOpen = {
                                        if (vm.selecting) vm.toggleSelection(e.note) else vm.openNote(e.note)
                                    },
                                    onLongPress = { vm.startSelection(e.note) },
                                    onEar = { vm.toggleEar(e.note) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(visible = !vm.selecting) {
                BottomBar(
                    onMenu = {
                        focusManager.clearFocus()
                        drawer.open()
                    },
                    onAdd = { vm.openNew() },
                    onMic = startVoice,
                )
            }
        }
        }

        AnimatedVisibility(
            visible = vm.showSettings,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            SettingsScreen(
                vm = vm,
                onExport = { exportLauncher.launch("MeowNoteBackup_${LocalDate.now().format(BACKUP_DATE)}.meowbk") },
                onImport = { importLauncher.launch(arrayOf("*/*")) },
            )
        }

        EditorHost(vm)

        // 設定画面や編集カードの上にも出るよう、いちばん上に重ねる
        MessagePill(
            vm.message,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp),
        )
    }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("削除") },
            text = { Text("選んだ ${vm.selection.size} 件のメモを削除しますか？") },
            confirmButton = {
                TextButton(onClick = { confirmDeleteSelected = false; vm.deleteSelected() }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("キャンセル") } },
        )
    }

    pendingImport?.let { uri ->
        val name = remember(uri) { displayName(context, uri) ?: "選んだファイル" }
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("バックアップから復元") },
            text = {
                Text("「$name」から復元します。\n今のメモはすべて置き換えられ、元に戻せません。")
            },
            confirmButton = {
                TextButton(onClick = { vm.importBackup(uri); pendingImport = null }) { Text("復元") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("キャンセル") } },
        )
    }
}

private fun displayName(context: android.content.Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }

@Composable
private fun TopBar(
    tag: String?,
    rollMonth: YearMonth?,
    earFilter: Boolean,
    onSearch: () -> Unit,
    onFilter: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // タグで絞り込んでいる間は、月に変えずにタグの名前を出す
        AnimatedContent(
            targetState = if (tag == null) rollMonth else null,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "roll",
        ) { month ->
            if (tag != null) {
                Text("#$tag", color = c.text, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (month == null) {
                Text("MEOW NOTE", color = c.text, fontSize = 15.sp, letterSpacing = 3.sp)
            } else {
                Text(month.label(), color = c.text, fontSize = 20.sp)
            }
        }
        IconButton(onClick = onSearch) {
            Icon(MeowIcons.Search, contentDescription = "検索", tint = c.text)
        }
        IconButton(onClick = onFilter) {
            CatFace(color = c.accent, filled = earFilter)
        }
        IconButton(onClick = onSettings) {
            Icon(MeowIcons.Settings, contentDescription = "設定", tint = c.text)
        }
    }
}

/** 検索中の上部バー。入力するとすぐ一覧が絞り込まれる */
@Composable
private fun SearchBar(tag: String?, query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val c = LocalMeowColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(MeowIcons.Back, contentDescription = "検索を閉じる", tint = c.text)
        }
        Box(
            Modifier
                .weight(1f)
                .height(42.dp)
                .clip(CircleShape)
                .background(c.card)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    if (tag == null) "メモを検索" else "#$tag の中を検索",
                    color = c.textSub, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 15.sp, fontFamily = GenInterface),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQuery("") }) {
                Icon(MeowIcons.Close, contentDescription = "検索語を消す", tint = c.textSub)
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** 複数選択中の上部バー */
@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onExport: () -> Unit, onDelete: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(MeowIcons.Close, contentDescription = "選択をやめる", tint = c.text)
        }
        Text("$count 件選択", color = c.text, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
        IconButton(onClick = onExport) {
            Icon(MeowIcons.Download, contentDescription = "ファイルに書き出し", tint = c.text)
        }
        IconButton(onClick = onDelete) {
            Icon(MeowIcons.Delete, contentDescription = "削除", tint = c.text)
        }
    }
}

@Composable
private fun SectionHeader(month: YearMonth) {
    val c = LocalMeowColors.current
    Text(
        month.label(),
        color = c.textSub,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    sort: com.meownote.app.data.SortOrder,
    useLineBreaks: Boolean,
    selected: Boolean,
    pinned: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onEar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalMeowColors.current
    val date = note.displayDate(sort)
    val shape = RoundedCornerShape(14.dp)
    // 1 行のメモでも 3 行のときと同じ高さにする（本文は上に寄せる）
    // 端末の文字サイズを大きくしたとき、sp は大きい値ほど広がり方が小さい（Android 14 以降）。
    // 行の高さや欄の幅は、実際の文字の大きさに比率を掛けて出す
    val density = LocalDensity.current
    val cardHeight = with(density) {
        // 端数で 1 画素でも足りないと最後の行が出ないので、行ごとに切り上げて 1 画素の余裕を足す
        val linePx = ceil(CARD_FONT_SIZE.toPx() * (CARD_LINE_HEIGHT.value / CARD_FONT_SIZE.value))
        (linePx * CARD_MAX_LINES + 1).toDp()
    } + CARD_PADDING * 2
    // 時刻（00:00）が 1 行に収まる幅。ふつうの文字サイズでは 40dp
    val dateWidth = maxOf(40.dp, with(density) { CARD_TIME_FONT_SIZE.toDp() } * 3.2f)
    Row(
        modifier
            .fillMaxWidth()
            .height(cardHeight)
            .clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.16f).compositeOver(c.card) else c.card)
            .then(if (selected) Modifier.border(1.5.dp, c.accent, shape) else Modifier)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.padding(start = 12.dp).width(dateWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("%02d".format(date.dayOfMonth), color = c.accent, fontSize = 20.sp, maxLines = 1, softWrap = false)
            Text(date.format(TIME), color = c.textSub, fontSize = CARD_TIME_FONT_SIZE, maxLines = 1, softWrap = false)
            if (pinned) {
                Icon(
                    MeowIcons.Pin,
                    contentDescription = "ピン中",
                    tint = c.accent,
                    modifier = Modifier.padding(top = 2.dp).size(13.dp),
                )
            }
        }
        Text(
            if (useLineBreaks) note.text.trim() else note.text.trim().replace('\n', ' '),
            color = c.text,
            fontSize = CARD_FONT_SIZE,
            lineHeight = CARD_LINE_HEIGHT,
            maxLines = CARD_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .align(Alignment.Top)
                .padding(start = 10.dp, top = CARD_PADDING, bottom = CARD_PADDING),
        )
        EarCorner(folded = note.isEarFolded, onClick = onEar, modifier = Modifier.width(44.dp).fillMaxHeight())
    }
}

/**
 * カード右端の目印（コード上の名前は ear）。タップでつける / 外す。つけているときは右上の角が折れて見える。
 * タップの波紋は出さず、折れた角が右上の角からふわっと広がる / 縮んで消える動きで手応えを出す
 */
@Composable
fun EarCorner(folded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, foldSize: Float = 18f) {
    val c = LocalMeowColors.current
    // 一覧をスクロールして出てきたカードは、最初から今の状態で描く（動くのは切り替えたときだけ）
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (folded) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (folded) 200 else 160,
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        ),
        label = "ear",
    )
    val noRipple = remember { MutableInteractionSource() }
    Box(modifier.clickable(interactionSource = noRipple, indication = null, onClick = onClick)) {
        if (progress > 0f) {
            androidx.compose.foundation.Canvas(Modifier.align(Alignment.TopEnd).size(foldSize.dp)) {
                val s = size.width
                val d = s * progress
                // 右上の角 (s, 0) を起点に、一辺 d の三角を描く
                val cut = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s - d, 0f); lineTo(s, 0f); lineTo(s, d); close()
                }
                val fold = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s - d, 0f); lineTo(s, d); lineTo(s - d, d); close()
                }
                drawPath(cut, c.background)
                drawPath(fold, c.earFold)
            }
        }
    }
}

private enum class EmptyKind { DEFAULT, EAR, TAG_EAR, SEARCH }

@Composable
private fun EmptyState(kind: EmptyKind) {
    val c = LocalMeowColors.current
    val (title, summary) = when (kind) {
        EmptyKind.DEFAULT -> "Meow Note へようこそ" to "下のボタンから\nメモを書きはじめましょう"
        EmptyKind.EAR -> "目印をつけたメモはありません" to "メモの右端をタップすると\n目印をつけられます"
        EmptyKind.TAG_EAR -> "目印をつけたメモはありません" to "タグで絞り込んでいるときは\nその中から表示されます"
        EmptyKind.SEARCH -> "一致するメモがみつかりません" to "タグや目印で絞り込んでいるときは\nその中から検索されます"
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = c.text, fontSize = 17.sp)
        Spacer(Modifier.height(8.dp))
        Text(summary, color = c.textSub, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
    }
}

@Composable
private fun BottomBar(onMenu: () -> Unit, onAdd: () -> Unit, onMic: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenu) {
            Icon(MeowIcons.Menu, contentDescription = "タグ", tint = c.text)
        }
        Spacer(Modifier.width(4.dp))
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(CircleShape)
                .background(c.accent)
                .clickable(onClick = onAdd),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(MeowIcons.Add, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                // ウィジェットのボタンと同じ文言
                stringResource(R.string.widget_add),
                color = c.onAccent,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(c.card).clickable(onClick = onMic),
            contentAlignment = Alignment.Center,
        ) {
            Icon(MeowIcons.Mic, contentDescription = "音声入力", tint = c.text, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun EditorHost(vm: MainViewModel) {
    var last by remember { mutableStateOf<EditorState?>(null) }
    vm.editor?.let { last = it }
    AnimatedVisibility(visible = vm.editor != null, enter = fadeIn(), exit = fadeOut()) {
        last?.let { EditorOverlay(it, vm) }
    }
}

/** 画面下のメッセージ。新しいメッセージが来たら中身をすぐ差し替え、しばらくしたら消える */
@Composable
private fun MessagePill(message: UiMessage?, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(message?.id) {
        if (message != null) {
            visible = true
            kotlinx.coroutines.delay(1800)
            visible = false
        }
    }
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Text(
            message?.text.orEmpty(),
            color = c.background,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(CircleShape)
                .background(c.text.copy(alpha = 0.88f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}
