package com.meownote.app.pin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.edit
import com.meownote.app.MainActivity
import com.meownote.app.R
import com.meownote.app.data.Note
import com.meownote.app.data.checklistDisplayText

/** 通知やショートカットからメモを開くときの Intent */
const val ACTION_OPEN_NOTE = "com.meownote.app.OPEN_NOTE"
const val EXTRA_NOTE_ID = "note_id"

/** 通知にピンできるメモの数 */
const val MAX_PINS = 10

enum class PinResult { PINNED, FULL }

/**
 * メモを通知に固定する（ピン）。ピンしたメモの id は SharedPreferences に持つ。
 * 通知はアプリの起動時・メモの変更時・端末の再起動後に [sync] で出し直す
 */
class PinNotifier(context: Context) {
    private val ctx = context.applicationContext
    val prefs: SharedPreferences = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val nm = ctx.getSystemService(NotificationManager::class.java)

    val ids: List<Long>
        get() = prefs.getString(KEY_IDS, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    private fun store(ids: List<Long>) = prefs.edit { putString(KEY_IDS, ids.joinToString(",")) }

    fun isPinned(id: Long) = id in ids

    fun pin(note: Note): PinResult {
        val current = ids
        if (note.id !in current) {
            if (current.size >= MAX_PINS) return PinResult.FULL
            store(current + note.id)
        }
        post(note)
        return PinResult.PINNED
    }

    fun unpin(id: Long) {
        store(ids - id)
        nm.cancel(TAG, id.toInt())
    }

    fun unpinAll() {
        ids.forEach { nm.cancel(TAG, it.toInt()) }
        store(emptyList())
    }

    /** ピンした通知をメモの今の内容で出し直す。消えたメモのピンは外す */
    fun sync(notes: List<Note>) {
        val byId = notes.associateBy { it.id }
        val current = ids
        val keep = current.filter { it in byId }
        if (keep != current) {
            (current - keep.toSet()).forEach { nm.cancel(TAG, it.toInt()) }
            store(keep)
        }
        keep.forEach { post(byId.getValue(it)) }
    }

    private fun ensureChannel() {
        if (nm.getNotificationChannel(CHANNEL) != null) return
        // 一覧の上のほうに出るよう「デフォルト」の重要度にする。音が鳴るのはピンした最初の 1 回だけ（setOnlyAlertOnce）
        val channel = NotificationChannel(CHANNEL, "ピンしたメモ", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "通知にピンしたメモを表示します"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    /** 通知をスワイプで消されたとき：ピンは外さず、音を鳴らさずにすぐ出し直す */
    fun repostSilently(id: Long, note: Note?) {
        if (id !in ids) return
        if (note == null) {
            unpin(id)
        } else {
            post(note, silent = true)
        }
    }

    private fun post(note: Note, silent: Boolean = false) {
        ensureChannel()
        val (title, body) = splitTitle(note.text)
        val requestCode = note.id.toInt()
        val open = Intent(ctx, MainActivity::class.java)
            .setAction(ACTION_OPEN_NOTE)
            .putExtra(EXTRA_NOTE_ID, note.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val dismissed = Intent(ctx, PinActionReceiver::class.java)
            .setAction(PinActionReceiver.ACTION_DISMISSED)
            .putExtra(EXTRA_NOTE_ID, note.id)
        val dismissedPending = PendingIntent.getBroadcast(ctx, requestCode, dismissed, flags)

        val builder = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_meow)
            .setColor(ctx.getColor(R.color.icon_cat))
            .setContentTitle(title)
            .setContentIntent(PendingIntent.getActivity(ctx, requestCode, open, flags))
            // Android 14 以降は固定通知もスワイプで消せてしまう（OS の仕様で止められない）ので、消されたらすぐ出し直す。
            // ピンを外すのはアプリの中から（編集画面のピンのボタン、メニューの「ピンをすべて外す」）
            .setDeleteIntent(dismissedPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
        if (silent) {
            // 音もバイブも出さない（NotificationCompat.setSilent と同じやり方：まとめ役の通知だけが鳴る設定にする）
            builder.setGroup(SILENT_GROUP).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
        }
        if (body.isNotEmpty()) {
            builder.setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body).setBigContentTitle(title))
        }
        nm.notify(TAG, requestCode, builder.build())
    }

    companion object {
        private const val PREFS = "meow_pins"
        const val KEY_IDS = "ids"
        private const val CHANNEL = "pin"
        private const val TAG = "pinned_note"
        private const val SILENT_GROUP = "pin_silent"

        /** 1 行目をタイトル、2 行目以降（前後の空白を除く）を本文にする。チェック項目は ☐ / ☑ で見せる */
        fun splitTitle(text: String): Pair<String, String> {
            val t = checklistDisplayText(text).trim()
            val i = t.indexOf('\n')
            return if (i < 0) t to "" else t.substring(0, i).trim() to t.substring(i + 1).trim()
        }
    }
}
