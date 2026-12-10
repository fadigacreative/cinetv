package com.fadiga.cinetv.data

import android.util.Base64
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeToSequence
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URLEncoder

fun normalizeServer(url: String): String {
    var s = url.trim().trimEnd('/')
    if (s.isBlank()) return s
    if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
    return s
}

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

class XtreamApi(server: String, val user: String, val pass: String) {
    val server = normalizeServer(server)
    private val base get() = "$server/player_api.php?username=${enc(user)}&password=${enc(pass)}"

    private suspend fun call(action: String?, extra: String = ""): kotlinx.serialization.json.JsonElement {
        val url = base + (action?.let { "&action=$it" } ?: "") + extra
        val body = Http.get(url)
        return AppJson.parseToJsonElement(body.ifBlank { "[]" })
    }

    /**
     * Listas grandes (milhares de itens): lidas item a item direto da rede.
     * Bem mais rápido e leve que montar o texto inteiro e depois a árvore JSON, sobretudo em TVs simples.
     */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private suspend fun <T : Any> streamList(action: String, map: (JsonObject) -> T?): List<T> {
        val fast = runCatching { streamListFast(action, map) }.getOrNull()
        if (!fast.isNullOrEmpty()) return fast
        // reserva: leitura antiga (resposta inteira), caso o servidor responda num formato inesperado
        return call(action).arr()?.mapNotNull { e -> e.obj()?.let(map) } ?: emptyList()
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private suspend fun <T : Any> streamListFast(action: String, map: (JsonObject) -> T?): List<T> =
        Http.stream(base + "&action=$action") { input ->
            val out = ArrayList<T>(4096)
            try {
                AppJson.decodeToSequence(input, kotlinx.serialization.json.JsonElement.serializer(), kotlinx.serialization.json.DecodeSequenceMode.ARRAY_WRAPPED)
                    .forEach { e -> (e as? JsonObject)?.let(map)?.let(out::add) }
            } catch (e: kotlinx.serialization.SerializationException) {
                // resposta que não é uma lista (ex.: {} vazio): trata como vazia
                if (out.isEmpty()) return@stream out
                throw e
            } catch (e: IllegalArgumentException) {
                if (out.isEmpty()) return@stream out
                throw e
            }
            out
        }

    /** Retorna mensagem de erro ou null se ok. */
    suspend fun auth(): String? {
        val o = call(null).obj() ?: return "Resposta inválida do servidor"
        val ui = o["user_info"].obj() ?: return "Servidor não reconheceu o login"
        if (ui.s("auth") == "0") return "Usuário ou senha incorretos"
        val status = ui.s("status")
        if (status != null && !status.equals("Active", true)) return "Conta: $status"
        return null
    }

    private suspend fun cats(action: String): List<Category> =
        call(action).arr()?.mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val id = o.s("category_id") ?: return@mapNotNull null
            Category(id, o.s("category_name") ?: "Sem nome")
        } ?: emptyList()

    suspend fun fetchAll(): CatalogCache = coroutineScope {
        val vc = async { cats("get_vod_categories") }
        val sc = async { cats("get_series_categories") }
        val lc = async { cats("get_live_categories") }
        val vod = async {
            streamList("get_vod_streams") { o ->
                VodRaw(
                    id = o.i("stream_id") ?: return@streamList null,
                    name = o.s("name") ?: return@streamList null,
                    icon = o.s("stream_icon"),
                    catId = o.s("category_id"),
                    ext = o.s("container_extension"),
                    added = o.l("added") ?: 0,
                    tmdbId = (o.i("tmdb") ?: o.i("tmdb_id"))?.takeIf { it > 0 },
                    rating = o.d("rating"),
                )
            }
        }
        val series = async {
            streamList("get_series") { o ->
                val date = o.s("releaseDate") ?: o.s("release_date") ?: o.s("year")
                SeriesRaw(
                    id = o.i("series_id") ?: return@streamList null,
                    name = o.s("name") ?: return@streamList null,
                    cover = o.s("cover"),
                    catId = o.s("category_id"),
                    added = o.l("last_modified") ?: 0,
                    tmdbId = (o.i("tmdb") ?: o.i("tmdb_id"))?.takeIf { it > 0 },
                    rating = o.d("rating"),
                    plot = o.s("plot"),
                    genre = o.s("genre"),
                    year = date?.take(4)?.toIntOrNull(),
                )
            }
        }
        val live = async {
            streamList("get_live_streams") { o ->
                LiveRaw(
                    id = o.i("stream_id") ?: return@streamList null,
                    name = o.s("name") ?: return@streamList null,
                    icon = o.s("stream_icon"),
                    catId = o.s("category_id"),
                    epgId = o.s("epg_channel_id"),
                    num = o.i("num") ?: 0,
                )
            }
        }
        CatalogCache(
            fetchedAt = System.currentTimeMillis(),
            vodCats = vc.await(), seriesCats = sc.await(), liveCats = lc.await(),
            vod = vod.await(), series = series.await(), live = live.await(),
        )
    }

