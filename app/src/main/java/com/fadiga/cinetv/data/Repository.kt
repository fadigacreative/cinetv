package com.fadiga.cinetv.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class RepoState(
    val loading: Boolean = false,
    val message: String = "",
    val error: String? = null,
    val movieCats: List<Category> = emptyList(),
    val seriesCats: List<Category> = emptyList(),
    val liveCats: List<Category> = emptyList(),
    /** canais à mostrar (sem os ocultos) e a lista inteira */
    val channels: List<Channel> = emptyList(),
    val allChannels: List<Channel> = emptyList(),
    val adultUnlocked: Boolean = false,
    val connected: Boolean = false,
    /** mudam quando os dados de cada parte mudam */
    val liveStamp: Long = 0,
    val itemStamp: Long = 0,
) {
    val hasData get() = allChannels.isNotEmpty() || movieCats.isNotEmpty() || seriesCats.isNotEmpty()
    fun cats(k: Kind) = if (k == Kind.MOVIE) movieCats else seriesCats
}

class Repository(private val ctx: Context, val prefs: Prefs, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(RepoState())
    val state: StateFlow<RepoState> = _state.asStateFlow()

    @Volatile var api: XtreamApi? = null
        private set

    @Volatile private var job: Job? = null
    private val db = Db(ctx)
    val playerOpen = AtomicBoolean(false)

    /** uma linha de trabalho só, com prioridade um pouco menor que a da tela */
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread({ android.os.Process.setThreadPriority(5); r.run() }, "sync")
    }.asCoroutineDispatcher()
    private val sync = Sync(db) {
        // com o vídeo aberto, a atualização da lista espera
        while (playerOpen.get() && job?.isActive == true) Thread.sleep(500)
        if (job?.isActive == false) throw CancellationException()
    }
    private val dlLock = Mutex()

    fun start(force: Boolean = false) {
        if (job?.isActive == true && !force) return
        val old = job
        old?.cancel()
        job = scope.launch(worker) {
            old?.join()
            try {
                val t0 = System.currentTimeMillis()
                _state.update { it.copy(loading = !it.hasData, error = null, message = "") }
                if (!_state.value.hasData) loadSaved()
                val tSaved = System.currentTimeMillis() - t0
                api = connect()
                _state.update { it.copy(connected = true) }
                val now = System.currentTimeMillis()
                if (force || now - db.meta("live") > 6 * HOUR || _state.value.allChannels.isEmpty()) syncLive()
                if (force || now - db.meta("cats") > 6 * HOUR || _state.value.movieCats.isEmpty()) syncCats()
                _state.update { it.copy(loading = false) }
                for (k in Kind.entries) if (force || now - db.meta(k.prefix) > 12 * HOUR) syncItems(k)
                saveTimes(tSaved, System.currentTimeMillis() - t0)
                _state.update { it.copy(loading = false, message = "") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, message = "", error = if (it.hasData) "Lista não atualizada: ${e.message}" else e.message ?: e.toString()) }
            }
        }
    }

    private fun saveTimes(saved: Long, total: Long) {
        runCatching { File(ctx.filesDir, "load_times.txt").writeText("abertura ${saved / 100 / 10.0}s · atualização ${total / 1000}s") }
    }

    private fun loadSaved() {
        importHidden()
        val ch = db.channels(prefs.preferredQuality)
        val used = Kind.entries.associateWith { db.usedCats(it) }
        _state.update {
            it.copy(
                channels = shown(ch), allChannels = ch, liveCats = db.cats("live"),
                movieCats = visible(Kind.MOVIE, used), seriesCats = visible(Kind.SERIES, used),
                liveStamp = System.currentTimeMillis(), itemStamp = System.currentTimeMillis(), loading = false,
            )
        }
        _state.update { it.copy(loading = !it.hasData) }
    }

    /** depois que a lista completa foi lida, esconde categorias vazias */
    private fun visible(k: Kind, used: Map<Kind, Set<String>>): List<Category> {
        val all = db.cats(k.prefix)
        return if (db.meta(k.prefix) == 0L) all else all.filter { it.id in used.getValue(k) }
    }

    private fun shown(l: List<Channel>): List<Channel> {
        val h = prefs.hiddenChannels
        val words = prefs.hiddenCatWords
        if (h.isEmpty() && words.isEmpty()) return l
        val cats = if (words.isEmpty()) emptySet() else db.cats("live").filter { c -> norm(c.name).let { n -> words.any { it in n } } }.map { it.id }.toSet()
        return l.filter { c -> c.key !in h && (cats.isEmpty() || c.catIds.isEmpty() || c.catIds.any { it !in cats }) }
    }

    fun hideChannel(key: String) = applyHidden(prefs.hiddenChannels + key, prefs.hiddenCatWords)
    fun showAllChannels() = applyHidden(emptySet(), emptySet())

    private fun applyHidden(keys: Set<String>, words: Set<String>) {
        prefs.hiddenChannels = keys
        prefs.hiddenCatWords = words
        scope.launch(Dispatchers.IO) {
            val l = shown(_state.value.allChannels)
            _state.update { it.copy(channels = l, liveStamp = System.currentTimeMillis()) }
        }
    }

    /** lista de canais a ocultar enviada pelo computador (uma chave por linha; "cat:" oculta categorias pelo nome) */
    private fun importHidden() {
        runCatching {
            val f = File(ctx.externalMediaDirs.firstOrNull() ?: return, "ocultos.txt")
            if (!f.exists()) return
            val stamp = f.lastModified() + f.length()
            if (stamp == db.meta("ocultos")) return
            val keys = f.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            prefs.hiddenChannels = prefs.hiddenChannels + keys.filter { !it.startsWith("cat:") }
            prefs.hiddenCatWords = prefs.hiddenCatWords + keys.filter { it.startsWith("cat:") }.map { norm(it.removePrefix("cat:")) }
            db.setMeta("ocultos", stamp)
        }
    }

    fun reloadChannels() = scope.launch(Dispatchers.IO) {
        val ch = db.channels(prefs.preferredQuality)
        _state.update { it.copy(channels = shown(ch), allChannels = ch, liveStamp = System.currentTimeMillis()) }
    }

    private suspend fun syncLive() {
        val a = api ?: return
        _state.update { it.copy(message = "Atualizando canais…") }
        val cats = a.categories("get_live_categories")
        if (cats.isNotEmpty()) db.saveCats("live", cats)
        val f = File(ctx.cacheDir, "live.json")
        try {
            a.downloadList("get_live_streams", null, f)
            if (sync.live(f, cats) > 0) db.setMeta("live", System.currentTimeMillis())
        } finally { f.delete() }
        val ch = db.channels(prefs.preferredQuality)
        _state.update { it.copy(channels = shown(ch), allChannels = ch, liveCats = cats, liveStamp = System.currentTimeMillis()) }
    }

    private suspend fun syncCats() {
        val a = api ?: return
        _state.update { it.copy(message = "Atualizando categorias…") }
        val m = a.categories("get_vod_categories")
        val s = a.categories("get_series_categories")
        if (m.isNotEmpty()) db.saveCats(Kind.MOVIE.prefix, m)
        if (s.isNotEmpty()) db.saveCats(Kind.SERIES.prefix, s)
        db.setMeta("cats", System.currentTimeMillis())
        val used = Kind.entries.associateWith { db.usedCats(it) }
        _state.update { it.copy(movieCats = visible(Kind.MOVIE, used), seriesCats = visible(Kind.SERIES, used)) }
    }

    private fun adultCats(k: Kind) = db.cats(k.prefix).filter { it.adult }.map { it.id }.toSet()
    private fun action(k: Kind) = if (k == Kind.MOVIE) "get_vod_streams" else "get_series"

    private suspend fun syncItems(k: Kind) {
        val a = api ?: return
        val what = if (k == Kind.MOVIE) "filmes" else "séries"
        _state.update { it.copy(message = "Baixando lista de $what…") }
        val f = File(ctx.cacheDir, "${k.prefix}.json")
        try {
            a.downloadList(action(k), null, f)
            val n = sync.items(k, f, adultCats(k), full = true) { d ->
                if (d % 3000 == 0) _state.update { it.copy(message = "Guardando $what: $d") }
            }
            if (n > 0) db.setMeta(k.prefix, System.currentTimeMillis())
        } finally { f.delete() }
        val used = mapOf(k to db.usedCats(k))
        _state.update {
            val cats = visible(k, used)
            if (k == Kind.MOVIE) it.copy(movieCats = cats, itemStamp = System.currentTimeMillis())
            else it.copy(seriesCats = cats, itemStamp = System.currentTimeMillis())
        }
    }

    // ---------- leitura para as telas ----------
    suspend fun category(k: Kind, cat: String, limit: Int, adult: Boolean): List<Card> = withContext(Dispatchers.IO) { db.byCategory(k, cat, limit, adult) }
    suspend fun recent(k: Kind): List<Card> = withContext(Dispatchers.IO) { db.recent(k, 400) }
    suspend fun bySids(k: Kind, sids: List<Int>): List<Card> = withContext(Dispatchers.IO) { db.bySids(k, sids) }
    suspend fun search(k: Kind, q: String): List<Card> = withContext(Dispatchers.IO) { db.search(k, q, 60) }
    suspend fun variants(c: Card): List<Variant> = withContext(Dispatchers.IO) { db.variants(c.kind, c.gkey) }

    /** Na primeira vez, antes de a lista completa terminar, baixa só a categoria pedida. */
    suspend fun fetchCategory(k: Kind, cat: String): Boolean = withContext(Dispatchers.IO) {
        if (db.meta(k.prefix) != 0L) return@withContext false
        val a = api ?: return@withContext false
        dlLock.withLock {
            val f = File(ctx.cacheDir, "cat-${k.prefix}.json")
            try {
                a.downloadList(action(k), cat, f)
                Sync(db) {}.items(k, f, adultCats(k), full = false) {} > 0
            } catch (e: CancellationException) { throw e } catch (_: Exception) { false } finally { f.delete() }
        }
    }

    private val infoCache = object : LinkedHashMap<String, Pair<Info?, List<Episode>>>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Pair<Info?, List<Episode>>>?) = size > 20
    }

    /** Descrição (e episódios, nas séries): buscada no servidor só quando o título é aberto. */
    suspend fun info(k: Kind, sid: Int): Pair<Info?, List<Episode>>? = withContext(Dispatchers.IO) {
        val key = "${k.prefix}:$sid"
        synchronized(infoCache) { infoCache[key] }?.let { return@withContext it }
        val a = api ?: return@withContext null
        val r = try {
            if (k == Kind.MOVIE) a.movieInfo(sid) to emptyList() else a.seriesInfo(sid)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { return@withContext null }
        synchronized(infoCache) { infoCache[key] = r }
        r
    }

    suspend fun epg(streamId: Int): List<EpgEntry> = withContext(Dispatchers.IO) {
        try { api?.shortEpg(streamId, 8) ?: emptyList() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }

    private suspend fun connect(): XtreamApi {
        val servers = listOf(prefs.activeServer, prefs.server1, prefs.server2).map { normalizeServer(it) }.filter { it.isNotBlank() }.distinct()
        var lastErr = "Nenhum servidor configurado"
        for (s in servers) {
            val a = XtreamApi(s, prefs.user, prefs.pass)
            val err = try { a.auth() } catch (e: CancellationException) { throw e } catch (_: Exception) { "Servidor $s não respondeu" }
            if (err == null) { prefs.activeServer = s; return a }
            lastErr = err
        }
        throw IllegalStateException(lastErr)
    }

    suspend fun testLogin(): String? = withContext(Dispatchers.IO) {
        try { connect(); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message }
    }

    /** outra conta: apaga a lista guardada da anterior */
    suspend fun reset() = withContext(Dispatchers.IO) {
        job?.cancel(); job?.join()
        db.clear()
        _state.update { RepoState() }
    }

    fun setAdultUnlocked(v: Boolean) = _state.update { it.copy(adultUnlocked = v) }

    private companion object { const val HOUR = 3600_000L }
}
