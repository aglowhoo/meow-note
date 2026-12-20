package com.meownote.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import com.meownote.app.MainActivity
import com.meownote.app.R
import com.meownote.app.data.Note
import com.meownote.app.data.NoteRepository
import com.meownote.app.data.Prefs
import com.meownote.app.data.SortOrder
import com.meownote.app.data.checklistDisplayText
import com.meownote.app.pin.ACTION_OPEN_NOTE
import com.meownote.app.pin.EXTRA_NOTE_ID
import com.meownote.app.ui.DarkMeow
import com.meownote.app.ui.LightMeow
import com.meownote.app.ui.MeowColors
import kotlin.concurrent.thread

/** ウィジェットの「メモを書きはじめる」から MainActivity を開くときの action */
const val ACTION_NEW_NOTE = "com.meownote.app.NEW_NOTE"

/** 一覧に出す件数。これより多いときは最後に「続きを表示」を出す */
private const val MAX_ITEMS = 25

/** 1 件の本文としてウィジェットに送る文字数。表示は 3 行までなので、長いメモを丸ごと送らないようにする */
private const val PREVIEW_CHARS = 300

/** ウィジェットに表示するメモ。prefValue は保存する値なので変えない */
enum class WidgetFilter(val prefValue: Int, val label: String) {
    ALL(0, "すべてのメモ"),
    EAR(1, "目印をつけたメモ"),
    NO_EAR(2, "目印のないメモ");

    fun matches(note: Note): Boolean = when (this) {
        ALL -> true
        EAR -> note.isEarFolded
        NO_EAR -> !note.isEarFolded
    }

    companion object {
        fun fromPref(value: Int): WidgetFilter = entries.firstOrNull { it.prefValue == value } ?: ALL
    }
}

/** ウィジェットごとの設定（並び順と表示するメモ） */
class WidgetPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("meow_widgets", Context.MODE_PRIVATE)

    fun sort(id: Int): SortOrder = SortOrder.fromPref(sp.getString("sort_$id", null))
    fun filter(id: Int): WidgetFilter = WidgetFilter.fromPref(sp.getInt("filter_$id", 0))

    fun save(id: Int, sort: SortOrder, filter: WidgetFilter) = sp.edit {
        putString("sort_$id", sort.prefValue)
        putInt("filter_$id", filter.prefValue)
    }

    fun remove(id: Int) = sp.edit {
        remove("sort_$id")
        remove("filter_$id")
    }
}

/** メモの一覧のウィジェット（3×3）。メモが変わるたびにアプリから [updateAll] で描き直す */
class NoteListWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        thread {
            try {
                ids.forEach { render(context, manager, it) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val prefs = WidgetPrefs(context)
        ids.forEach { prefs.remove(it) }
    }

    companion object {
        /** すべてのウィジェットを今のメモで描き直す。DB を読むのでバックグラウンドスレッドから呼ぶ */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NoteListWidget::class.java))
            ids.forEach { render(context, manager, it) }
        }

        /** 1 つのウィジェットを描き直す。DB を読むのでバックグラウンドスレッドから呼ぶ */
        fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val prefs = WidgetPrefs(context)
            val filter = prefs.filter(widgetId)
            val notes = NoteRepository(context).query(prefs.sort(widgetId)).filter { filter.matches(it) }
            val settings = Prefs(context).load()
            val palette = Palette(settings.theme, settings.dynamicColor)

            val views = RemoteViews(context.packageName, R.layout.widget_note_list)
            palette.apply(views, android.R.id.background, "setBackgroundTintList", Slot.BACKGROUND)
            palette.apply(views, R.id.empty, "setTextColor", Slot.TEXT_SUB)
            palette.apply(views, R.id.add, "setBackgroundTintList", Slot.ACCENT)
            palette.apply(views, R.id.add_icon, "setImageTintList", Slot.ON_ACCENT)
            palette.apply(views, R.id.add_text, "setTextColor", Slot.ON_ACCENT)

            val items = RemoteViews.RemoteCollectionItems.Builder()
                .setHasStableIds(true)
                .setViewTypeCount(2)
            notes.take(MAX_ITEMS).forEach { note ->
                items.addItem(note.id, noteItem(context, note, palette, settings.useLineBreaks))
            }
            if (notes.size > MAX_ITEMS) {
                val more = RemoteViews(context.packageName, R.layout.widget_item_more)
                palette.apply(more, R.id.item, "setTextColor", Slot.TEXT_SUB)
                // 空の fill-in なので、アプリを開くだけ
                more.setOnClickFillInIntent(R.id.item, Intent())
                items.addItem(-1L, more)
            }
            views.setRemoteAdapter(R.id.list, items.build())
            views.setEmptyView(R.id.list, R.id.empty)

            // メモをタップしたら開く（fill-in で action と note_id を足す）
            val openTemplate = Intent(context, MainActivity::class.java)
            views.setPendingIntentTemplate(
                R.id.list,
                PendingIntent.getActivity(
                    context, widgetId, openTemplate,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ),
            )
            val add = Intent(context, MainActivity::class.java).setAction(ACTION_NEW_NOTE)
            views.setOnClickPendingIntent(
                R.id.add,
                PendingIntent.getActivity(
                    context, widgetId, add,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            manager.updateAppWidget(widgetId, views)
        }

        private fun noteItem(context: Context, note: Note, palette: Palette, useLineBreaks: Boolean): RemoteViews {
            val item = RemoteViews(context.packageName, R.layout.widget_item_note)
            // アプリの一覧と同じく、設定「一覧で改行を表示する」がオフなら改行を詰める
            val text = checklistDisplayText(note.text).trim().take(PREVIEW_CHARS)
            item.setTextViewText(R.id.text, if (useLineBreaks) text else text.replace('\n', ' '))
            palette.apply(item, R.id.item, "setBackgroundTintList", Slot.CARD)
            palette.apply(item, R.id.text, "setTextColor", Slot.TEXT)
            val ear = if (note.isEarFolded) View.VISIBLE else View.GONE
            item.setViewVisibility(R.id.ear_cut, ear)
            item.setViewVisibility(R.id.ear_fold, ear)
            if (note.isEarFolded) {
                palette.apply(item, R.id.ear_cut, "setImageTintList", Slot.BACKGROUND)
                palette.apply(item, R.id.ear_fold, "setImageTintList", Slot.EAR)
            }
            item.setOnClickFillInIntent(
                R.id.item,
                Intent().setAction(ACTION_OPEN_NOTE).putExtra(EXTRA_NOTE_ID, note.id),
            )
            return item
        }
    }
}

