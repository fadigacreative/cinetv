@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.fadiga.cinetv.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class RepoState(
    val loading: Boolean = false,
    val message: String = "",
    val error: String? = null,
    val movies: List<Title> = emptyList(),
    val series: List<Title> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val vodCats: List<Category> = emptyList(),
    val seriesCats: List<Category> = emptyList(),
    val liveCats: List<Category> = emptyList(),
    val adultLiveCats: Set<String> = emptySet(),
    val enrichDone: Int = 0,
    val enrichTotal: Int = 0,
    val adultUnlocked: Boolean = false,
    val aiPicks: List<Title> = emptyList(),
    val stamp: Long = 0,
) {
    val hasData get() = movies.isNotEmpty() || series.isNotEmpty() || channels.isNotEmpty()
}

data class AiResult(val explanation: String, val titles: List<Title>)

class Repository(
    private val ctx: Context,
    val prefs: Prefs,
    private val watch: WatchStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(RepoState())
    val state: StateFlow<RepoState> = _state.asStateFlow()

    var api: XtreamApi? = null
        private set

    private var raw: CatalogCache? = null
    private val tmdb = ConcurrentHashMap<String, TmdbInfo>()
    private var tmdbLoaded = false
    private var job: Job? = null
    private val rebuildLock = Mutex()
    private val catalogFile get() = File(ctx.filesDir, "catalog.json")
    private val tmdbFile get() = File(ctx.filesDir, "tmdb.json")
    private val tmdbSerializer = MapSerializer(String.serializer(), TmdbInfo.serializer())
    private val omdb = ConcurrentHashMap<String, OmdbInfo>()
    private val omdbFile get() = File(ctx.filesDir, "omdb.json")
    private val omdbSerializer = MapSerializer(String.serializer(), OmdbInfo.serializer())
    /** imdbId -> "nota|votos" do dataset oficial do IMDb */
    private val imdbRatings = ConcurrentHashMap<String, Pair<Double, Int>>()
    private val imdbFile get() = File(ctx.filesDir, "imdb_ratings.tsv")

    /** usado para não bloquear o conteúdo adulto quando só abrimos o player */
    val playerOpen = AtomicBoolean(false)

    fun start(force: Boolean = false) {
        if (job?.isActive == true && !force) return
        job?.cancel()
        job = scope.launch(Dispatchers.Default) {
            try {
                _state.update { it.copy(loading = !it.hasData, error = null, message = "Carregando…") }
                // a lista salva aparece primeiro; as informações do TMDB entram logo depois
                val t0 = System.currentTimeMillis()
                val times = StringBuilder()
                fun mark(label: String, from: Long) { times.append("$label ${(System.currentTimeMillis() - from) / 100 / 10.0}s  ") }
                if (raw == null) {
                    _state.update { it.copy(message = "Lendo a lista salva…") }
                    raw = readCatalogCache()
                    mark("leitura", t0)
                }
                if (raw != null && !_state.value.hasData) { val t = System.currentTimeMillis(); rebuild(); mark("montagem", t) }
                if (!tmdbLoaded) { loadTmdbCache(); if (raw != null) rebuild() }
                if (!_state.value.hasData) _state.update { it.copy(message = "Conectando ao servidor…") }
                val a = try {
                    connect()
                } catch (e: Exception) {
                    if (raw == null) throw e
                    _state.update { it.copy(error = "Sem conexão com o servidor: ${e.message}") }
                    XtreamApi(prefs.activeServer.ifBlank { prefs.server1 }, prefs.user, prefs.pass)
                }
                api = a
                val stale = raw == null || force ||
                    System.currentTimeMillis() - (raw?.fetchedAt ?: 0) > 6 * 3600_000L
                if (stale && _state.value.error == null) {
                    _state.update { it.copy(message = if (it.hasData) "Atualizando a lista…" else "Baixando a lista do servidor…") }
                    val t = System.currentTimeMillis()
                    raw = a.fetchAll()
                    mark("download", t)
                    val t2 = System.currentTimeMillis()
                    rebuild()
                    mark("organização", t2)
                    writeCatalogCache(raw!!)
                }
                runCatching { File(ctx.filesDir, "load_times.txt").writeText(times.toString()) }
                _state.update { it.copy(loading = false, message = "") }
                enrich()
                loadImdbDataset()
                enrichOmdb()
                loadAiPicks()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, message = "", error = e.message ?: e.toString()) }
            }
        }
    }

    /** Modo demonstração: catálogo de exemplo, sem servidor. */
    /** modo demonstração (prints automáticos) */
    var demo = false
        private set
    private val episodeCache = ConcurrentHashMap<Int, List<Episode>>()

    /** Episódios de uma série (com cache enquanto o app está aberto). */
    suspend fun episodes(seriesId: Int): List<Episode> = withContext(Dispatchers.IO) {
        episodeCache[seriesId]?.let { return@withContext it }
        val list = if (demo) DemoData.episodes(seriesId)
        else try { api?.seriesEpisodes(seriesId) ?: emptyList() } catch (_: Exception) { return@withContext emptyList() }
        if (list.isNotEmpty()) episodeCache[seriesId] = list
        list
    }

    /** Programação de um canal (EPG curto do servidor). */
    suspend fun epg(streamId: Int): List<EpgEntry> = withContext(Dispatchers.IO) {
        if (demo) DemoData.epg(streamId)
        else try { api?.shortEpg(streamId, 8) ?: emptyList() } catch (_: Exception) { emptyList() }
    }

    fun startDemo() {
        demo = true
        job?.cancel()
        job = scope.launch(Dispatchers.Default) {
            val (cat, infos) = DemoData.catalog()
            val useReal = prefs.tmdbKey.isNotBlank()
            if (!tmdbLoaded) loadTmdbCache()
            raw = if (useReal) cat.copy(
                vod = cat.vod.map { it.copy(tmdbId = null) },
                series = cat.series.map { it.copy(tmdbId = null) },
            ) else cat
            if (!useReal) { tmdb.putAll(infos); omdb.putAll(DemoData.omdb()) }
            if (watch.data.value.progress.isEmpty()) {
                val inter = cat.vod.first { it.name.startsWith("Interestelar") }
                watch.saveProgress(Progress("movie:${inter.id}", "movie", inter.id, "${inter.id}", "mp4", "Interestelar", 52 * 60_000L, 169 * 60_000L, System.currentTimeMillis()))
                val dark = cat.series.first { it.name == "Dark" }
                watch.saveProgress(Progress("ep:demo-dark", "series", dark.id, "demo-dark", "mp4", "Dark · T1E3 Passado e Presente", 21 * 60_000L, 50 * 60_000L, System.currentTimeMillis() - 1000))
            }
            rebuild()
            fun picks() = _state.value.movies.filter {
                it.name in setOf("Contato", "Ex Machina", "Distrito 9", "A Chegada", "Gravidade", "No Limite do Amanhã", "Matrix")
            }
            _state.update { it.copy(loading = false, message = "", aiPicks = picks()) }
            if (useReal) {
                enrich()
                loadImdbDataset()
                _state.update { it.copy(aiPicks = picks()) }
            }
        }
    }

    private suspend fun connect(): XtreamApi {
        val servers = listOf(prefs.activeServer, prefs.server1, prefs.server2)
            .map { normalizeServer(it) }.filter { it.isNotBlank() }.distinct()
        var lastErr = "Nenhum servidor configurado"
        for (s in servers) {
            val a = XtreamApi(s, prefs.user, prefs.pass)
            val err = try { a.auth() } catch (e: Exception) { "Servidor $s não respondeu" }
            if (err == null) {
                prefs.activeServer = s
                return a
            }
            lastErr = err
        }
        throw IllegalStateException(lastErr)
    }

    /** testa login sem mexer no estado */
    suspend fun testLogin(): String? = withContext(Dispatchers.IO) {
        try { connect(); null } catch (e: Exception) { e.message }
    }

    fun setAdultUnlocked(v: Boolean) = _state.update { it.copy(adultUnlocked = v) }

    // ---------- caches ----------
    private fun readCatalogCache(): CatalogCache? = runCatching {
        if (!catalogFile.exists()) null
        else catalogFile.inputStream().buffered(1 shl 16).use { AppJson.decodeFromStream(CatalogCache.serializer(), it) }
    }.getOrNull()

    private fun writeCatalogCache(c: CatalogCache) = runCatching {
        val tmp = File(catalogFile.path + ".tmp")
        tmp.outputStream().buffered(1 shl 16).use { AppJson.encodeToStream(CatalogCache.serializer(), c, it) }
        tmp.renameTo(catalogFile)
    }

    private fun loadTmdbCache() {
        runCatching {
            if (tmdbFile.exists()) tmdbFile.inputStream().buffered(1 shl 16).use { tmdb.putAll(AppJson.decodeFromStream(tmdbSerializer, it)) }
        }
        runCatching {
            if (omdbFile.exists()) omdbFile.inputStream().buffered(1 shl 16).use { omdb.putAll(AppJson.decodeFromStream(omdbSerializer, it)) }
        }
        tmdbLoaded = true
    }

    private val saveLock = Any()
    private fun saveTmdbCache() = synchronized(saveLock) {
        runCatching {
            val tmp = File(tmdbFile.path + ".tmp")
            tmp.outputStream().buffered(1 shl 16).use { AppJson.encodeToStream(tmdbSerializer, HashMap(tmdb), it) }
            tmp.renameTo(tmdbFile)
        }
    }

    private fun saveOmdbCache() = synchronized(saveLock) {
        runCatching {
            val tmp = File(omdbFile.path + ".tmp")
            tmp.outputStream().buffered(1 shl 16).use { AppJson.encodeToStream(omdbSerializer, HashMap(omdb), it) }
            tmp.renameTo(omdbFile)
        }
    }

    /** Grava o que já foi organizado (chamado quando o app sai da tela). */
    fun persist() {
        if (demo || !tmdbLoaded) return
        scope.launch(Dispatchers.IO) { saveTmdbCache(); saveOmdbCache() }
    }

    fun clearTmdbCache() {
        tmdb.clear()
        tmdbFile.delete()
        start(force = false)
    }

    // ---------- montagem do catálogo ----------
    private data class RawItem(
        val id: Int, val name: String, val icon: String?, val catId: String?, val ext: String?,
        val added: Long, val tmdbId: Int?, val rating: Double?, val plot: String?, val genre: String?, val year: Int?,
    )

    private fun cacheKey(kind: Kind, tmdbId: Int?, norm: String, year: Int?): String {
        val k = if (kind == Kind.MOVIE) "m" else "s"
        return if (tmdbId != null && tmdbId > 0) "${k}id:$tmdbId" else "${k}n:$norm|${year ?: ""}"
    }

    private suspend fun rebuild() = rebuildLock.withLock {
        withContext(Dispatchers.Default) {
            val r = raw ?: return@withContext
            val vodCatName = r.vodCats.associate { it.id to it.name }
            val serCatName = r.seriesCats.associate { it.id to it.name }
            val movies = buildTitles(Kind.MOVIE, r.vod.map {
                RawItem(it.id, it.name, it.icon, it.catId, it.ext, it.added, it.tmdbId, it.rating, null, null, null)
            }, vodCatName)
            val series = buildTitles(Kind.SERIES, r.series.map {
                RawItem(it.id, it.name, it.cover, it.catId, null, it.added, it.tmdbId, it.rating, it.plot, it.genre, it.year)
            }, serCatName)
            CatalogLogic.launchCatIds = (r.vodCats + r.seriesCats).filter { CatalogLogic.isLaunchCategory(it.name) }.map { it.id }.toSet()
            val adultLive = r.liveCats.filter { Adult.isAdult(it.name) }.map { it.id }.toSet()
            val channels = buildChannels(r.live, adultLive)
            _state.update {
                it.copy(
                    movies = movies, series = series, channels = channels,
                    vodCats = r.vodCats, seriesCats = r.seriesCats, liveCats = r.liveCats,
                    adultLiveCats = adultLive, stamp = System.currentTimeMillis(),
                )
            }
        }
    }

    /**
     * Rótulo de cada versão: qualidade e áudio vêm do nome; se faltar, da categoria do provedor
     * (ex.: "Filmes Legendados", "4K"). Se ainda ficarem iguais, usa a categoria e o formato do arquivo.
     */
    private fun buildVariants(list: List<Triple<RawItem, TitleParser.Parsed, String?>>): List<Variant> {
        data class V(val item: RawItem, val quality: String?, val audio: String?, val cat: String?)
        val vs = list.map { (item, p, cat) ->
            val cp = cat?.let { TitleParser.parse(it) }
            V(item, p.quality ?: cp?.quality, p.audio ?: cp?.audio, cat?.let { cleanCat(it) })
        }
        fun base(v: V) = listOfNotNull(
            v.quality,
            when (v.audio) { "DUB" -> "Dublado"; "LEG" -> "Legendado"; else -> null },
        ).joinToString(" · ")
        val labels = vs.map { base(it) }.toMutableList()
        // completa rótulos vazios ou repetidos
        for (round in 0..1) {
            val dup = labels.groupingBy { it }.eachCount()
            vs.forEachIndexed { i, v ->
                if (labels[i].isBlank() || (dup[labels[i]] ?: 0) > 1) {
                    val extra = if (round == 0) v.cat else v.item.ext?.uppercase()
                    if (!extra.isNullOrBlank() && !labels[i].contains(extra, true))
                        labels[i] = listOf(labels[i], extra).filter { it.isNotBlank() }.joinToString(" · ")
                }
            }
        }
        val dup = labels.groupingBy { it }.eachCount()
        val seen = HashMap<String, Int>()
        return vs.mapIndexed { i, v ->
            var label = labels[i].ifBlank { "Opção" }
            if ((dup[labels[i]] ?: 0) > 1 || labels[i].isBlank()) {
                val n = (seen[label] ?: 0) + 1; seen[label] = n
                label = "$label ${n}"
            }
            Variant(
                streamId = v.item.id, ext = v.item.ext, quality = v.quality, audio = v.audio,
                label = label, catId = v.item.catId,
            )
        }.sortedBy { Title.qualityRank(it.quality) }
    }

    private fun cleanCat(name: String): String =
        name.replace(Regex("""^\s*(FILMES|FILME|SÉRIES|SERIES|VOD)\s*[|:\-–]*\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[|]+"""), " ").replace(Regex("""\s+"""), " ").trim()
            .lowercase().replaceFirstChar { it.uppercase() }
            .ifBlank { name.trim() }

    private fun buildTitles(kind: Kind, items: List<RawItem>, catName: Map<String, String>): List<Title> {
        val adultCats = catName.filterValues { Adult.isAdult(it) }.keys
        data class P(val item: RawItem, val p: TitleParser.Parsed, val adult: Boolean, val info: TmdbInfo?)
        val groups = LinkedHashMap<String, MutableList<P>>()
        for (it in items) {
            val p = TitleParser.parse(it.name)
            val adult = it.catId in adultCats || Adult.isAdult(it.name)
            val year = p.year ?: it.year
            val info = if (adult) null else tmdb[cacheKey(kind, it.tmdbId, p.norm, year)]?.takeIf { i -> i.id > 0 }
            val gk = when {
                adult -> "a:${it.id}"
                info != null -> "t:${info.id}"
                else -> "n:${p.norm}|${year ?: ""}"
            }
            groups.getOrPut(gk) { mutableListOf() }.add(P(it, p, adult, info))
        }
        return groups.map { (gk, list) ->
            val first = list.maxBy { it.item.added }
            val info = list.firstNotNullOfOrNull { it.info }
            val variants = buildVariants(list.map { Triple(it.item, it.p, catName[it.item.catId]) })
            val catIds = list.mapNotNull { it.item.catId }.toSet()
            val catNames = catIds.mapNotNull { catName[it] }
            val genres = Genres.forTitle(kind, info, catNames, list.firstNotNullOfOrNull { it.item.genre })
            val themes = Themes.forTitle(kind, info, catNames, genres)
            Title(
                key = (if (kind == Kind.MOVIE) "m:" else "s:") + gk,
                kind = kind,
                name = first.p.title,
                year = list.firstNotNullOfOrNull { it.p.year ?: it.item.year },
                info = info,
                variants = variants,
                catIds = catIds,
                added = list.maxOf { it.item.added },
                adult = list.any { it.adult },
                fallbackPoster = list.firstNotNullOfOrNull { it.item.icon?.takeIf { s -> s.startsWith("http") } },
                providerRating = list.mapNotNull { it.item.rating }.maxOrNull(),
                plot = list.firstNotNullOfOrNull { it.item.plot },
                genres = genres,
                themes = themes,
                omdb = info?.imdbId?.let { id ->
                    omdb[id]?.takeIf { it.fetchedAt > 0 && it.imdb != null }
                        ?: imdbRatings[id]?.let { (r, v) -> OmdbInfo(imdb = r, imdbVotes = v, rotten = omdb[id]?.rotten, metacritic = omdb[id]?.metacritic, awards = omdb[id]?.awards, fetchedAt = 1) }
                },
            )
        }
    }

    private fun buildChannels(live: List<LiveRaw>, adultCats: Set<String>): List<Channel> {
        val groups = LinkedHashMap<String, MutableList<Pair<LiveRaw, ChannelParser.Parsed>>>()
        for (c in live) {
            val p = ChannelParser.parse(c.name)
            val adult = c.catId in adultCats || Adult.isAdult(c.name)
            val gk = (if (adult) "a:" else "") + p.key
            groups.getOrPut(gk) { mutableListOf() }.add(c to p)
        }
        return groups.map { (gk, list) ->
            val (c0, p0) = list.first()
            Channel(
                key = gk,
                name = p0.base,
                icon = list.firstNotNullOfOrNull { it.first.icon?.takeIf { s -> s.startsWith("http") } },
                catIds = list.mapNotNull { it.first.catId }.toSet(),
                variants = list.mapIndexed { i, (c, p) ->
                    LiveVariant(c.id, p.quality, p.quality ?: "Opção ${i + 1}", c.epgId)
                }.sortedBy { LiveGroups.rank(it.quality) },
                adult = gk.startsWith("a:"),
                region = Region.detect(c0.name),
                num = list.minOf { it.first.num },
            )
        }.sortedWith(compareBy({ if (it.num > 0) it.num else Int.MAX_VALUE }, { it.name }))
    }

    // ---------- TMDB ----------
    private suspend fun enrich() = coroutineScope {
        val key = prefs.tmdbKey.trim()
        if (key.isBlank()) return@coroutineScope
        val r = raw ?: return@coroutineScope
        val tm = TmdbApi(key)
        data class Req(val ck: String, val kind: Kind, val title: String, val year: Int?, val tmdbId: Int?)
        val reqs = LinkedHashMap<String, Req>()
        val vodAdult = r.vodCats.filter { Adult.isAdult(it.name) }.map { it.id }.toSet()
        val serAdult = r.seriesCats.filter { Adult.isAdult(it.name) }.map { it.id }.toSet()
        fun add(kind: Kind, name: String, catId: String?, tmdbId: Int?, year0: Int?, adultCats: Set<String>) {
            if (catId in adultCats || Adult.isAdult(name)) return
            val p = TitleParser.parse(name)
            val year = p.year ?: year0
            val ck = cacheKey(kind, tmdbId, p.norm, year)
            val cached = tmdb[ck]
            val retryMiss = cached != null && cached.id == 0 &&
                System.currentTimeMillis() - cached.fetchedAt > 14 * 86400_000L
            if ((cached == null || retryMiss) && ck !in reqs) reqs[ck] = Req(ck, kind, p.title, year, tmdbId)
        }
        r.vod.sortedByDescending { it.added }.forEach { add(Kind.MOVIE, it.name, it.catId, it.tmdbId, null, vodAdult) }
        r.series.sortedByDescending { it.added }.forEach { add(Kind.SERIES, it.name, it.catId, it.tmdbId, it.year, serAdult) }
        if (reqs.isEmpty()) return@coroutineScope

        val total = reqs.size
        val done = AtomicInteger(0)
        val authFailed = AtomicBoolean(false)
        var lastRebuild = System.currentTimeMillis()
        _state.update { it.copy(enrichDone = 0, enrichTotal = total) }
        val sem = Semaphore(8)
        reqs.values.map { q ->
            launch(Dispatchers.IO) {
                if (authFailed.get()) return@launch
                sem.withPermit {
                    if (authFailed.get()) return@withPermit
                    try {
                        val info = if (q.tmdbId != null) {
                            tm.details(q.kind, q.tmdbId) ?: tm.find(q.kind, q.title, q.year)
                        } else tm.find(q.kind, q.title, q.year)
                        tmdb[q.ck] = info
                    } catch (e: TmdbAuthException) {
                        authFailed.set(true)
                        _state.update { it.copy(error = "Chave do TMDB inválida — confira em Ajustes") }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // erro de rede: tenta de novo na próxima abertura
                    }
                }
                val d = done.incrementAndGet()
                if (d % 20 == 0 || d == total) _state.update { it.copy(enrichDone = d) }
                if (d % 100 == 0) saveTmdbCache()
                val now = System.currentTimeMillis()
                if (now - lastRebuild > 8000) {
                    lastRebuild = now
                    rebuild()
                }
            }
        }.joinAll()
        saveTmdbCache()
        rebuild()
        _state.update { it.copy(enrichDone = 0, enrichTotal = 0) }
    }

    private val trailers = ConcurrentHashMap<String, String>()

    /** Trailer do título no YouTube (consulta o TMDB só quando pedido). */
    suspend fun trailer(t: Title): String? = withContext(Dispatchers.IO) {
        trailers[t.key]?.let { return@withContext it.ifBlank { null } }
        val key = prefs.tmdbKey.trim().takeIf { it.isNotBlank() } ?: return@withContext null
        val id = t.info?.id?.takeIf { it > 0 } ?: return@withContext null
        val k = runCatching { TmdbApi(key).trailer(t.kind, id) }.getOrNull()
        trailers[t.key] = k ?: ""
        k
    }

    /** Busca TMDB na hora para um título ainda sem informações (tela de detalhes). */
    suspend fun ensureInfo(t: Title): Title? = withContext(Dispatchers.IO) {
        if (t.info != null || t.adult) return@withContext null
        val key = prefs.tmdbKey.trim().takeIf { it.isNotBlank() } ?: return@withContext null
        val r = raw ?: return@withContext null
        val ids = t.variants.map { it.streamId }.toSet()
        val raws: List<Triple<String, Int?, Int?>> = if (t.kind == Kind.MOVIE)
            r.vod.filter { it.id in ids }.map { Triple(it.name, it.tmdbId, null) }
        else r.series.filter { it.id in ids }.map { Triple(it.name, it.tmdbId, it.year) }
        if (raws.isEmpty()) return@withContext null
        val tm = TmdbApi(key)
        val first = raws.first()
        val p0 = TitleParser.parse(first.first)
        val info = try {
            (first.second?.let { tm.details(t.kind, it) }) ?: tm.find(t.kind, p0.title, p0.year ?: first.third)
        } catch (_: Exception) { return@withContext null }
        if (info.id == 0) return@withContext null
        raws.forEach { (name, tid, y) ->
            val p = TitleParser.parse(name)
            tmdb[cacheKey(t.kind, tid, p.norm, p.year ?: y)] = info
        }
        saveTmdbCache()
        rebuild()
        val st = _state.value
        (if (t.kind == Kind.MOVIE) st.movies else st.series).firstOrNull { x -> x.variants.any { it.streamId in ids } }
    }

    // ---------- Dataset oficial do IMDb (notas de todos os títulos) ----------
    private suspend fun loadImdbDataset() = withContext(Dispatchers.IO) {
        if (imdbRatings.isEmpty() && imdbFile.exists()) readImdbFile()
        val wanted = (_state.value.movies + _state.value.series)
            .mapNotNullTo(HashSet()) { it.info?.imdbId }
        if (wanted.isEmpty()) return@withContext
        val age = System.currentTimeMillis() - imdbFile.lastModified()
        val missing = wanted.count { !imdbRatings.containsKey(it) }
        val fresh = age < 7 * 86400_000L && !(age > 86400_000L && missing > 300)
        if (imdbFile.exists() && fresh) {
            if (imdbRatings.isNotEmpty()) rebuild()
            return@withContext
        }
        try {
            _state.update { it.copy(message = "Baixando notas do IMDb…") }
            val req = okhttp3.Request.Builder().url("https://datasets.imdbws.com/title.ratings.tsv.gz").build()
            Http.client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use
                val tmp = File(imdbFile.path + ".tmp")
                tmp.bufferedWriter().use { out ->
                    java.util.zip.GZIPInputStream(r.body!!.byteStream()).bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            val tab = line.indexOf('\t')
                            if (tab > 0 && line.substring(0, tab) in wanted) {
                                out.write(line); out.write("\n")
                            }
                        }
                    }
                }
                tmp.renameTo(imdbFile)
            }
            readImdbFile()
            rebuild()
        } catch (_: Exception) {
        } finally {
            _state.update { it.copy(message = "") }
        }
    }

    private fun readImdbFile() {
        runCatching {
            imdbFile.forEachLine { line ->
                val p = line.split('\t')
                if (p.size >= 3) {
                    val r = p[1].toDoubleOrNull(); val v = p[2].toIntOrNull()
                    if (r != null && v != null) imdbRatings[p[0]] = r to v
                }
            }
        }
    }

    // ---------- OMDb (IMDb / Rotten Tomatoes) ----------
    private fun omdbApi() = prefs.omdbKey.trim().takeIf { it.isNotBlank() }?.let { OmdbApi(it) }

    /** Busca sob demanda (tela de detalhes). */
    suspend fun omdbFor(t: Title): OmdbInfo? = withContext(Dispatchers.IO) {
        val id = t.info?.imdbId ?: return@withContext null
        omdb[id]?.let { return@withContext it }
        val api = omdbApi() ?: return@withContext null
        val r = try { api.byImdb(id) } catch (_: Exception) { null } ?: return@withContext null
        omdb[id] = r
        saveOmdbCache()
        r
    }

    /** Em segundo plano, até ~800 consultas por dia (o plano grátis permite 1000). */
    private suspend fun enrichOmdb() {
        val api = omdbApi() ?: return
        val st = _state.value
        val today = (System.currentTimeMillis() / 86_400_000L)
        val sp = ctx.getSharedPreferences("cinetv", Context.MODE_PRIVATE)
        var used = if (sp.getLong("omdbDay", 0) == today) sp.getInt("omdbUsed", 0) else 0
        val pending = (st.movies + st.series).asSequence()
            .filter { !it.adult && it.info?.imdbId != null && !omdb.containsKey(it.info!!.imdbId!!) && !imdbRatings.containsKey(it.info!!.imdbId!!) }
            .sortedByDescending { it.relevance }
            .map { it.info!!.imdbId!! }.distinct().toList()
        if (pending.isEmpty()) return
        var n = 0
        for (id in pending) {
            if (used >= 300) break
            val r = try { api.byImdb(id) } catch (_: OmdbLimitException) { break } catch (_: Exception) { null }
            used++
            if (r != null) omdb[id] = r
            if (++n % 50 == 0) { saveOmdbCache(); rebuild() }
        }
        sp.edit().putLong("omdbDay", today).putInt("omdbUsed", used).apply()
        saveOmdbCache()
        rebuild()
    }

    // ---------- IA (Gemini) ----------
    private fun gemini(): GeminiApi? =
        prefs.geminiKey.trim().takeIf { it.isNotBlank() }?.let { GeminiApi(it, prefs.geminiModel) }

    val aiAvailable: Boolean get() = prefs.geminiKey.isNotBlank()

    private fun titleIndex(titles: List<Title>): Map<String, List<Title>> {
        val idx = HashMap<String, MutableList<Title>>()
        titles.filter { !it.adult }.forEach { t ->
            listOfNotNull(t.displayName, t.name, t.info?.originalTitle).map { norm(it) }.distinct()
                .forEach { idx.getOrPut(it) { mutableListOf() }.add(t) }
        }
        return idx
    }

    private fun matchSuggestions(arr: List<JsonObject>, idx: Map<String, List<Title>>): List<Title> =
        arr.mapNotNull { o ->
            val year = o.i("ano")
            val cands = listOfNotNull(o.s("tituloBr"), o.s("titulo"))
                .flatMap { idx[norm(it)] ?: emptyList() }.distinct()
            cands.minByOrNull { t -> year?.let { y -> kotlin.math.abs((t.displayYear ?: y) - y) } ?: 0 }
        }.distinct()

    private val aiCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, AiResult>>()

    suspend fun aiSearch(query: String): AiResult = withContext(Dispatchers.Default) {
        val ck = norm(query)
        val now = System.currentTimeMillis()
        aiCache[ck]?.takeIf { now - it.first < 6 * 3_600_000L }?.let { (_, r) ->
            // devolve os títulos atualizados (capas/notas podem ter chegado depois)
            val st = _state.value
            val byKey = (st.movies + st.series).associateBy { it.key }
            return@withContext r.copy(titles = r.titles.mapNotNull { byKey[it.key] })
        }
        aiSearchRemote(query).also {
            if (aiCache.size > 40) aiCache.clear()
            aiCache[ck] = now to it
        }
    }

    private suspend fun aiSearchRemote(query: String): AiResult = withContext(Dispatchers.Default) {
        val g = gemini() ?: throw IllegalStateException("Configure a chave do Gemini em Ajustes")
        val st = _state.value
        val all = st.movies + st.series
        val genres = all.flatMap { it.genres }.distinct().sorted()
        val themes = Themes.all.map { it.name } + listOf("Sagas e franquias", "Nacionais", "Doramas", "Anime", "Novelas turcas")
        val prompt = """
            Você é o assistente de um app de filmes e séries de um usuário brasileiro.
            Pedido do usuário: "$query"
            Responda SOMENTE com um JSON neste formato:
            {"explicacao": "frase curta em português explicando a seleção",
             "tipo": "filme" | "serie" | "ambos",
             "generos": [apenas nomes desta lista: ${genres.joinToString(", ")}],
             "temas": [apenas nomes desta lista: ${themes.joinToString(", ")}],
             "anoMin": número ou null, "anoMax": número ou null, "notaMin": número ou null,
             "titulos": [{"titulo": "título original", "tituloBr": "título no Brasil", "ano": número}]}
            Em "titulos" liste até 40 filmes/séries reais que atendem bem ao pedido, os melhores primeiro.
        """.trimIndent()
        val o = g.json(prompt) ?: throw IllegalStateException("A IA não respondeu")
        val tipo = o.s("tipo") ?: "ambos"
        val pool = when (tipo) {
            "filme" -> st.movies
            "serie" -> st.series
            else -> all
        }.filter { !it.adult }
        val sugg = o["titulos"].arr()?.mapNotNull { it.obj() } ?: emptyList()
        val matched = matchSuggestions(sugg, titleIndex(pool))
        val gs = o["generos"].arr()?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet() ?: emptySet()
        val ts = o["temas"].arr()?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet() ?: emptySet()
        val anoMin = o.i("anoMin")
        val anoMax = o.i("anoMax")
        val notaMin = o.d("notaMin") ?: 0.0
        val filtered = if (gs.isEmpty() && ts.isEmpty() && anoMin == null && anoMax == null) emptyList() else pool.filter { t ->
            (gs.isEmpty() || t.genres.any { it in gs }) &&
                (ts.isEmpty() || t.themes.any { it in ts }) &&
                (anoMin == null || (t.displayYear ?: 0) >= anoMin) &&
                (anoMax == null || (t.displayYear ?: 9999) <= anoMax) &&
                t.passesMinRating(notaMin)
        }.sortedByDescending { it.relevance }.take(80)
        AiResult(o.s("explicacao") ?: "", (matched + filtered).distinct())
    }

    private suspend fun loadAiPicks() {
        val g = gemini() ?: return
        val st = _state.value
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val hist = watch.data.value.history.take(10)
        if (hist.isEmpty()) return
        val byStream = HashMap<String, Title>()
        st.movies.forEach { t -> t.variants.forEach { byStream["movie:${it.streamId}"] = t } }
        st.series.forEach { t -> t.variants.forEach { byStream["series:${it.streamId}"] = t } }
        val watched = hist.mapNotNull { byStream[it] }.distinct()
        if (watched.isEmpty()) return
        val cached = prefs.aiPicks
        val sugg: List<JsonObject> = try {
            if (cached.startsWith("$today|")) {
                AppJson.parseToJsonElement(cached.substringAfter('|')).arr()?.mapNotNull { it.obj() } ?: emptyList()
            } else {
                val prompt = """
                    O usuário assistiu recentemente: ${watched.joinToString("; ") { "${it.displayName} (${it.displayYear ?: ""})" }}.
                    Sugira 40 filmes e séries bem avaliados que ele provavelmente vai gostar (não repita os assistidos).
                    Responda SOMENTE JSON: {"titulos": [{"titulo": "título original", "tituloBr": "título no Brasil", "ano": número}]}
                """.trimIndent()
                val arr = g.json(prompt)?.get("titulos").arr() ?: return
                prefs.aiPicks = "$today|$arr"
                arr.mapNotNull { it.obj() }
            }
        } catch (_: Exception) {
            return
        }
        val picks = matchSuggestions(sugg, titleIndex(st.movies + st.series)).filter { it !in watched }
        _state.update { it.copy(aiPicks = picks) }
    }
}
