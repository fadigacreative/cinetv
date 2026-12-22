package com.fadiga.cinetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Card
import com.fadiga.cinetv.data.Episode
import com.fadiga.cinetv.data.Info
import com.fadiga.cinetv.data.Kind
import com.fadiga.cinetv.data.Prefs
import com.fadiga.cinetv.data.Quality
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.Variant
import com.fadiga.cinetv.data.WatchData

fun preferredOrder(l: List<Variant>, p: Prefs): List<Variant> = l.sortedWith(
    compareBy({ if (it.audio == p.preferredAudio) 0 else if (it.audio == null) 1 else 2 }, { Quality.rank(it.quality, p.preferredQuality) }),
)

fun minutes(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(1)
    return if (m >= 60) "${m / 60}h${"%02d".format(m % 60)}" else "$m min"
}

/** Capa, descrição e botão de assistir; nas séries, temporadas e episódios. */
@Composable
fun DetailsScreen(card: Card, state: RepoState, watch: WatchData) {
    val app = CineApp.instance
    val ctx = LocalContext.current
    val series = card.kind == Kind.SERIES
    var variants by remember { mutableStateOf<List<Variant>?>(null) }
    // versão em que o usuário parou, ou a preferida
    var chosen by rememberSaveable { mutableStateOf(0) }
    var info by remember { mutableStateOf<Info?>(null) }
    var eps by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val playFr = remember { FocusRequester() }

    LaunchedEffect(card.key) {
        val v = preferredOrder(app.repo.variants(card), app.prefs)
        if (chosen == 0) {
            val started = watch.progress.values.filter { p -> p.kind == card.kind.prefix && v.any { it.sid == p.titleStream } }.maxByOrNull { it.at }
            chosen = started?.titleStream ?: v.firstOrNull()?.sid ?: card.sid
        }
        variants = v.ifEmpty { listOf(Variant(card.sid, null, null, null, "")) }
    }
    LaunchedEffect(chosen, state.connected) {
        if (chosen == 0) return@LaunchedEffect
        loading = true
        val r = app.repo.info(card.kind, chosen)
        failed = r == null && state.connected
        r?.first?.let { info = it }
        eps = r?.second.orEmpty()
        loading = r == null && !state.connected
    }
    if (!series) InitialFocus(playFr, variants != null)

    Row(Modifier.fillMaxSize().padding(start = 44.dp, end = 36.dp, top = 32.dp)) {
        val cover = smallPoster(card.icon ?: info?.cover, big = true)
        Box(Modifier.width(196.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Panel)) {
            if (cover != null) AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f)) {
            Text(card.name, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                card.year?.toString() ?: info?.year, info?.genre?.take(60), info?.minutes?.let { minutes(it * 60_000L) },
                if (series && eps.isNotEmpty()) eps.map { it.season }.distinct().size.let { if (it == 1) "1 temporada" else "$it temporadas" } else null,
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) Text(meta, fontSize = 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Text(
                info?.plot ?: when { loading -> "Carregando descrição…"; failed -> "Não foi possível buscar a descrição agora."; else -> "Sem descrição na sua lista." },
                fontSize = 15.sp, lineHeight = 22.sp, color = if (info?.plot != null) Color(0xFFD5DAE5) else Muted,
                maxLines = if (series) 3 else 8, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.height(14.dp))
            val vs = variants ?: return@Column
            val fav = vs.map { "${card.kind.prefix}:${it.sid}" }
            val isFav = fav.any { it in watch.favs }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                if (!series) {
                    val main = vs.firstOrNull { it.sid == chosen } ?: vs.first()
                    val p = watch.progress["movie:${main.sid}"]
                    item(key = "play") {
                        TvButton(
                            if (p != null) "Continuar · faltam ${minutes(p.dur - p.pos)}" else "Assistir" + if (main.label.isNotBlank()) " · ${main.label}" else "",
                            icon = Icons.Filled.PlayArrow, small = true, selected = true, onClick = { Actions.playMovie(ctx, card, main, resume = p != null) },
                            modifier = Modifier.focusRequester(playFr).restoreFocus("play"),
                        )
                    }
                    if (p != null) item(key = "restart") { TvButton("Do início", small = true, onClick = { Actions.playMovie(ctx, card, main, resume = false) }, modifier = Modifier.restoreFocus("restart")) }
                    items(vs.filter { it.sid != main.sid }, key = { it.sid }) { v ->
                        TvButton(v.label.ifBlank { "Outra versão" }, small = true, onClick = { Actions.playMovie(ctx, card, v, resume = true) }, modifier = Modifier.restoreFocus("v:${v.sid}"))
                    }
                } else if (vs.size > 1) items(vs, key = { it.sid }) { v ->
                    TvButton(v.label.ifBlank { "Versão" }, small = true, selected = v.sid == chosen, onClick = { chosen = v.sid }, modifier = Modifier.restoreFocus("v:${v.sid}"))
                }
                item(key = "fav") {
                    TvButton(if (isFav) "Tirar da minha lista" else "Minha lista", small = true, selected = isFav, onClick = {
                        if (isFav) fav.filter { it in watch.favs }.forEach { app.watch.toggleFav(it) } else app.watch.toggleFav("${card.kind.prefix}:$chosen")
                    }, modifier = Modifier.restoreFocus("fav"))
                }
            }
            if (series) Episodes(card, chosen, eps, watch, loading)
        }
    }
}

