package com.meownote.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** 設定の中身 */
data class Settings(
    val sort: SortOrder = SortOrder.UPDATED_DESC,
    /** "0" = 端末に合わせる、"1" = ライト、"2" = ダーク */
    val theme: String = "0",
    /** "0" = ネコミミ（アプリの色）、"1" = 壁紙に合わせる */
    val palette: String = "0",
    val useLineBreaks: Boolean = true,
    val orthographicSearch: Boolean = true,
    /** 0 = 最大 … 4 = 最小（編集画面の文字サイズ） */
    val textSize: Int = 2,
    val defaultEar: Boolean = false,
    val autoLink: Boolean = true,
    val confirmSave: Boolean = false,
    val confirmDelete: Boolean = true,
    val sound: Boolean = true,
) {
    /** 配色を壁紙の色に合わせるか */
    val dynamicColor: Boolean get() = palette == "1"

    /** 編集画面の文字サイズ（sp）。最大 23 / 大 21 / 中 19 / 小 17 / 最小 15 */
    val editorFontSize: Float
        get() = when (textSize) {
            0 -> 23f
            1 -> 21f
            3 -> 17f
            4 -> 15f
            else -> 19f
        }
}

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("meow_prefs", Context.MODE_PRIVATE)

    fun load(): Settings = Settings(
        sort = SortOrder.fromPref(sp.getString("key_sort", "0")),
        theme = sp.getString("key_theme", "0") ?: "0",
        palette = sp.getString("key_palette", "0") ?: "0",
        useLineBreaks = sp.getBoolean("key_use_br", true),
        orthographicSearch = sp.getBoolean("key_jp_orthographic_variation_search", true),
        textSize = sp.getString("key_text_size", "2")?.toIntOrNull()?.coerceIn(0, 4) ?: 2,
        defaultEar = sp.getBoolean("key_default_ear", false),
        autoLink = sp.getBoolean("key_auto_link", true),
        confirmSave = sp.getBoolean("key_dialog_save", false),
        confirmDelete = sp.getBoolean("key_dialog_delete", true),
        sound = sp.getBoolean("key_sound", true),
    )

    fun save(s: Settings) = sp.edit {
        putString("key_sort", s.sort.prefValue)
        putString("key_theme", s.theme)
        putString("key_palette", s.palette)
        putBoolean("key_use_br", s.useLineBreaks)
        putBoolean("key_jp_orthographic_variation_search", s.orthographicSearch)
        putString("key_text_size", s.textSize.toString())
        putBoolean("key_default_ear", s.defaultEar)
        putBoolean("key_auto_link", s.autoLink)
        putBoolean("key_dialog_save", s.confirmSave)
        putBoolean("key_dialog_delete", s.confirmDelete)
        putBoolean("key_sound", s.sound)
    }
}
