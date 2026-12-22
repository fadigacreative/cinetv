package com.fadiga.cinetv.data

import android.util.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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

    /** Baixa uma lista grande para um arquivo temporário (lida depois, aos poucos). */
    suspend fun downloadList(action: String, catId: String?, to: java.io.File) =
        Http.download(base + "&action=$action" + (catId?.let { "&category_id=${enc(it)}" } ?: ""), to)

    /** Retorna mensagem de erro ou null se ok. */
    suspend fun auth(): String? {
        val o = call(null).obj() ?: return "Resposta inválida do servidor"
        val ui = o["user_info"].obj() ?: return "Servidor não reconheceu o login"
        if (ui.s("auth") == "0") return "Usuário ou senha incorretos"
        val status = ui.s("status")
        if (status != null && !status.equals("Active", true)) return "Conta: $status"
        return null
    }

    suspend fun categories(action: String): List<Category> =
        call(action).arr()?.mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val id = o.s("category_id") ?: return@mapNotNull null
            val name = o.s("category_name") ?: "Sem nome"
            Category(id, name.trim(), Adult.isAdult(name))
        } ?: emptyList()

    private fun info(i: JsonObject?): Info? = i?.let {
        val secs = it.i("duration_secs") ?: 0
        Info(
            plot = it.s("plot") ?: it.s("description"),
            genre = it.s("genre"),
            minutes = (if (secs > 0) secs / 60 else it.i("episode_run_time"))?.takeIf { m -> m > 0 },
            year = (it.s("releasedate") ?: it.s("releaseDate") ?: it.s("release_date"))?.take(4)?.takeIf { y -> y.toIntOrNull() != null },
            cover = it.s("movie_image") ?: it.s("cover_big") ?: it.s("cover"),
        )
    }

    suspend fun movieInfo(id: Int): Info? = info(call("get_vod_info", "&vod_id=$id").obj()?.get("info").obj())

    suspend fun seriesInfo(seriesId: Int): Pair<Info?, List<Episode>> {
        val o = call("get_series_info", "&series_id=$seriesId").obj() ?: return null to emptyList()
        val groups: List<Pair<Int?, JsonArray>> = when (val eps = o["episodes"]) {
            is JsonObject -> eps.entries.mapNotNull { (k, v) -> v.arr()?.let { k.toIntOrNull() to it } }
            is JsonArray -> eps.mapNotNull { it.arr()?.let { a -> null to a } }
            else -> emptyList()
        }
        val list = groups.flatMap { (season, l) ->
            l.mapNotNull { e ->
                val ep = e.obj() ?: return@mapNotNull null
                val inf = ep["info"].obj()
                Episode(
                    id = ep.s("id") ?: return@mapNotNull null,
                    season = ep.i("season") ?: season ?: 1,
                    num = ep.i("episode_num") ?: 0,
                    title = ep.s("title") ?: "Episódio",
                    ext = ep.s("container_extension"),
                    plot = inf?.s("plot"),
                    durationSecs = inf?.i("duration_secs"),
                )
            }
        }.sortedWith(compareBy({ it.season }, { it.num }))
        return info(o["info"].obj()) to list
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