/** ウィジェットで色を塗る場所。固定の配色での色と、「壁紙に合わせる」ときの色リソース */
private enum class Slot(val pick: (MeowColors) -> Color, val dynLight: Int, val dynDark: Int, val dynAuto: Int) {
    BACKGROUND({ it.background }, R.color.dyn_light_background, R.color.dyn_dark_background, R.color.widget_dyn_background),
    CARD({ it.card }, R.color.dyn_light_card, R.color.dyn_dark_card, R.color.widget_dyn_card),
    TEXT({ it.text }, R.color.dyn_light_text, R.color.dyn_dark_text, R.color.widget_dyn_text),
    TEXT_SUB({ it.textSub }, R.color.dyn_light_text_sub, R.color.dyn_dark_text_sub, R.color.widget_dyn_text_sub),
    ACCENT({ it.accent }, R.color.dyn_light_accent, R.color.dyn_dark_accent, R.color.widget_dyn_accent),
    ON_ACCENT({ it.onAccent }, R.color.dyn_light_on_accent, R.color.dyn_dark_on_accent, R.color.widget_dyn_on_accent),
    EAR({ it.earFold }, R.color.dyn_light_ear, R.color.dyn_dark_ear, R.color.widget_dyn_ear),
}

/**
 * ウィジェットの色。アプリのテーマ設定が「端末に合わせる」ならライトとダークの両方を渡して、
 * ホーム画面の側で切り替えてもらう。ライト / ダーク固定ならどちらにも同じ色を渡す。
 * 配色が「壁紙に合わせる」なら、色の値ではなく色リソースを渡す。ホーム画面の側で解決されるので、
 * 壁紙を変えたときもアプリを開かずに追いつく
 */
private class Palette(private val themePref: String, private val dynamicColor: Boolean) {
    private val light: MeowColors = if (themePref == "2") DarkMeow else LightMeow
    private val dark: MeowColors = if (themePref == "1") LightMeow else DarkMeow

    fun apply(views: RemoteViews, id: Int, method: String, slot: Slot) {
        if (dynamicColor) {
            val res = when (themePref) {
                "1" -> slot.dynLight
                "2" -> slot.dynDark
                else -> slot.dynAuto
            }
            views.setColorStateList(id, method, res)
        } else {
            views.setColorStateList(id, method, csl(slot.pick(light)), csl(slot.pick(dark)))
        }
    }

    private fun csl(c: Color) = ColorStateList.valueOf(c.toArgb())
}