    suspend fun seriesEpisodes(seriesId: Int): List<Episode> {
        val o = call("get_series_info", "&series_id=$seriesId").obj() ?: return emptyList()
        val eps = o["episodes"]
        val groups: List<Pair<Int?, JsonArray>> = when (eps) {
            is JsonObject -> eps.entries.mapNotNull { (k, v) -> v.arr()?.let { k.toIntOrNull() to it } }
            is JsonArray -> eps.mapNotNull { it.arr()?.let { a -> null to a } }
            else -> emptyList()
        }
        return groups.flatMap { (season, list) ->
            list.mapNotNull { e ->
                val ep = e.obj() ?: return@mapNotNull null
                val info = ep["info"].obj()
                Episode(
                    id = ep.s("id") ?: return@mapNotNull null,
                    season = ep.i("season") ?: season ?: 1,
                    num = ep.i("episode_num") ?: 0,
                    title = ep.s("title") ?: "Episódio",
                    ext = ep.s("container_extension"),
                    plot = info?.s("plot"),
                    image = info?.s("movie_image"),
                    durationSecs = info?.i("duration_secs"),
                )
            }
        }.sortedWith(compareBy({ it.season }, { it.num }))
    }

    suspend fun shortEpg(streamId: Int, limit: Int = 3): List<EpgEntry> {
        val o = call("get_short_epg", "&stream_id=$streamId&limit=$limit").obj() ?: return emptyList()
        return o["epg_listings"].arr()?.mapNotNull { e ->
            val x = e.obj() ?: return@mapNotNull null
            val t = x.s("title") ?: return@mapNotNull null
            val title = runCatching { String(Base64.decode(t, Base64.DEFAULT)) }.getOrDefault(t)
            val desc = x.s("description")?.let { d -> runCatching { String(Base64.decode(d, Base64.DEFAULT)) }.getOrDefault(d) }
            EpgEntry(title, (x.l("start_timestamp") ?: 0) * 1000, (x.l("stop_timestamp") ?: 0) * 1000, desc?.trim()?.takeIf { it.isNotBlank() })
        } ?: emptyList()
    }

    fun movieUrl(id: Int, ext: String?) = "$server/movie/$user/$pass/$id.${ext ?: "mp4"}"
    fun episodeUrl(id: String, ext: String?) = "$server/series/$user/$pass/$id.${ext ?: "mp4"}"
    fun liveUrl(id: Int, format: String) = "$server/live/$user/$pass/$id.$format"
}

class TmdbAuthException : Exception("Chave do TMDB inválida")

class TmdbApi(private val key: String) {
    private val bearer = key.startsWith("eyJ")

    private suspend fun get(path: String, params: String): JsonObject? {
        val url = "https://api.themoviedb.org/3$path?$params" + if (bearer) "" else "&api_key=$key"
        val headers = if (bearer) mapOf("Authorization" to "Bearer $key") else emptyMap()
        var attempt = 0
        while (true) {
            try {
                return AppJson.parseToJsonElement(Http.get(url, headers)).obj()
            } catch (e: HttpException) {
                when (e.code) {
                    401 -> throw TmdbAuthException()
                    404 -> return null
                    429 -> { if (attempt++ > 4) throw e; delay(1500L * attempt) }
                    else -> throw e
                }
            }
        }
    }

