package com.meownote.app.pin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.meownote.app.data.NoteRepository
import com.meownote.app.data.SortOrder
import com.meownote.app.widget.NoteListWidget
import kotlin.concurrent.thread

/** ピンした通知がスワイプで消されたとき、出し直す */
class PinActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DISMISSED) return
        val id = intent.getLongExtra(EXTRA_NOTE_ID, -1)
        if (id < 0) return
        val pins = PinNotifier(context)
        val pending = goAsync()
        thread {
            try {
                pins.repostSilently(id, NoteRepository(context).get(id))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DISMISSED = "com.meownote.app.PIN_DISMISSED"
    }
}

/** 端末の再起動後・アプリの更新後に、ピンした通知を出し直す */
class PinRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pins = PinNotifier(context)
        val pending = goAsync()
        thread {
            try {
                if (pins.ids.isNotEmpty()) pins.sync(NoteRepository(context).query(SortOrder.UPDATED_DESC))
                // アプリを更新したあとも、ウィジェットを新しい作りで描き直す
                NoteListWidget.updateAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}
