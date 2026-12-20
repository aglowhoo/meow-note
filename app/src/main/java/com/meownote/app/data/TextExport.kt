package com.meownote.app.data

import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** メモのテキスト書き出し。UTF-8・改行は CRLF、複数のメモは 1 件ずつのファイルを zip にまとめる */
object TextExport {
    private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun fileName(date: LocalDateTime) = "MeowNote_${date.format(DAY)}.txt"

    fun zipName(date: LocalDateTime) = "MeowNote_${date.format(DAY)}.zip"

    private fun bytes(text: String) = text.replace("\r\n", "\n").replace("\n", "\r\n").toByteArray(Charsets.UTF_8)

    fun writeText(out: OutputStream, text: String) = out.write(bytes(text))

    /** 同じ日のメモは「MeowNote_20261206 (1).txt」のように番号を付ける */
    fun writeZip(out: OutputStream, notes: List<Note>, sort: SortOrder) {
        val used = mutableMapOf<String, Int>()
        ZipOutputStream(out).use { zip ->
            for (note in notes) {
                val day = note.displayDate(sort).format(DAY)
                val n = used.merge(day, 1, Int::plus)!! - 1
                zip.putNextEntry(ZipEntry("MeowNote_$day${if (n > 0) " ($n)" else ""}.txt"))
                zip.write(bytes(note.text))
                zip.closeEntry()
            }
        }
    }
}
