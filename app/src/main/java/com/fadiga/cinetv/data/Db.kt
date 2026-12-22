package com.fadiga.cinetv.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Lista guardada no armazenamento do aparelho. A tela lê só a categoria aberta,
 * em vez de manter o catálogo inteiro na memória.
 */
class Db(ctx: Context) : SQLiteOpenHelper(ctx, "lite.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE cats(kind TEXT, id TEXT, name TEXT, pos INTEGER, adult INTEGER, PRIMARY KEY(kind, id)) WITHOUT ROWID")
        db.execSQL(
            "CREATE TABLE items(kind INTEGER, sid INTEGER, raw TEXT, name TEXT, norm TEXT, gkey TEXT, icon TEXT, cat TEXT, ext TEXT, " +
                "added INTEGER, year INTEGER, quality TEXT, audio TEXT, adult INTEGER, gen INTEGER, PRIMARY KEY(kind, sid))",
        )
        db.execSQL("CREATE INDEX items_cat ON items(kind, cat, added)")
        db.execSQL("CREATE INDEX items_added ON items(kind, added)")
        db.execSQL("CREATE INDEX items_group ON items(kind, gkey)")
        db.execSQL(
            "CREATE TABLE live(sid INTEGER PRIMARY KEY, gkey TEXT, name TEXT, icon TEXT, cat TEXT, num INTEGER, quality TEXT, " +
                "adult INTEGER, region TEXT, net TEXT, prem INTEGER, intl INTEGER, h24 INTEGER)",
        )
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        listOf("cats", "items", "live", "meta").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
        onCreate(db)
    }

    inline fun <T> tx(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            val r = block(db)
            db.setTransactionSuccessful()
            return r
        } finally { db.endTransaction() }
    }

    private fun <T> query(sql: String, vararg args: String, map: (Cursor) -> T?): List<T> =
        readableDatabase.rawQuery(sql, args).use { c ->
            val out = ArrayList<T>(c.count.coerceAtMost(6000))
            while (c.moveToNext()) map(c)?.let(out::add)
            out
        }

    fun meta(k: String): Long = query("SELECT v FROM meta WHERE k=?", k) { it.getLong(0) }.firstOrNull() ?: 0
    fun setMeta(k: String, v: Long) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO meta(k, v) VALUES(?, ?)", arrayOf<Any>(k, v))
    }

    fun clear() = tx { db -> listOf("cats", "items", "live", "meta").forEach { db.execSQL("DELETE FROM $it") } }

    // ---------- categorias ----------
    fun cats(kind: String): List<Category> =
        query("SELECT id, name, adult FROM cats WHERE kind=? ORDER BY pos", kind) { Category(it.getString(0), it.getString(1), it.getInt(2) == 1) }

    fun saveCats(kind: String, list: List<Category>) = tx { db ->
        db.delete("cats", "kind=?", arrayOf(kind))
        list.forEachIndexed { i, c ->
            db.insertWithOnConflict("cats", null, ContentValues().apply {
                put("kind", kind); put("id", c.id); put("name", c.name); put("pos", i); put("adult", if (c.adult) 1 else 0)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    /** categorias que têm pelo menos um título */
    fun usedCats(kind: Kind): Set<String> =
        query("SELECT DISTINCT cat FROM items WHERE kind=?", "${kind.ordinal}") { it.getString(0) }.toSet()

    // ---------- filmes e séries ----------
    private fun card(kind: Kind, c: Cursor) = Card(
        kind, c.getInt(0), c.getString(1), c.getString(2), if (c.isNull(3)) null else c.getInt(3), c.getString(4),
    )

    /** junta versões do mesmo título (4K, HD, dublado, legendado), mantendo a ordem */
    private fun List<Card>.grouped(): List<Card> {
        val seen = HashSet<String>(size * 2)
        return filter { seen.add(it.gkey) }
    }

    fun byCategory(kind: Kind, cat: String, limit: Int, adult: Boolean): List<Card> =
        query("SELECT sid, gkey, name, year, icon FROM items WHERE kind=? AND cat=?${if (adult) "" else " AND adult=0"} ORDER BY added DESC LIMIT $limit", "${kind.ordinal}", cat) { card(kind, it) }.grouped()

    fun recent(kind: Kind, limit: Int): List<Card> =
        query("SELECT sid, gkey, name, year, icon FROM items WHERE kind=? AND adult=0 ORDER BY added DESC LIMIT $limit", "${kind.ordinal}") { card(kind, it) }.grouped()

    fun bySids(kind: Kind, sids: List<Int>): List<Card> {
        if (sids.isEmpty()) return emptyList()
        val m = sids.take(200).chunked(100).flatMap { part ->
            query("SELECT sid, gkey, name, year, icon FROM items WHERE kind=? AND sid IN (${part.joinToString(",")})", "${kind.ordinal}") { card(kind, it) }
        }.associateBy { it.sid }
        return sids.mapNotNull { m[it] }.grouped()
    }

    fun search(kind: Kind, q: String, limit: Int): List<Card> {
        val words = norm(q).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val cond = words.joinToString(" AND ") { "norm LIKE ?" }
        val args = arrayOf("${kind.ordinal}") + words.map { "%$it%" } + arrayOf(words.joinToString(" ") + "%")
        return query(
            "SELECT sid, gkey, name, year, icon FROM items WHERE kind=? AND adult=0 AND $cond " +
                "ORDER BY (norm LIKE ?) DESC, added DESC LIMIT ${limit * 3}", *args,
        ) { card(kind, it) }.grouped().take(limit)
    }

    fun variants(kind: Kind, gkey: String): List<Variant> {
        class R(val sid: Int, val ext: String?, val q: String?, val a: String?, val cat: String?)
        val rows = query(
            "SELECT i.sid, i.ext, i.quality, i.audio, c.name FROM items i LEFT JOIN cats c ON c.kind=? AND c.id=i.cat WHERE i.kind=? AND i.gkey=? ORDER BY i.added DESC",
            kind.prefix, "${kind.ordinal}", gkey,
        ) { R(it.getInt(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4)) }
        val parsed = rows.map { r ->
            val p = r.cat?.let { TitleParser.parse(it) }
            val q = r.q ?: p?.quality
            val a = r.a ?: p?.audio
            val label = listOfNotNull(q, when (a) { "DUB" -> "Dublado"; "LEG" -> "Legendado"; else -> null }).joinToString(" · ")
            Variant(r.sid, r.ext, q, a, label)
        }
        if (parsed.size == 1) return parsed
        val count = parsed.groupingBy { it.label }.eachCount()
        val n = HashMap<String, Int>()
        return parsed.map { v ->
            if (v.label.isNotBlank() && count[v.label] == 1) v
            else {
                val i = (n[v.label] ?: 0) + 1
                n[v.label] = i
                v.copy(label = "${v.label.ifBlank { "Opção" }} $i")
            }
        }
    }

    // ---------- canais ----------
    fun channels(preferred: String): List<Channel> {
        class R(val sid: Int, val key: String, val name: String, val icon: String?, val cat: String?, val num: Int, val q: String?, val adult: Boolean,
                val region: String?, val net: String?, val prem: Int, val intl: Boolean, val h24: Boolean)
        val groups = LinkedHashMap<String, MutableList<R>>()
        query("SELECT sid, gkey, name, icon, cat, num, quality, adult, region, net, prem, intl, h24 FROM live") {
            R(it.getInt(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getInt(5), it.getString(6), it.getInt(7) == 1,
                it.getString(8), it.getString(9), it.getInt(10), it.getInt(11) == 1, it.getInt(12) == 1)
        }.forEach { groups.getOrPut(it.key) { ArrayList(2) }.add(it) }
        return groups.map { (k, l) ->
            val f = l.first()
            Channel(
                key = k, name = f.name, icon = l.firstNotNullOfOrNull { it.icon }, catIds = l.mapNotNullTo(HashSet()) { it.cat },
                variants = l.sortedBy { Quality.rank(it.q, preferred) }.mapIndexed { i, r -> LiveVariant(r.sid, r.q, r.q ?: "Opção ${i + 1}") },
                adult = f.adult, region = f.region, num = l.minOf { it.num }, net = f.net, premium = f.prem, intl = f.intl, h24 = f.h24,
            )
        }.sortedWith(compareBy({ if (it.num > 0) it.num else Int.MAX_VALUE }, { it.name }))
    }
}