    suspend fun test() { get("/configuration", "") }

    /** Chave do trailer no YouTube (prefere dublado/legendado em português, depois inglês). */
    suspend fun trailer(kind: Kind, id: Int): String? {
        val path = (if (kind == Kind.MOVIE) "/movie/" else "/tv/") + id + "/videos"
        for (lang in listOf("pt-BR", "en-US")) {
            val list = get(path, "language=$lang")?.get("results").arr() ?: continue
            val vids = list.mapNotNull { it.obj() }.filter { it.s("site") == "YouTube" && it.s("key") != null }
            val pick = vids.firstOrNull { it.s("type") == "Trailer" && it.s("official") == "true" }
                ?: vids.firstOrNull { it.s("type") == "Trailer" } ?: vids.firstOrNull { it.s("type") == "Teaser" }
            if (pick != null) return pick.s("key")
        }
        return null
    }

    suspend fun find(kind: Kind, title: String, year: Int?): TmdbInfo {
        val type = if (kind == Kind.MOVIE) "movie" else "tv"
        val yearParam = if (kind == Kind.MOVIE) "year" else "first_air_date_year"
        val q = "query=${enc(title)}&language=pt-BR&include_adult=false"
        var results = get("/search/$type", q + (year?.let { "&$yearParam=$it" } ?: "")).let { it?.get("results").arr() }
        if ((results == null || results.isEmpty()) && year != null) results = get("/search/$type", q)?.get("results").arr()
        val list = results?.mapNotNull { it.obj() } ?: emptyList()
        if (list.isEmpty()) return TmdbInfo(id = 0, type = type, fetchedAt = System.currentTimeMillis())
        val n = norm(title)
        fun yearOf(o: JsonObject) = (o.s("release_date") ?: o.s("first_air_date"))?.take(4)?.toIntOrNull()
        fun titleMatch(o: JsonObject) = listOfNotNull(o.s("title"), o.s("name"), o.s("original_title"), o.s("original_name"))
            .any { norm(it) == n }
        val top = list.take(6)
        val best = top.firstOrNull { titleMatch(it) && (year == null || yearOf(it)?.let { y -> kotlin.math.abs(y - year) <= 1 } == true) }
            ?: top.firstOrNull { year != null && yearOf(it)?.let { y -> kotlin.math.abs(y - year) <= 1 } == true }
            ?: top.firstOrNull { titleMatch(it) }
            ?: top.first().takeIf { year == null }
            ?: return TmdbInfo(id = 0, type = type, fetchedAt = System.currentTimeMillis())
        val id = best.i("id") ?: return TmdbInfo(id = 0, type = type)
        return details(kind, id) ?: TmdbInfo(id = 0, type = type, fetchedAt = System.currentTimeMillis())
    }