@Composable
private fun Episodes(card: Card, sid: Int, eps: List<Episode>, watch: WatchData, loading: Boolean) {
    val ctx = LocalContext.current
    if (eps.isEmpty()) {
        Text(if (loading) "Carregando episódios…" else "Nenhum episódio encontrado.", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
        return
    }
    val seasons = remember(eps) { eps.map { it.season }.distinct() }
    // onde continuar: o episódio em andamento ou o seguinte ao último visto
    val next = remember(eps) {
        val started = eps.filter { watch.progress.containsKey("ep:${it.id}") }.maxByOrNull { watch.progress.getValue("ep:${it.id}").at }
        started ?: eps.getOrNull(eps.indexOfLast { "ep:${it.id}" in watch.watched } + 1) ?: eps.first()
    }
    var season by rememberSaveable(sid) { mutableStateOf(next.season) }
    val list = remember(eps, season) { eps.filter { it.season == season } }
    val nextFr = remember { FocusRequester() }
    val target = list.indexOfFirst { it.id == next.id }.coerceAtLeast(0)
    val listState = rememberLazyListState((target - 1).coerceAtLeast(0))
    InitialFocus(nextFr, true)
    if (seasons.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp), modifier = Modifier.padding(top = 4.dp)) {
        items(seasons, key = { it }) { s ->
            TvButton("Temporada $s", small = true, selected = s == season, onClick = { season = s }, modifier = Modifier.restoreFocus("s:$s"))
        }
    }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 28.dp)) {
        itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
            val p = watch.progress["ep:${e.id}"]
            val seen = "ep:${e.id}" in watch.watched
            Surface(
                onClick = { Actions.playEpisodes(ctx, card, sid, list, i) },
                modifier = Modifier.fillMaxWidth().restoreFocus("ep:${e.id}").then(if (i == target) Modifier.focusRequester(nextFr) else Modifier),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = Panel, contentColor = Color.White, focusedContainerColor = Color.White, focusedContentColor = Color.Black),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${e.num}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(38.dp))
                    Text(e.title.substringAfterLast(" - "), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    val side = when {
                        p != null && p.dur > 0 -> "faltam ${minutes(p.dur - p.pos)}"
                        seen -> "✓ visto"
                        (e.durationSecs ?: 0) > 0 -> minutes(e.durationSecs!! * 1000L)
                        else -> ""
                    }
                    Text(side, fontSize = 13.sp, color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.6f), modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}
