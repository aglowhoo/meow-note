package com.meownote.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

private const val DB_NAME = "note_db"
private const val TABLE = "NOTE_TB"
private const val TAG_TABLE = "TAG_TB"

/** メモの DB。バックアップはこのファイルのコピーなので、表と列の名前を変えると前のバックアップが読めなくなる */
private class NoteDbHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        val columns = listOf(
            "_id INTEGER PRIMARY KEY AUTOINCREMENT",
            "title TEXT NOT NULL", // 使っていない。前のバックアップにもある列なので残している
            "text TEXT NOT NULL",
            "creation_date TEXT NOT NULL",
            "update_date TEXT NOT NULL",
            "ear INTEGER DEFAULT 0", // 1 以上なら目印つき
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS $TABLE (${columns.joinToString()})")
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        // WAL を使わず DB を 1 ファイルに保つ（バックアップがファイルのコピーで済むように）
        db.disableWriteAheadLogging()
        // タグの表は後から足した（4.0.0）。前の DB や前のバックアップにはないので、開くたびに用意する
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS $TAG_TABLE (note_id INTEGER NOT NULL, name TEXT NOT NULL, PRIMARY KEY (note_id, name))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
}

class BackupException(message: String) : Exception(message)

/** メモの読み書きとバックアップ。呼び出しはすべてバックグラウンドスレッドから行う */
class NoteRepository(context: Context) {
    private val appContext = context.applicationContext
    private val lock = Any()
    private var helper = NoteDbHelper(appContext)

    fun query(sort: SortOrder): List<Note> = synchronized(lock) {
        val column = if (sort.byUpdate) "update_date" else "creation_date"
        val dir = if (sort.newestFirst) "DESC" else "ASC"
        val tags = tags()
        helper.readableDatabase.query(
            TABLE, arrayOf("_id", "text", "creation_date", "update_date", "ear"),
            null, null, null, null, "$column $dir, _id $dir",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Note(
                            id = c.getLong(0),
                            text = c.getString(1),
                            created = parseDate(c.getString(2)),
                            updated = parseDate(c.getString(3)),
                            ear = c.getInt(4),
                            tags = tags[c.getLong(0)].orEmpty(),
                        )
                    )
                }
            }
        }
    }

    fun get(id: Long): Note? = synchronized(lock) {
        helper.readableDatabase.query(
            TABLE, arrayOf("_id", "text", "creation_date", "update_date", "ear"),
            "_id = ?", arrayOf(id.toString()), null, null, null,
        ).use { c ->
            if (!c.moveToFirst()) return@use null
            Note(
                id = c.getLong(0),
                text = c.getString(1),
                created = parseDate(c.getString(2)),
                updated = parseDate(c.getString(3)),
                ear = c.getInt(4),
                tags = tags()[id].orEmpty(),
            )
        }
    }

    /** メモの id ごとのタグ（付けた順） */
    private fun tags(): Map<Long, List<String>> =
        helper.readableDatabase.query(TAG_TABLE, arrayOf("note_id", "name"), null, null, null, null, "rowid").use { c ->
            buildMap<Long, MutableList<String>> {
                while (c.moveToNext()) getOrPut(c.getLong(0)) { mutableListOf() }.add(c.getString(1))
            }
        }

    fun addTag(id: Long, name: String) = synchronized(lock) {
        helper.writableDatabase.insertWithOnConflict(TAG_TABLE, null, tagValues(id, name), SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun removeTag(id: Long, name: String) = synchronized(lock) {
        helper.writableDatabase.delete(TAG_TABLE, "note_id=? AND name=?", arrayOf(id.toString(), name))
    }

    private fun tagValues(id: Long, name: String) = ContentValues().apply {
        put("note_id", id)
        put("name", name)
    }

    fun insert(text: String, ear: Int, tags: List<String> = emptyList()): Long = synchronized(lock) {
        val now = LocalDateTime.now().format(DB_DATE_FORMAT)
        val values = ContentValues().apply {
            put("title", "TITLE")
            put("text", text)
            put("creation_date", now)
            put("update_date", now)
            put("ear", ear)
        }
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow(TABLE, null, values)
            tags.forEach { db.insertOrThrow(TAG_TABLE, null, tagValues(id, it)) }
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    fun updateText(id: Long, text: String) = synchronized(lock) {
        val values = ContentValues().apply {
            put("text", text)
            put("update_date", LocalDateTime.now().format(DB_DATE_FORMAT))
        }
        helper.writableDatabase.update(TABLE, values, "_id=?", arrayOf(id.toString()))
    }

    /** 目印の変更では更新日時を変えない（並び順が変わらないように） */
    fun setEar(id: Long, ear: Int) = synchronized(lock) {
        val values = ContentValues().apply { put("ear", ear) }
        helper.writableDatabase.update(TABLE, values, "_id=?", arrayOf(id.toString()))
    }

    fun delete(ids: Collection<Long>) = synchronized(lock) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            ids.forEach {
                db.delete(TABLE, "_id=?", arrayOf(it.toString()))
                db.delete(TAG_TABLE, "note_id=?", arrayOf(it.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** バックアップの書き出し：DB ファイルをそのままコピーする */
    fun exportBackup(out: OutputStream) = synchronized(lock) {
        helper.readableDatabase // DB が無ければ作っておく
        helper.close()
        appContext.getDatabasePath(DB_NAME).inputStream().use { it.copyTo(out) }
    }

    /**
     * バックアップの読み込み：中身を確かめてから、今の DB を置き換える。
     * 確認に失敗したら今のデータには手を付けない。読み込んだメモの件数を返す
     */
    fun importBackup(input: InputStream): Int = synchronized(lock) {
        val temp = File(appContext.cacheDir, "import.tmp")
        try {
            temp.outputStream().use { input.copyTo(it) }
            val count = validateBackup(temp)
            // Android 以外で作られたファイルは user_version が 0 のことがある。
            // そのままだと SQLiteOpenHelper が新規 DB とみなすので 1 にそろえる
            SQLiteDatabase.openDatabase(temp.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                if (it.version != 1) it.version = 1
            }
            listOf("-journal", "-wal", "-shm").forEach { File(temp.path + it).delete() }
            helper.close()
            val dbFile = appContext.getDatabasePath(DB_NAME)
            dbFile.parentFile?.mkdirs()
            temp.inputStream().use { src -> dbFile.outputStream().use { src.copyTo(it) } }
            listOf("-journal", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
            helper = NoteDbHelper(appContext)
            count
        } finally {
            temp.delete()
        }
    }

    private fun validateBackup(file: File): Int {
        val header = ByteArray(16)
        val read = file.inputStream().use { it.read(header) }
        if (read < 16 || String(header, 0, 15, Charsets.US_ASCII) != "SQLite format 3") {
            throw BackupException("バックアップファイルではありません")
        }
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupException("ファイルを開けませんでした")
        }
        db.use {
            val columns = it.rawQuery("PRAGMA table_info($TABLE)", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(1).lowercase()) }
            }
            val required = setOf("_id", "text", "creation_date", "update_date", "ear")
            if (!columns.containsAll(required)) throw BackupException("メモのデータが見つかりませんでした")
            return it.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { c -> c.moveToFirst(); c.getInt(0) }
        }
    }

    private fun parseDate(s: String?): LocalDateTime = try {
        LocalDateTime.parse(s, DB_DATE_FORMAT)
    } catch (e: DateTimeParseException) {
        LocalDateTime.of(1970, 1, 1, 0, 0)
    } catch (e: NullPointerException) {
        LocalDateTime.of(1970, 1, 1, 0, 0)
    }
}
