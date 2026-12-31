package com.meownote.app.data

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** メモ 1 件。DB の NOTE_TB の 1 行と、TAG_TB のタグ（title 列は使っていないので持たない） */
data class Note(
    val id: Long,
    val text: String,
    val created: LocalDateTime,
    val updated: LocalDateTime,
    val ear: Int,
    val tags: List<String> = emptyList(),
) {
    val isEarFolded: Boolean get() = ear >= 1
}

/** 並び順。prefValue は保存する値なので変えない */
enum class SortOrder(val prefValue: String, val byUpdate: Boolean, val newestFirst: Boolean) {
    UPDATED_DESC("0", true, true),
    UPDATED_ASC("1", true, false),
    CREATED_DESC("2", false, true),
    CREATED_ASC("3", false, false);

    companion object {
        fun fromPref(value: String?): SortOrder = entries.firstOrNull { it.prefValue == value } ?: UPDATED_DESC
    }
}

/** 並び順に合わせて表示・グループ分けに使う日時（更新日時順なら更新日時） */
fun Note.displayDate(sort: SortOrder): LocalDateTime = if (sort.byUpdate) updated else created

/** DB に保存する日時の書式 */
val DB_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
