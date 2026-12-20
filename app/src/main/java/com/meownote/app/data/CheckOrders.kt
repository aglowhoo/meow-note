package com.meownote.app.data

import android.content.Context
import androidx.core.content.edit

/**
 * チェックで下へ移った項目を元の場所に戻すための、メモごとの項目の元の並び（toggleCheck の order）。
 * 本文には書かず端末だけに持つ（DB とバックアップの形を変えないため）
 */
class CheckOrders(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("meow_check_orders", Context.MODE_PRIVATE)

    fun load(id: Long): List<String> = sp.getString(id.toString(), null)?.split('\n').orEmpty()

    /** 完了した項目が残っていなければ、戻す先を覚えておく必要はない */
    fun save(id: Long, text: String, order: List<String>) = sp.edit {
        if (order.isNotEmpty() && findCheckItems(text).any { it.done }) putString(id.toString(), order.joinToString("\n"))
        else remove(id.toString())
    }

    fun delete(ids: Collection<Long>) = sp.edit { ids.forEach { remove(it.toString()) } }

    fun clear() = sp.edit { clear() }
}
