package com.fadiga.cinetv.ui

import android.content.Context
import android.widget.Toast
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Card
import com.fadiga.cinetv.data.Channel
import com.fadiga.cinetv.data.Episode
import com.fadiga.cinetv.data.Variant

object Actions {
    private fun api(ctx: Context) = CineApp.instance.repo.api.also {
        if (it == null) Toast.makeText(ctx, "Ainda conectando ao servidor…", Toast.LENGTH_SHORT).show()
    }

    fun playMovie(ctx: Context, c: Card, v: Variant, resume: Boolean) {
        val api = api(ctx) ?: return
        val pid = "movie:${v.sid}"
        val start = if (resume) CineApp.instance.watch.progressOf(pid)?.pos ?: 0 else 0
        Playback.play(
            ctx, listOf(PlayItem(api.movieUrl(v.sid, v.ext), c.name, pid, "movie", v.sid, v.sid.toString(), v.ext)), startMs = start,
        )
    }

    fun playEpisodes(ctx: Context, c: Card, seriesSid: Int, eps: List<Episode>, index: Int) {
        val api = api(ctx) ?: return
        val items = eps.map { e ->
            PlayItem(
                url = api.episodeUrl(e.id, e.ext), title = "${c.name} · T${e.season}E${e.num}",
                progressId = "ep:${e.id}", kind = "series", titleStream = seriesSid, streamId = e.id, ext = e.ext,
            )
        }
        Playback.play(ctx, items, index, startMs = CineApp.instance.watch.progressOf("ep:${eps[index].id}")?.pos ?: 0)
    }

    fun playChannels(ctx: Context, channels: List<Channel>, index: Int, variantIndex: Int? = null) {
        val app = CineApp.instance
        val api = api(ctx) ?: return
        val fmt = app.prefs.liveFormat
        // as versões já vêm na ordem da qualidade preferida
        val items = channels.mapIndexed { i, c ->
            val v = c.variants[if (i == index && variantIndex != null) variantIndex else 0]
            PlayItem(api.liveUrl(v.streamId, fmt), c.name)
        }
        if (app.prefs.externalPlayer) Playback.openExternal(ctx, items[index])
        else Playback.play(ctx, items, index, live = true)
    }
}
