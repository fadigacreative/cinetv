package com.fadiga.cinetv.ui

import android.content.Context
import android.widget.Toast
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Channel
import com.fadiga.cinetv.data.Episode
import com.fadiga.cinetv.data.Progress
import com.fadiga.cinetv.data.Title
import com.fadiga.cinetv.data.Variant
import com.fadiga.cinetv.data.WatchData

object Actions {
    private fun api(ctx: Context) = CineApp.instance.repo.api.also {
        if (it == null) Toast.makeText(ctx, "Ainda conectando ao servidor…", Toast.LENGTH_SHORT).show()
    }

    fun playMovie(ctx: Context, t: Title, v: Variant, resume: Boolean) {
        val api = api(ctx) ?: return
        val pid = "movie:${v.streamId}"
        val start = if (resume) CineApp.instance.watch.progressOf(pid)?.pos ?: 0 else 0
        Playback.play(
            ctx,
            listOf(
                PlayItem(
                    url = api.movieUrl(v.streamId, v.ext), title = t.displayName, progressId = pid,
                    kind = "movie", titleStream = v.streamId, streamId = v.streamId.toString(), ext = v.ext,
                ),
            ),
            startMs = start,
        )
    }

    fun playEpisodes(ctx: Context, series: Title, seriesStream: Int, eps: List<Episode>, index: Int, resume: Boolean) {
        val api = api(ctx) ?: return
        val items = eps.map { e ->
            PlayItem(
                url = api.episodeUrl(e.id, e.ext),
                title = "${series.displayName} · T${e.season}E${e.num} ${e.title.substringAfterLast(" - ").take(60)}",
                progressId = "ep:${e.id}", kind = "series", titleStream = seriesStream, streamId = e.id, ext = e.ext,
            )
        }
        val start = if (resume) CineApp.instance.watch.progressOf("ep:${eps[index].id}")?.pos ?: 0 else 0
        Playback.play(ctx, items, index, startMs = start)
    }

    fun resume(ctx: Context, p: Progress) {
        val api = api(ctx) ?: return
        val url = if (p.kind == "movie") api.movieUrl(p.streamId.toInt(), p.ext) else api.episodeUrl(p.streamId, p.ext)
        Playback.play(
            ctx,
            listOf(PlayItem(url, p.label, p.id, p.kind, p.titleStream, p.streamId, p.ext)),
            startMs = p.pos,
        )
    }

    fun playChannels(ctx: Context, channels: List<Channel>, index: Int, variantIndex: Int? = null) {
        val app = CineApp.instance
        val api = api(ctx) ?: return
        val fmt = app.prefs.liveFormat
        // na TV ao vivo a melhor qualidade (4K) vem sempre primeiro
        val items = channels.mapIndexed { i, c ->
            val v = if (i == index && variantIndex != null) c.variants[variantIndex]
            else c.variants.minByOrNull { com.fadiga.cinetv.data.LiveGroups.rank(it.quality) }!!
            PlayItem(api.liveUrl(v.streamId, fmt), c.name)
        }
        if (app.prefs.externalPlayer) Playback.openExternal(ctx, items[index])
        else Playback.play(ctx, items, index, live = true)
    }

    /** progresso (0..1) mais recente de um título */
    fun progressFor(t: Title, watch: WatchData): Float? {
        val ids = t.variants.map { it.streamId }.toSet()
        val p = watch.progress.values
            .filter { it.titleStream in ids && it.kind == (if (t.kind == com.fadiga.cinetv.data.Kind.MOVIE) "movie" else "series") }
            .maxByOrNull { it.at } ?: return null
        return if (p.dur > 0) p.pos.toFloat() / p.dur else null
    }

    /** Abre o trailer no app do YouTube da TV; sem ele, no navegador. */
    fun openTrailer(ctx: Context, key: String) {
        val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("vnd.youtube:$key"))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$key"))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(app) }.recoverCatching { ctx.startActivity(web) }
            .onFailure { android.widget.Toast.makeText(ctx, "Instale o YouTube para ver o trailer", android.widget.Toast.LENGTH_SHORT).show() }
    }
}
