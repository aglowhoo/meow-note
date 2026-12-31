package com.meownote.app.ui

import android.app.Application
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meownote.app.data.BackupException
import com.meownote.app.data.Note
import com.meownote.app.data.NoteRepository
import com.meownote.app.data.Prefs
import com.meownote.app.data.Settings
import com.meownote.app.data.Tag
import com.meownote.app.data.TextExport
import com.meownote.app.data.cleanTagName
import com.meownote.app.data.countTags
import com.meownote.app.data.tagKey
import com.meownote.app.pin.MAX_PINS
import com.meownote.app.pin.PinNotifier
import com.meownote.app.pin.PinResult
import com.meownote.app.system.NoteShortcuts
import com.meownote.app.widget.NoteListWidget
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 編集中のメモ。id が null なら新しいメモ。key は開くたびに変わる（入力欄の状態を開き直しで持ち越さないため） */
data class EditorState(
    val id: Long?,
    val initialText: String,
    val ear: Int,
    val key: Long,
    val tags: List<String> = emptyList(),
)

/** id は同じ文言が続いたときも表示し直すためのもの */
data class UiMessage(val text: String, val id: Long)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NoteRepository(app)
    private val prefs = Prefs(app)
    private val pins = PinNotifier(app)
    private val sounds = Sounds(app)

    var notes by mutableStateOf<List<Note>>(emptyList())
        private set

    /** 全部のメモのタグと件数（名前順） */
    var tags by mutableStateOf<List<Tag>>(emptyList())
        private set

    /** 絞り込んでいるタグ。null は「すべて」。保存はしない */
    var selectedTag by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var settings by mutableStateOf(prefs.load())
        private set

    /** 設定画面を表示しているか */
    var showSettings by mutableStateOf(false)
        private set

    /** 検索中か、と検索語 */
    var searchActive by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set

    /** 長押しで選んだメモ。空なら選択モードではない */
    var selection by mutableStateOf<Set<Long>>(emptySet())
        private set
    val selecting: Boolean get() = selection.isNotEmpty()

    /** 目印の絞り込み（目印をつけたメモだけ表示） */
    var earFilter by mutableStateOf(false)
        private set

    /** 絞り込み中に目印を外したメモ。絞り込みを解除するまで一覧に残す */
    private var tempVisible by mutableStateOf<Set<Long>>(emptySet())

    var editor by mutableStateOf<EditorState?>(null)
        private set
    private var editorSeq = 0L

    /** 編集中の本文（入力のたびに更新）。共有や通知から別のメモを開くとき、今のメモを保存するのに使う */
    private var editorDraft: String? = null

    /** 通知にピンしているメモ */
    var pinnedIds by mutableStateOf(pins.ids.toSet())
        private set
    private val pinListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PinNotifier.KEY_IDS) pinnedIds = pins.ids.toSet()
    }

    /** 画面下に出す短いメッセージ。新しいものが来たらすぐ差し替える（トーストのように溜まらない） */
    var message by mutableStateOf<UiMessage?>(null)
        private set
    private var messageSeq = 0L

    val visibleNotes: List<Note>
        get() {
            var list = if (earFilter) notes.filter { it.isEarFolded || it.id in tempVisible } else notes
            selectedTag?.let { tag ->
                val key = tagKey(tag)
                list = list.filter { note -> note.tags.any { tagKey(it) == key } }
            }
            val q = query.trim()
            if (searchActive && q.isNotEmpty()) {
                val orthographic = settings.orthographicSearch
                // 本文かタグのどちらか。タグは「#料理」と打っても当たるように # を付けて比べる
                list = list.filter { note ->
                    matchesSearch(note.text, q, orthographic) || note.tags.any { matchesSearch("#$it", q, orthographic) }
                }
            }
            return list
        }

    init {
        pins.prefs.registerOnSharedPreferenceChangeListener(pinListener)
        reload()
    }

    override fun onCleared() {
        pins.prefs.unregisterOnSharedPreferenceChangeListener(pinListener)
        sounds.release()
    }

    private fun reload() {
        viewModelScope.launch {
            refreshNotes()
            loaded = true
        }
    }

    /** 一覧を読み直し、ピンした通知とウィジェットも今の内容で出し直す */
    private suspend fun refreshNotes() {
        val list = withContext(Dispatchers.IO) { repo.query(settings.sort) }
        notes = list
        tags = countTags(list.map { it.tags })
        // 選んでいるタグを持つメモがなくなったら「すべて」に戻す
        selectedTag = selectedTag?.let { selected -> tags.firstOrNull { tagKey(it.name) == tagKey(selected) }?.name }
        withContext(Dispatchers.IO) {
            pins.sync(list)
            NoteListWidget.updateAll(getApplication())
        }
    }

    fun say(msg: String) {
        message = UiMessage(msg, ++messageSeq)
    }

    // ---- 設定 ----

    fun openSettings() {
        showSettings = true
    }

    fun closeSettings() {
        showSettings = false
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        val old = settings
        val new = transform(old)
        if (new == old) return
        settings = new
        prefs.save(new)
        if (new.sort != old.sort) reload()
        // ウィジェットの色と改行の扱いはアプリの設定に合わせている
        if (new.theme != old.theme || new.palette != old.palette || new.useLineBreaks != old.useLineBreaks) {
            viewModelScope.launch(Dispatchers.IO) { NoteListWidget.updateAll(getApplication()) }
        }
    }

    // ---- タグ ----

    fun selectTag(name: String?) {
        selectedTag = name
    }

    /** 編集中のメモにタグを付ける。新しいメモのタグは、メモを保存するときに一緒に保存する */
    fun addEditorTag(input: String) {
        val e = editor ?: return
        val cleaned = cleanTagName(input)
        if (cleaned.isEmpty()) return
        val key = tagKey(cleaned)
        if (e.tags.any { tagKey(it) == key }) return
        // 同じタグがすでにあれば、その書き方にそろえる
        val name = tags.firstOrNull { tagKey(it.name) == key }?.name ?: cleaned
        editor = e.copy(tags = e.tags + name)
        val id = e.id ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.addTag(id, name) }
            refreshNotes()
        }
    }

    fun removeEditorTag(name: String) {
        val e = editor ?: return
        editor = e.copy(tags = e.tags - name)
        val id = e.id ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.removeTag(id, name) }
            refreshNotes()
        }
    }

    // ---- 検索 ----

    fun openSearch() {
        selection = emptySet()
        searchActive = true
    }

    fun closeSearch() {
        searchActive = false
        query = ""
    }

    fun updateQuery(q: String) {
        query = q
    }

    // ---- 複数選択 ----

    /** 長押しで選択モードに入る。検索中は選べない */
    fun startSelection(note: Note) {
        if (searchActive) {
            say("検索中はメモを複数選択できません")
            return
        }
        selection = selection + note.id
    }

    fun toggleSelection(note: Note) {
        selection = if (note.id in selection) selection - note.id else selection + note.id
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun deleteSelected() {
        val ids = selection
        if (ids.isEmpty()) return
        selection = emptySet()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.delete(ids) }
            NoteShortcuts.disable(getApplication(), ids)
            tempVisible = tempVisible - ids
            say("${ids.size} 件のメモを削除しました")
            refreshNotes()
        }
    }

    // ---- 目印 ----

    fun toggleEarFilter() {
        earFilter = !earFilter
        tempVisible = emptySet()
        say(if (earFilter) "目印をつけたメモを絞り込みました" else "目印の絞り込みを解除しました")
    }

    fun toggleEar(note: Note) {
        viewModelScope.launch {
            if (settings.sound) {
                if (note.isEarFolded) sounds.earUnfold() else sounds.earFold()
            }
            if (note.isEarFolded) {
                withContext(Dispatchers.IO) { repo.setEar(note.id, 0) }
                if (earFilter) {
                    tempVisible = tempVisible + note.id
                    say("目印を一時的に外しました")
                } else {
                    say("目印を外しました")
                }
            } else {
                withContext(Dispatchers.IO) { repo.setEar(note.id, 1) }
                if (note.id in tempVisible) {
                    tempVisible = tempVisible - note.id
                    say("目印をつけ直しました")
                } else {
                    say("目印をつけました")
                }
            }
            editor?.let { e -> if (e.id == note.id) editor = e.copy(ear = if (note.isEarFolded) 0 else 1) }
            refreshNotes()
        }
    }

    fun openNew(initialText: String = "") {
        editorDraft = initialText
        editor = EditorState(null, initialText, if (settings.defaultEar) 1 else 0, ++editorSeq)
    }

    fun openNote(note: Note) {
        editorDraft = note.text
        editor = EditorState(note.id, note.text, note.ear, ++editorSeq, note.tags)
    }

    fun updateDraft(text: String) {
        editorDraft = text
    }

    /** 開いている編集カードがあれば保存して閉じる（別のメモを開く前に） */
    private fun saveOpenEditor() {
        val e = editor ?: return
        closeEditor(editorDraft ?: e.initialText)
    }

    /** 通知やホーム画面のショートカットからメモを開く */
    fun openNoteById(id: Long) {
        viewModelScope.launch {
            val note = withContext(Dispatchers.IO) { repo.get(id) }
            if (note == null) {
                say("メモが見つかりません（削除された可能性があります）")
                return@launch
            }
            if (editor?.id == id) return@launch
            saveOpenEditor()
            selection = emptySet()
            showSettings = false
            openNote(note)
        }
    }

    /** ウィジェットの「メモを書きはじめる」 */
    fun startNewNote() {
        saveOpenEditor()
        selection = emptySet()
        showSettings = false
        openNew()
    }

    /** ほかのアプリから「共有」で送られたテキストを新しいメモにする */
    fun receiveSharedText(text: String) {
        saveOpenEditor()
        selection = emptySet()
        showSettings = false
        openNew(text)
    }

    /**
     * 編集中の内容をその場で保存して、メモの id を返す（ピンやショートカットのため）。
     * 空の新しいメモなら null
     */
    private suspend fun commitEditor(text: String): Long? {
        val e = editor ?: return null
        return when {
            e.id == null && text.isBlank() -> null
            e.id == null -> {
                val id = withContext(Dispatchers.IO) { repo.insert(text, e.ear, e.tags) }
                editor = editor?.copy(id = id, initialText = text)
                refreshNotes()
                id
            }
            text != e.initialText && text.isNotBlank() -> {
                withContext(Dispatchers.IO) { repo.updateText(e.id, text) }
                editor = editor?.copy(initialText = text)
                refreshNotes()
                e.id
            }
            else -> e.id
        }
    }

    // ---- ピン ----

    /** 編集中のメモを通知にピンする（新しいメモは先に保存する） */
    fun pinEditing(text: String) {
        viewModelScope.launch {
            val id = commitEditor(text) ?: return@launch say("空のメモはピンできません")
            val note = withContext(Dispatchers.IO) { repo.get(id) } ?: return@launch
            when (withContext(Dispatchers.IO) { pins.pin(note) }) {
                PinResult.PINNED -> say("通知にピンしました")
                PinResult.FULL -> say("ピンできるのは $MAX_PINS 件までです")
            }
        }
    }

    fun unpin(id: Long) {
        pins.unpin(id)
        say("ピンを外しました")
    }

    // ---- ホーム画面に追加 ----

    fun addShortcut(text: String, label: String) {
        viewModelScope.launch {
            val id = commitEditor(text) ?: return@launch say("空のメモは追加できません")
            val ok = NoteShortcuts.request(getApplication(), id, label.ifBlank { "メモ" })
            if (!ok) say("このホームアプリはショートカットの追加に対応していません")
        }
    }

    // ---- テキスト書き出し ----

    /** 編集中のメモのファイル名（並び順に合わせた日付。新しいメモは今日） */
    fun editorExportName(): String {
        val note = editor?.id?.let { id -> notes.firstOrNull { it.id == id } }
        return TextExport.fileName(note?.let { if (settings.sort.byUpdate) it.updated else it.created } ?: LocalDateTime.now())
    }

    /** 選んだメモが 1 件ならテキスト、2 件以上なら zip */
    fun selectionExportName(): String {
        val chosen = notes.filter { it.id in selection }
        return if (chosen.size == 1) {
            TextExport.fileName(if (settings.sort.byUpdate) chosen[0].updated else chosen[0].created)
        } else {
            TextExport.zipName(LocalDateTime.now())
        }
    }

    val selectionExportIsZip: Boolean get() = selection.size > 1

    fun exportText(uri: Uri, text: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                        TextExport.writeText(it, text)
                    }
                }.isSuccess
            }
            say(if (ok) "ファイルに書き出しました" else "ファイルに書き出せませんでした")
        }
    }

    fun exportSelected(uri: Uri) {
        val chosen = notes.filter { it.id in selection }
        if (chosen.isEmpty()) return
        selection = emptySet()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                        if (chosen.size == 1) TextExport.writeText(it, chosen[0].text)
                        else TextExport.writeZip(it, chosen, settings.sort)
                    }
                }.isSuccess
            }
            say(if (ok) "${chosen.size} 件のメモを書き出しました" else "ファイルに書き出せませんでした")
        }
    }

    /** 編集画面の中で目印をつける / 外す */
    fun toggleEditorEar() {
        val e = editor ?: return
        if (e.id == null) {
            if (settings.sound) {
                if (e.ear >= 1) sounds.earUnfold() else sounds.earFold()
            }
            editor = e.copy(ear = if (e.ear >= 1) 0 else 1)
        } else {
            notes.firstOrNull { it.id == e.id }?.let { toggleEar(it) }
        }
    }

    /** 編集画面を閉じる。内容が変わっていれば保存する */
    fun closeEditor(text: String) {
        val e = editor ?: return
        editor = null
        editorDraft = null
        viewModelScope.launch {
            when {
                e.id == null && text.isBlank() -> Unit
                e.id == null -> {
                    withContext(Dispatchers.IO) { repo.insert(text, e.ear, e.tags) }
                    say("メモを作成しました")
                }
                text == e.initialText -> Unit
                text.isBlank() -> say("空のメモは保存しません（元の内容のままです）")
                else -> {
                    withContext(Dispatchers.IO) { repo.updateText(e.id, text) }
                    say("変更を保存しました")
                }
            }
            refreshNotes()
        }
    }

    /** 変更を保存せずに編集画面を閉じる（確認ダイアログの「変更を破棄」） */
    fun discardEditor() {
        editor = null
        editorDraft = null
    }

    fun deleteEditingNote() {
        val e = editor ?: return
        editor = null
        if (e.id == null) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.delete(listOf(e.id)) }
            NoteShortcuts.disable(getApplication(), listOf(e.id))
            tempVisible = tempVisible - e.id
            say("メモを削除しました")
            refreshNotes()
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                        repo.exportBackup(it)
                    }
                }.isSuccess
            }
            say(if (ok) "バックアップを書き出しました" else "バックアップを書き出せませんでした")
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use {
                        repo.importBackup(it)
                    }
                }
            }
            result.onSuccess { count ->
                selectedTag = null
                earFilter = false
                tempVisible = emptySet()
                say("メモを復元しました（${count} 件）")
            }.onFailure { err ->
                say((err as? BackupException)?.message ?: "ファイルを開けませんでした")
            }
            refreshNotes()
        }
    }
}

/** カタカナ → ひらがな（ァ〜ヶ は、文字コードがひらがなから 0x60 ずれている） */
fun toHiragana(s: String): String = buildString(s.length) {
    for (ch in s) append(if (ch in 'ァ'..'ヶ') ch - 0x60 else ch)
}

/** ひらがな → カタカナ */
fun toKatakana(s: String): String = buildString(s.length) {
    for (ch in s) append(if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch)
}

/**
 * 検索の一致判定。部分一致で、英字は大文字小文字を区別しない。
 * 表記ゆれ ON なら、検索語をひらがな / カタカナに変えたものでも探す
 */
fun matchesSearch(text: String, q: String, orthographic: Boolean): Boolean {
    if (text.contains(q, ignoreCase = true)) return true
    if (!orthographic) return false
    return text.contains(toHiragana(q), ignoreCase = true) || text.contains(toKatakana(q), ignoreCase = true)
}