    suspend fun details(kind: Kind, id: Int): TmdbInfo? {
        val type = if (kind == Kind.MOVIE) "movie" else "tv"
        val o = get("/$type/$id", "language=pt-BR&append_to_response=keywords,credits,external_ids") ?: return null
        val kwObj = o["keywords"].obj()
        val kws = (kwObj?.get("keywords").arr() ?: kwObj?.get("results").arr())
            ?.mapNotNull { it.obj()?.s("name") } ?: emptyList()
        val credits = o["credits"].obj()
        val cast = credits?.get("cast").arr()?.take(8)?.mapNotNull { it.obj()?.s("name") } ?: emptyList()
        val director = credits?.get("crew").arr()?.mapNotNull { it.obj() }
            ?.firstOrNull { it.s("job") == "Director" }?.s("name")
        val countries = (o["production_countries"].arr()?.mapNotNull { it.obj()?.s("iso_3166_1") } ?: emptyList()) +
            (o["origin_country"].arr()?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList())
        val date = o.s("release_date") ?: o.s("first_air_date")
        return TmdbInfo(
            id = id,
            type = type,
            title = o.s("title") ?: o.s("name") ?: "",
            originalTitle = o.s("original_title") ?: o.s("original_name") ?: "",
            overview = o.s("overview") ?: "",
            poster = o.s("poster_path"),
            backdrop = o.s("backdrop_path"),
            year = date?.take(4)?.toIntOrNull(),
            vote = o.d("vote_average") ?: 0.0,
            votes = o.i("vote_count") ?: 0,
            popularity = o.d("popularity") ?: 0.0,
            genreIds = o["genres"].arr()?.mapNotNull { it.obj()?.i("id") } ?: emptyList(),
            keywords = kws,
            runtime = o.i("runtime") ?: o["episode_run_time"].arr()?.firstOrNull()?.let { (it as? JsonPrimitive)?.content?.toIntOrNull() },
            lang = o.s("original_language"),
            countries = countries.distinct(),
            collection = o["belongs_to_collection"].obj()?.s("name"),
            cast = cast,
            director = director,
            imdbId = o.s("imdb_id") ?: o["external_ids"].obj()?.s("imdb_id"),
            fetchedAt = System.currentTimeMillis(),
        )
    }
}

class GeminiApi(private val key: String, private val model: String) {
    suspend fun json(prompt: String): JsonObject? {
        val body = buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { add(buildJsonObject { put("text", prompt) }) }
                })
            }
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                put("temperature", 0.4)
            }
        }.toString()
        val models = listOf(model, "gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash").filter { it.isNotBlank() }.distinct()
        var last: Exception? = null
        for (m in models) {
            try {
                val res = Http.postJson(
                    "https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent",
                    body, mapOf("x-goog-api-key" to key),
                )
                val text = AppJson.parseToJsonElement(res).obj()
                    ?.get("candidates").arr()?.firstOrNull().obj()
                    ?.get("content").obj()?.get("parts").arr()?.firstOrNull().obj()?.s("text") ?: return null
                val clean = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                return AppJson.parseToJsonElement(clean).obj()
            } catch (e: HttpException) {
                last = e
                if (e.code != 404 && e.code != 400) throw e
            }
        }
        throw last ?: IllegalStateException("Gemini indisponível")
    }
}

class OmdbApi(private val key: String) {
    /** null = erro temporário; OmdbInfo vazio = não encontrado */
    suspend fun byImdb(imdbId: String): OmdbInfo? {
        val body = try {
            Http.get("https://www.omdbapi.com/?i=${enc(imdbId)}&apikey=${enc(key)}")
        } catch (e: HttpException) {
            if (e.code == 401) throw OmdbLimitException()
            return null
        }
        val o = AppJson.parseToJsonElement(body).obj() ?: return null
        if (o.s("Response") == "False") {
            val err = o.s("Error") ?: ""
            if (err.contains("limit", true) || err.contains("key", true)) throw OmdbLimitException()
            return OmdbInfo(fetchedAt = System.currentTimeMillis())
        }
        fun num(v: String?) = v?.takeIf { it != "N/A" }
        val ratings = o["Ratings"].arr()?.mapNotNull { it.obj() } ?: emptyList()
        val rt = ratings.firstOrNull { it.s("Source") == "Rotten Tomatoes" }?.s("Value")?.removeSuffix("%")?.toIntOrNull()
        return OmdbInfo(
            imdb = num(o.s("imdbRating"))?.toDoubleOrNull(),
            imdbVotes = num(o.s("imdbVotes"))?.replace(",", "")?.toIntOrNull() ?: 0,
            rotten = rt,
            metacritic = num(o.s("Metascore"))?.toIntOrNull(),
            awards = num(o.s("Awards")),
            rated = num(o.s("Rated")),
            fetchedAt = System.currentTimeMillis(),
        )
    }
}

class OmdbLimitException : Exception("Limite diário do OMDb atingido ou chave inválida")
