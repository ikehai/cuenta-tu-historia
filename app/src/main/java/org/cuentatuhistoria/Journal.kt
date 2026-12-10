package org.cuentatuhistoria

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.TimeZone

data class Answer(val id: String, val question: Int, val take: Int, val created: Long,
                  val state: String, val uri: String?, val partial: Boolean) {
    val filename: String get() = String.format(Locale.ROOT, "Pregunta %03d - Video %02d - %s - %s.mp4",
        question, take, SimpleDateFormat("yyyy-MM-dd HHmmss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(created)), id)
}

class Journal(context: Context) : SQLiteOpenHelper(context, "journal.db", null, 1) {
    private val root = File(context.filesDir, "recovery").apply { mkdirs() }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE answers(id TEXT PRIMARY KEY, question INTEGER NOT NULL, take INTEGER NOT NULL, created INTEGER NOT NULL, state TEXT NOT NULL, uri TEXT, partial INTEGER NOT NULL DEFAULT 0, UNIQUE(question,take))")
        db.execSQL("CREATE TABLE position(id INTEGER PRIMARY KEY CHECK(id=1), question INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun position(): Int? = readableDatabase.rawQuery("SELECT question FROM position WHERE id=1", null).use { if (it.moveToFirst()) it.getInt(0) else null }
    fun move(question: Int) {
        require(question in 1..120)
        writableDatabase.execSQL("INSERT OR REPLACE INTO position VALUES(1,?)", arrayOf(question))
    }
    @Synchronized fun begin(question: Int, protectActive: Boolean = false): Answer {
        if(protectActive) check(active.isEmpty()) { "Ya hay una grabación en curso" }
        require(question in 1..120)
        val db = writableDatabase
        db.beginTransaction()
        var protectedId: String? = null
        try {
            val take = db.rawQuery("SELECT COALESCE(MAX(take),0)+1 FROM answers WHERE question=?", arrayOf(question.toString())).use { it.moveToFirst(); it.getInt(0) }
            val a = Answer(UUID.randomUUID().toString(), question, take, System.currentTimeMillis(), "capturing", null, false)
            db.execSQL("INSERT INTO answers(id,question,take,created,state) VALUES(?,?,?,?,?)", arrayOf<Any>(a.id, question, take, a.created, a.state))
            dir(a).mkdirs()
            if(protectActive) { active.add(a.id); protectedId = a.id }
            db.setTransactionSuccessful()
            return a
        } catch(e: Exception) {
            protectedId?.let { active.remove(it) }; throw e
        } finally {
            try { db.endTransaction() } catch(e: Exception) { protectedId?.let { active.remove(it) }; throw e }
        }
    }
    fun list(): List<Answer> = readableDatabase.rawQuery("SELECT id,question,take,created,state,uri,partial FROM answers ORDER BY question,take", null).use { c ->
        buildList { while(c.moveToNext()) add(Answer(c.getString(0), c.getInt(1), c.getInt(2), c.getLong(3), c.getString(4), if(c.isNull(5)) null else c.getString(5), c.getInt(6) != 0)) }
    }
    fun update(a: Answer, state: String = a.state, uri: String? = a.uri, partial: Boolean = a.partial) {
        writableDatabase.update("answers", ContentValues().apply { put("state",state); put("uri",uri); put("partial",if(partial) 1 else 0) }, "id=?", arrayOf(a.id))
    }
    fun dir(a: Answer) = File(root, a.id)
    fun parts(a: Answer): List<File> = dir(a).listFiles()?.filter { it.extension == "mp4" }?.sortedBy { it.name } ?: emptyList()
    fun part(a: Answer, number: Int) = File(dir(a), String.format(Locale.ROOT, "%06d.mp4", number))
    companion object { val active: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet() }
    fun privateBytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

object StorageBudget {
    const val BITS_PER_SECOND = 1_896_000L
    const val PART_BYTES = 8L * 1024 * 1024
    const val SAFETY_BYTES = 64L * 1024 * 1024
    // Both copies coexist while publishing; also reserve one rollover and mux overhead.
    fun usable(free: Long, captured: Long): Long = (free - captured - SAFETY_BYTES - 2 * PART_BYTES).coerceAtLeast(0)
    fun minutes(free: Long, captured: Long, bitrate: Long = BITS_PER_SECOND) = usable(free, captured) / (2 * (bitrate / 8) * 60)
    fun canStart(free: Long, captured: Long) = usable(free, captured) >= 2 * PART_BYTES
    fun mustStop(free: Long, captured: Long) = usable(free, captured) < 2 * 1024 * 1024
}
