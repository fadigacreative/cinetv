package com.fadiga.cinetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.CatalogLogic
import com.fadiga.cinetv.data.Episode
import com.fadiga.cinetv.data.Kind
import com.fadiga.cinetv.data.OmdbInfo
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.Title
import com.fadiga.cinetv.data.WatchData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DetailsScreen(t0: Title, state: RepoState, watch: WatchData, onOpen: (Title) -> Unit) {
    val app = CineApp.instance
    // se o título ainda não tem dados do TMDB, busca na hora
    val t by produceState(t0, t0.key) { app.repo.ensureInfo(t0)?.let { value = it } }
    val ctx = LocalContext.current
    val omdb by produceState<OmdbInfo?>(t.omdb, t.key) { value = app.repo.omdbFor(t) ?: t.omdb }
    val similar = remember(t.key, state.stamp) {
        CatalogLogic.similar(t, if (t.kind == Kind.MOVIE) state.movies else state.series)
    }
    var variantIdx by remember(t.key) {
        mutableStateOf(t.variants.indexOf(CatalogLogic.preferredVariant(t, app.prefs)).coerceAtLeast(0))
    }
    val variant = t.variants[variantIdx]
    val favKey = (if (t.kind == Kind.MOVIE) "movie:" else "series:") + t.variants.first().streamId
    val isFav = favKey in watch.favs || t.variants.any { (if (t.kind == Kind.MOVIE) "movie:" else "series:") + it.streamId in watch.favs }
    val fr = remember { FocusRequester() }
    LaunchedEffect(t.key) { runCatching { fr.requestFocus() } }

    Box(Modifier.fillMaxSize()) {
        Backdrop(t.backdrop ?: t.poster, Modifier.fillMaxWidth().fillMaxHeight(0.8f).align(Alignment.TopEnd))
        LazyColumn(contentPadding = PaddingValues(bottom = 48.dp)) {
            item {
                Row(Modifier.padding(start = 48.dp, top = 40.dp, end = 48.dp)) {
                    Box(Modifier.width(200.dp).aspectRatio(2f / 3f).background(posterGradient(t.displayName), RoundedCornerShape(12.dp))) {
                        if (t.poster != null) AsyncImage(
                            model = t.poster, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.width(32.dp))
                    Column(Modifier.width(720.dp)) {
                        Text(t.displayName, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        t.info?.originalTitle?.takeIf { it.isNotBlank() && it != t.displayName }?.let {
                            Text(it, fontSize = 15.sp, color = Muted)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RatingsLine(t, omdb)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                t.displayYear?.toString(),
                                t.info?.runtime?.takeIf { it > 0 }?.let { if (t.kind == Kind.MOVIE) "${it / 60}h${"%02d".format(it % 60)}" else "$it min/ep." },
                                omdb?.rated,
                                t.genres.joinToString(", ").ifBlank { null },
                            ).joinToString("  ·  "),
                            color = Color(0xFFD5DAE5), fontSize = 15.sp,
                        )
                        if (t.themes.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(t.themes.joinToString("  •  "), color = Accent, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(t.overview.ifBlank { "Sem sinopse." }, color = Color(0xFFE6E9F0), fontSize = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(10.dp))
                        t.info?.director?.let { Text("Direção: $it", color = Muted, fontSize = 13.sp) }
                        t.info?.cast?.takeIf { it.isNotEmpty() }?.let { Text("Elenco: ${it.take(6).joinToString(", ")}", color = Muted, fontSize = 13.sp, maxLines = 2) }
                        omdb?.awards?.let { Text("🏆 $it", color = Gold, fontSize = 13.sp, maxLines = 2) }
                        Spacer(Modifier.height(18.dp))

                        // ---- ações ----
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (t.kind == Kind.MOVIE) {
                                val prog = watch.progress["movie:${variant.streamId}"]
                                if (prog != null) {
                                    TvButton(
                                        "▶ Continuar de ${fmtTime(prog.pos)}",
                                        onClick = { Actions.playMovie(ctx, t, variant, resume = true) },
                                        modifier = Modifier.focusRequester(fr),
                                    )
                                    TvButton("Do início", onClick = { Actions.playMovie(ctx, t, variant, resume = false) })
                                } else {
                                    TvButton("▶ Assistir", onClick = { Actions.playMovie(ctx, t, variant, resume = false) }, modifier = Modifier.focusRequester(fr))
                                }
                                TvButton("Player externo", onClick = {
                                    val api = app.repo.api ?: return@TvButton
                                    Playback.openExternal(ctx, PlayItem(api.movieUrl(variant.streamId, variant.ext), t.displayName))
                                })
                            }
                            TvButton(
                                if (isFav) "★ Favorito" else "☆ Favoritar",
                                selected = isFav,
                                onClick = { app.watch.toggleFav(favKey) },
                                modifier = if (t.kind == Kind.SERIES) Modifier.focusRequester(fr) else Modifier,
                            )
                        }
                        if (t.variants.size > 1) {
                            Spacer(Modifier.height(12.dp))
                            Text("Versões disponíveis", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(t.variants.size) { i ->
                                    TvButton(t.variants[i].label, small = true, selected = i == variantIdx, onClick = { variantIdx = i })
                                }
                            }
                        }
                    }
                }
            }
            if (t.kind == Kind.SERIES) item {
                EpisodesSection(t, variant.streamId, watch)
            }
            item {
                Spacer(Modifier.height(24.dp))
                TitleRow(if (t.info?.collection != null) "Da mesma saga e parecidos" else "Parecidos", similar, onClick = onOpen)
            }
        }
    }
}

@Composable
private fun RatingsLine(t: Title, omdb: OmdbInfo?) {
    val imdb = omdb?.imdb ?: t.omdb?.imdb
    if (imdb != null) {
        Pill("IMDb ${fmtRating(imdb)}", Color(0xFFF5C518), Color.Black)
        val votes = omdb?.imdbVotes ?: t.omdb?.imdbVotes ?: 0
        if (votes > 0) Text(fmtVotes(votes) + " votos", color = Muted, fontSize = 12.sp)
    }
    t.info?.takeIf { it.votes > 0 }?.let { Pill("TMDB ${fmtRating(it.vote)}", Color(0xFF01B4E4), Color.Black) }
    (omdb?.rotten ?: t.omdb?.rotten)?.let { Pill("🍅 $it%", if (it >= 60) Color(0xFFFA320A) else Color(0xFF6B8E23), Color.White) }
    (omdb?.metacritic ?: t.omdb?.metacritic)?.let { Pill("Metacritic $it", Color(0xFF66CC33), Color.Black) }
    t.bestQuality?.let { Tag(it) }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun fmtVotes(v: Int) = when {
    v >= 1_000_000 -> "%.1f mi".format(v / 1_000_000.0)
    v >= 1_000 -> "${v / 1000} mil"
    else -> "$v"
}

@Composable
private fun EpisodesSection(series: Title, seriesStream: Int, watch: WatchData) {
    val app = CineApp.instance
    val ctx = LocalContext.current
    val episodes by produceState<List<Episode>?>(null, seriesStream) {
        value = try {
            withContext(Dispatchers.IO) { app.repo.api?.seriesEpisodes(seriesStream) } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
    val eps = episodes
    Column(Modifier.padding(start = 48.dp, end = 48.dp, top = 24.dp)) {
        if (eps == null) { Text("Carregando episódios…", color = Muted); return@Column }
        if (eps.isEmpty()) { Text("Nenhum episódio encontrado.", color = Muted); return@Column }
        val seasons = eps.map { it.season }.distinct().sorted()
        // começa na temporada do último episódio assistido
        val lastSeen = eps.filter { watch.progress.containsKey("ep:${it.id}") }
            .maxByOrNull { watch.progress["ep:${it.id}"]!!.at }
        var season by remember(seriesStream) { mutableStateOf(lastSeen?.season ?: seasons.first()) }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(seasons) { s ->
                TvButton("Temporada $s", small = true, selected = s == season, onClick = { season = s })
            }
        }
        Spacer(Modifier.height(12.dp))
        val list = eps.filter { it.season == season }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.id }) { e ->
                val p = watch.progress["ep:${e.id}"]
                Column(Modifier.width(260.dp)) {
                    Surface(
                        onClick = {
                            val idx = eps.indexOf(e)
                            Actions.playEpisodes(ctx, series, seriesStream, eps, idx, resume = p != null)
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                        colors = ClickableSurfaceDefaults.colors(containerColor = Panel, focusedContainerColor = Panel),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(10.dp)),
                        ),
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            val img = e.image ?: series.backdrop
                            if (img != null) AsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Text(
                                "E${e.num}", color = Color.White, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            if (p != null && p.dur > 0) {
                                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
                                    Box(Modifier.fillMaxWidth((p.pos.toFloat() / p.dur).coerceIn(0f, 1f)).height(4.dp).background(Accent))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(e.title, fontSize = 13.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    e.plot?.let { Text(it, fontSize = 11.sp, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}
