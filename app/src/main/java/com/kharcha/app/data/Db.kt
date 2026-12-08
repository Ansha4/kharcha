package com.kharcha.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class Txn(
    val id: Long = 0,
    val amount: Double,
    val category: String?,   // null = not categorised yet
    val payee: String,
    val note: String = "",
    val source: String,      // GPay, BHIM, SMS, Manual...
    val ts: Long,
)

data class Category(val name: String, val emoji: String, val color: Long)

val DEFAULT_CATEGORIES = listOf(
    Category("Food", "🍔", 0xFFF4511E),
    Category("Travel", "🛵", 0xFFFFB300),
    Category("Groceries", "🛒", 0xFF43A047),
    Category("Shopping", "🛍️", 0xFF8E24AA),
    Category("Bills", "⚡", 0xFF1E88E5),
    Category("Fun", "🎬", 0xFFE91E63),
    Category("Health", "💊", 0xFF00ACC1),
    Category("People", "👤", 0xFF6D4C41),
    Category("Other", "📦", 0xFF757575),
)

val PALETTE = listOf(
    0xFF3949AB, 0xFF00897B, 0xFFC0CA33, 0xFFD81B60, 0xFF5E35B1,
    0xFF039BE5, 0xFF7CB342, 0xFFFB8C00, 0xFF6D4C41, 0xFF546E7A,
)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "kharcha.db", null, 1) {

    companion object {
        @Volatile private var instance: Db? = null

        fun get(ctx: Context): Db = instance ?: synchronized(this) {
            instance ?: Db(ctx.applicationContext).also { instance = it }
        }

        private val _changes = MutableStateFlow(0)

        /** Ticks every time data changes, so screens can refresh. */
        val changes: StateFlow<Int> = _changes

        private fun bump() = _changes.update { it + 1 }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE txns(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                amount REAL NOT NULL,
                category TEXT,
                payee TEXT NOT NULL DEFAULT '',
                note TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT '',
                ts INTEGER NOT NULL)"""
        )
        db.execSQL("CREATE INDEX idx_txns_ts ON txns(ts)")
        db.execSQL("CREATE TABLE categories(name TEXT PRIMARY KEY, emoji TEXT NOT NULL, color INTEGER NOT NULL, pos INTEGER NOT NULL)")
        DEFAULT_CATEGORIES.forEachIndexed { i, c ->
            db.insert("categories", null, ContentValues().apply {
                put("name", c.name); put("emoji", c.emoji); put("color", c.color); put("pos", i)
            })
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---------- transactions ----------

    private val cols = "id, amount, category, payee, note, source, ts"

    private fun Cursor.toTxn() = Txn(
        id = getLong(0),
        amount = getDouble(1),
        category = if (isNull(2)) null else getString(2),
        payee = getString(3),
        note = getString(4),
        source = getString(5),
        ts = getLong(6),
    )

    private fun Txn.toValues() = ContentValues().apply {
        put("amount", amount)
        if (category == null) putNull("category") else put("category", category)
        put("payee", payee)
        put("note", note)
        put("source", source)
        put("ts", ts)
    }

    private fun txns(sql: String, vararg args: Any): List<Txn> =
        readableDatabase.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(c.toTxn()) }
        }

    private fun scalarDouble(sql: String, vararg args: Any): Double =
        readableDatabase.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getDouble(0) else 0.0
        }

    fun insert(t: Txn): Long = writableDatabase.insert("txns", null, t.toValues()).also { bump() }

    fun update(t: Txn) {
        writableDatabase.update("txns", t.toValues(), "id=?", arrayOf(t.id.toString()))
        bump()
    }

    fun setCategory(id: Long, category: String?) {
        val v = ContentValues().apply { if (category == null) putNull("category") else put("category", category) }
        writableDatabase.update("txns", v, "id=?", arrayOf(id.toString()))
        bump()
    }

    fun delete(id: Long) {
        writableDatabase.delete("txns", "id=?", arrayOf(id.toString()))
        bump()
    }

    fun get(id: Long): Txn? = txns("SELECT $cols FROM txns WHERE id=?", id).firstOrNull()

    fun between(from: Long, to: Long): List<Txn> =
        txns("SELECT $cols FROM txns WHERE ts>=? AND ts<? ORDER BY ts DESC", from, to)

    fun all(): List<Txn> = txns("SELECT $cols FROM txns ORDER BY ts DESC")

    fun total(from: Long, to: Long): Double =
        scalarDouble("SELECT SUM(amount) FROM txns WHERE ts>=? AND ts<?", from, to)

    /** Same payment seen from another source (e.g. GPay notification + bank SMS). */
    fun isDuplicate(amount: Double, source: String, since: Long): Boolean =
        scalarDouble(
            "SELECT COUNT(*) FROM txns WHERE ABS(amount - ?) < 0.01 AND ts >= ? AND source <> ?",
            amount, since, source,
        ) > 0

    fun lastCategoryForPayee(payee: String, excludeId: Long): String? {
        if (payee.isBlank()) return null
        return readableDatabase.rawQuery(
            "SELECT category FROM txns WHERE LOWER(payee)=LOWER(?) AND category IS NOT NULL AND id<>? ORDER BY ts DESC LIMIT 1",
            arrayOf(payee, excludeId.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    fun topCategories(limit: Int): List<String> =
        readableDatabase.rawQuery(
            "SELECT category, COUNT(*) AS n FROM txns WHERE category IS NOT NULL GROUP BY category ORDER BY n DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    // ---------- categories ----------

    fun categories(): List<Category> =
        readableDatabase.rawQuery("SELECT name, emoji, color FROM categories ORDER BY pos", null).use { c ->
            buildList { while (c.moveToNext()) add(Category(c.getString(0), c.getString(1), c.getLong(2))) }
        }

    fun addCategory(name: String, emoji: String) {
        val count = categories().size
        writableDatabase.insertWithOnConflict("categories", null, ContentValues().apply {
            put("name", name)
            put("emoji", emoji)
            put("color", PALETTE[count % PALETTE.size])
            put("pos", count + 100)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        bump()
    }

    fun deleteCategory(name: String) {
        writableDatabase.delete("categories", "name=?", arrayOf(name))
        writableDatabase.update("txns", ContentValues().apply { putNull("category") }, "category=?", arrayOf(name))
        bump()
    }
}
