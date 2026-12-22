package com.fadiga.cinetv.data

import android.util.JsonReader
import android.util.JsonToken
import java.io.File

/** Lê os arquivos baixados do servidor item a item e grava no banco em pequenos lotes. */
class Sync(private val db: Db, private val waitIfBusy: () -> Unit) {
    private fun JsonReader.str(): String? = when (peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> nextString().takeIf { it.isNotBlank() && it != "null" }
        JsonToken.NULL -> { nextNull(); null }
        JsonToken.BOOLEAN -> nextBoolean().toString()
        else -> { skipValue(); null }
    }

    private class Raw {
        var id = 0; var name: String? = null; var icon: String? = null; var cat: String? = null
        var ext: String? = null; var added = 0L; var year: Int? = null; var num = 0
    }

    private fun String?.toLongSafe() = this?.trim()?.substringBefore('.')?.toLongOrNull() ?: 0L

    /** percorre a lista; devolve quantos itens válidos leu */
    private fun read(file: File, onItem: (Raw) -> Unit): Int {
        var n = 0
        JsonReader(file.inputStream().buffered(1 shl 16).reader(Charsets.UTF_8)).use { r ->
            r.isLenient = true
            if (file.length() == 0L || r.peek() != JsonToken.BEGIN_ARRAY) return 0
            r.beginArray()
            while (r.hasNext()) {
                if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                val x = Raw()
                r.beginObject()
                while (r.hasNext()) when (r.nextName()) {
                    "stream_id", "series_id" -> x.id = r.str().toLongSafe().toInt()
                    "name" -> x.name = r.str()?.trim()
                    "stream_icon", "cover" -> x.icon = r.str()?.takeIf { it.startsWith("http") }
                    "category_id" -> x.cat = r.str()
                    "container_extension" -> x.ext = r.str()
                    "added", "last_modified" -> x.added = r.str().toLongSafe()
                    "releaseDate", "release_date", "year" -> r.str()?.take(4)?.toIntOrNull()?.let { if (it in 1900..2100) x.year = it }
                    "num" -> x.num = r.str().toLongSafe().toInt()
                    else -> r.skipValue()
                }
                r.endObject()
                if (x.id > 0 && !x.name.isNullOrBlank()) { onItem(x); n++ }
            }
        }
        return n
    }

    /**
     * Grava filmes ou séries. Com [full], remove no fim o que saiu da lista do servidor.
     * Itens cujo nome não mudou não são analisados de novo, o que deixa as atualizações rápidas.
     */
    fun items(kind: Kind, file: File, adultCats: Set<String>, full: Boolean, onProgress: (Int) -> Unit): Int {
        val gen = System.currentTimeMillis()
        val k = kind.ordinal.toLong()
        val w = db.writableDatabase
        val upd = w.compileStatement("UPDATE items SET icon=?, cat=?, ext=?, added=?, gen=? WHERE kind=? AND sid=? AND raw=?")
        val ins = w.compileStatement(
            "INSERT OR REPLACE INTO items(kind, sid, raw, name, norm, gkey, icon, cat, ext, added, year, quality, audio, adult, gen) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        )
        fun android.database.sqlite.SQLiteStatement.s(i: Int, v: String?) = if (v == null) bindNull(i) else bindString(i, v)
        val batch = ArrayList<Raw>(300)
        var done = 0
        fun flush() {
            if (batch.isEmpty()) return
            waitIfBusy()
            db.tx {
                for (x in batch) {
                    upd.clearBindings()
                    upd.s(1, x.icon); upd.s(2, x.cat); upd.s(3, x.ext); upd.bindLong(4, x.added); upd.bindLong(5, gen)
                    upd.bindLong(6, k); upd.bindLong(7, x.id.toLong()); upd.bindString(8, x.name!!)
                    if (upd.executeUpdateDelete() > 0) continue
                    val p = TitleParser.parse(x.name!!)
                    val year = p.year ?: x.year
                    val adult = x.cat in adultCats || Adult.isAdult(x.name)
                    ins.clearBindings()
                    ins.bindLong(1, k); ins.bindLong(2, x.id.toLong()); ins.bindString(3, x.name!!); ins.bindString(4, p.title); ins.bindString(5, p.norm)
                    ins.bindString(6, if (adult) "a:${x.id}" else "${p.norm}|${year ?: ""}")
                    ins.s(7, x.icon); ins.s(8, x.cat); ins.s(9, x.ext); ins.bindLong(10, x.added)
                    if (year == null) ins.bindNull(11) else ins.bindLong(11, year.toLong())
                    ins.s(12, p.quality); ins.s(13, p.audio); ins.bindLong(14, if (adult) 1 else 0); ins.bindLong(15, gen)
                    ins.executeInsert()
                }
            }
            done += batch.size
            batch.clear()
            onProgress(done)
        }
        val n = try {
            read(file) { batch.add(it); if (batch.size >= 300) flush() }.also { flush() }
        } finally { upd.close(); ins.close() }
        if (full && n > 0) db.tx { it.execSQL("DELETE FROM items WHERE kind=$k AND gen<$gen") }
        return n
    }

    fun live(file: File, cats: List<Category>): Int {
        val adultCats = cats.filter { it.adult }.map { it.id }.toSet()
        val intlCats = cats.filter { LiveGroups.isForeign(norm(it.name)) }.map { it.id }.toSet()
        val h24Cats = cats.filter { LiveGroups.is24h(norm(it.name)) }.map { it.id }.toSet()
        val list = ArrayList<Raw>()
        read(file) { list.add(it) }
        if (list.isEmpty()) return 0
        db.tx { d ->
            d.execSQL("DELETE FROM live")
            val ins = d.compileStatement(
                "INSERT OR REPLACE INTO live(sid, gkey, name, icon, cat, num, quality, adult, region, net, prem, intl, h24) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            )
            for (x in list) {
                val p = ChannelParser.parse(x.name!!)
                val n = p.key
                val full = norm(x.name!!)
                val adult = x.cat in adultCats || Adult.isAdult(x.name)
                ins.clearBindings()
                ins.bindLong(1, x.id.toLong()); ins.bindString(2, if (adult) "a:$n" else n); ins.bindString(3, p.base)
                x.icon?.let { ins.bindString(4, it) }; x.cat?.let { ins.bindString(5, it) }
                ins.bindLong(6, x.num.toLong()); p.quality?.let { ins.bindString(7, it) }
                ins.bindLong(8, if (adult) 1 else 0)
                Region.detect(x.name!!)?.let { ins.bindString(9, it) }
                OpenTv.network(n)?.let { ins.bindString(10, it) }
                ins.bindLong(11, LiveGroups.premiumRank(n).toLong())
                ins.bindLong(12, if (x.cat in intlCats || LiveGroups.isForeign(full)) 1 else 0)
                ins.bindLong(13, if (x.cat in h24Cats || LiveGroups.is24h(full)) 1 else 0)
                ins.executeInsert()
            }
            ins.close()
        }
        return list.size
    }
}
