package com.meownote.app.system

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.meownote.app.MainActivity
import com.meownote.app.R
import com.meownote.app.pin.ACTION_OPEN_NOTE
import com.meownote.app.pin.EXTRA_NOTE_ID

/** ホーム画面に置く、メモを開くショートカット */
object NoteShortcuts {
    private fun shortcutId(noteId: Long) = "note_$noteId"

    /** ランチャーに追加を頼む。ランチャーが対応していなければ false */
    fun request(context: Context, noteId: Long, label: String): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java)
        if (!sm.isRequestPinShortcutSupported) return false
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_NOTE)
            .putExtra(EXTRA_NOTE_ID, noteId)
        val info = ShortcutInfo.Builder(context, shortcutId(noteId))
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_shortcut_note))
            .setIntent(intent)
            .build()
        // すでに置いてあるショートカットなら名前だけ新しくする
        if (sm.pinnedShortcuts.any { it.id == info.id }) {
            sm.updateShortcuts(listOf(info))
            sm.enableShortcuts(listOf(info.id))
        }
        return sm.requestPinShortcut(info, null)
    }

    /** 消したメモのショートカットは押せないようにする */
    fun disable(context: Context, noteIds: Collection<Long>) {
        if (noteIds.isEmpty()) return
        val sm = context.getSystemService(ShortcutManager::class.java)
        sm.disableShortcuts(noteIds.map(::shortcutId), "このメモは削除されました")
    }
}
