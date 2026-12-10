package com.fadiga.cinetv.ui

import kotlinx.coroutines.launch

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.tv.material3.Icon
import kotlinx.coroutines.delay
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
    val io = androidx.compose.runtime.rememberCoroutineScope()
    val omdb by produceState<OmdbInfo?>(t.omdb, t.key) { value = app.repo.omdbFor(t) ?: t.omdb }
    val similar = remember(t.key, state.stamp) {
        CatalogLogic.similar(t, if (t.kind == Kind.MOVIE) state.movies else state.series)
    }
    var variantIdx by rememberSaveable(t.key) {
        mutableStateOf(t.variants.indexOf(CatalogLogic.preferredVariant(t, app.prefs)).coerceAtLeast(0))
    }
    val variant = t.variants[variantIdx.coerceIn(0, t.variants.size - 1)]
    val favKey = (if (t.kind == Kind.MOVIE) "movie:" else "series:") + t.variants.first().streamId
    val isFav = favKey in watch.favs || t.variants.any { (if (t.kind == Kind.MOVIE) "movie:" else "series:") + it.streamId in watch.favs }
    val fr = remember { FocusRequester() }
    val scope = LocalFocusScope.current
    LaunchedEffect(t0.key) {
        if (FocusMemory.pending != scope) { delay(60); runCatching { fr.requestFocus() } }
    }

    // séries: episódios carregados aqui para o botão "Continuar" e a lista
    val episodes by produceState<List<Episode>?>(null, t.kind, variant.streamId) {
        value = if (t.kind == Kind.SERIES) app.repo.episodes(variant.streamId) else emptyList()
    }
    val eps = episodes
    var seasonSel by rememberSaveable(variant.streamId) { mutableStateOf<Int?>(null) }
    val next = remember(eps, watch) { eps?.let { nextEpisode(it, watch) } }
    val season = seasonSel ?: next?.let { eps?.getOrNull(it.first)?.season } ?: eps?.firstOrNull()?.season

    Box(Modifier.fillMaxSize()) {
        Backdrop(t.backdrop ?: t.poster, Modifier.fillMaxWidth().fillMaxHeight(0.92f).align(Alignment.TopEnd))
        LazyColumn(contentPadding = PaddingValues(bottom = 48.dp)) {
            item(key = "header") {
                // padrão dos serviços de streaming: imagem de fundo inteira, informações compactas à esquerda
                Row(Modifier.padding(start = 56.dp, top = 120.dp, end = 48.dp)) {
                    Column(Modifier.widthIn(max = 620.dp)) {
                        Text(t.displayName, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 34.sp)
                        t.info?.originalTitle?.takeIf { it.isNotBlank() && it != t.displayName }?.let {
                            Text(it, fontSize = 13.sp, color = Muted)
                        }
                        Spacer(Modifier.height(8.dp))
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
                            color = Color(0xFFD5DAE5), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (t.themes.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(t.themes.joinToString("  ·  "), color = AccentSoft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            t.overview.ifBlank { "Sinopse não disponível." }, color = Color(0xFFE6E9F0), fontSize = 14.sp, lineHeight = 20.sp,
                            maxLines = 4, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        t.info?.director?.let { Text("Direção: $it", color = Muted, fontSize = 13.sp) }
                        t.info?.cast?.takeIf { it.isNotEmpty() }?.let { Text("Elenco: ${it.take(5).joinToString(", ")}", color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        omdb?.awards?.let { Text("Prêmios: $it", color = Gold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Spacer(Modifier.height(16.dp))

                        // ---- ações ----
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                            if (t.kind == Kind.MOVIE) {
                                val prog = watch.progress["movie:${variant.streamId}"]
                                if (prog != null) {
                                    item {
                                        TvButton(
                                            "Continuar de ${fmtTime(prog.pos)}", icon = Icons.Filled.PlayArrow, small = true,
                                            onClick = { Actions.playMovie(ctx, t, variant, resume = true) },
                                            modifier = Modifier.focusRequester(fr).restoreFocus("play"),
                                        )
                                    }
                                    item { TvButton("Do início", icon = Icons.Filled.Refresh, small = true, onClick = { Actions.playMovie(ctx, t, variant, resume = false) }, modifier = Modifier.restoreFocus("restart")) }
                                } else item {
                                    TvButton(
                                        "Assistir", icon = Icons.Filled.PlayArrow, small = true,
                                        onClick = { Actions.playMovie(ctx, t, variant, resume = false) },
                                        modifier = Modifier.focusRequester(fr).restoreFocus("play"),
                                    )
                                }
                                item {
                                    TvButton("Player externo", small = true, onClick = {
                                        val api = app.repo.api ?: return@TvButton
                                        Playback.openExternal(ctx, PlayItem(api.movieUrl(variant.streamId, variant.ext), t.displayName))
                                    }, modifier = Modifier.restoreFocus("external"))
                                }
                            } else if (eps != null && eps.isNotEmpty() && next != null) {
                                val (idx, resume) = next
                                val e = eps[idx]
                                val watchedAny = eps.any { "ep:${it.id}" in watch.watched || watch.progress.containsKey("ep:${it.id}") }
                                item {
                                    TvButton(
                                        when {
                                            resume -> "Continuar T${e.season}E${e.num}"
                                            watchedAny -> "Próximo: T${e.season}E${e.num}"
                                            else -> "Assistir T${e.season}E${e.num}"
                                        },
                                        icon = Icons.Filled.PlayArrow, small = true,
                                        onClick = { Actions.playEpisodes(ctx, t, variant.streamId, eps, idx, resume = resume) },
                                        modifier = Modifier.focusRequester(fr).restoreFocus("play"),
                                    )
                                }
                            }
                            if (t.info?.id?.let { it > 0 } == true && app.prefs.tmdbKey.isNotBlank()) item {
                                TvButton("Trailer", small = true, icon = Icons.Filled.PlayArrow, onClick = {
                                    io.launch {
                                        val k = app.repo.trailer(t)
                                        if (k == null) android.widget.Toast.makeText(ctx, "Trailer não encontrado", android.widget.Toast.LENGTH_SHORT).show()
                                        else Actions.openTrailer(ctx, k)
                                    }
                                }, modifier = Modifier.restoreFocus("trailer"))
                            }
                            item {
                                TvButton(
                                    if (isFav) "Na minha lista" else "Minha lista",
                                    icon = if (isFav) Icons.Filled.Check else Icons.Filled.Add,
                                    selected = isFav, small = true,
                                    onClick = { app.watch.toggleFav(favKey) },
                                    modifier = Modifier.restoreFocus("fav").then(
                                        if (t.kind == Kind.SERIES && (eps == null || eps.isEmpty())) Modifier.focusRequester(fr) else Modifier,
                                    ),
                                )
                            }
                        }
                        if (t.variants.size > 1) {
                            Spacer(Modifier.height(10.dp))
                            Text("Versões disponíveis", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                                items(t.variants.size) { i ->
                                    TvButton(
                                        t.variants[i].label, small = true, selected = i == variantIdx,
                                        icon = if (i == variantIdx) Icons.Filled.Check else null,
                                        onClick = { variantIdx = i }, modifier = Modifier.restoreFocus("v$i"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (t.kind == Kind.SERIES) {
                when {
                    eps == null -> item(key = "eps-loading") { Text("Carregando episódios…", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 48.dp, top = 28.dp)) }
                    eps.isEmpty() -> item(key = "eps-empty") { Text("Nenhum episódio encontrado.", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 48.dp, top = 28.dp)) }
                    else -> {
                        val seasons = eps.map { it.season }.distinct().sorted()
                        item(key = "seasons") {
                            Column(Modifier.padding(top = 28.dp)) {
                                Text("Episódios", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 6.dp)) {
                                    items(seasons) { s ->
                                        val n = eps.count { it.season == s }
                                        TvButton(
                                            "Temporada $s · $n", small = true, selected = s == season,
                                            onClick = { seasonSel = s }, modifier = Modifier.restoreFocus("season:$s"),
                                        )
                                    }
                                }
                            }
                        }
                        val list = eps.filter { it.season == season }
                        items(list, key = { "ep:" + it.id }) { e ->
                            EpisodeRow(t, e, watch) {
                                val idx = eps.indexOf(e)
                                Actions.playEpisodes(ctx, t, variant.streamId, eps, idx, resume = watch.progress.containsKey("ep:${e.id}"))
                            }
                        }
                    }
                }
            }
            item(key = "similar") {
                Spacer(Modifier.height(28.dp))
                TitleRow(if (t.info?.collection != null) "Da mesma saga e parecidos" else "Parecidos", similar, onClick = onOpen, cardWidth = 112.dp)
            }
        }
    }
}

/** Próximo episódio: o que está em andamento, senão o seguinte ao último concluído. */
private fun nextEpisode(eps: List<Episode>, watch: WatchData): Pair<Int, Boolean> {
    val inProgress = eps.indices.filter { watch.progress.containsKey("ep:${eps[it].id}") }
        .maxByOrNull { watch.progress["ep:${eps[it].id}"]!!.at }
    if (inProgress != null) return inProgress to true
    val last = eps.indexOfLast { "ep:${it.id}" in watch.watched }
    return if (last >= 0 && last + 1 < eps.size) (last + 1) to false else 0 to false
}

/** Nome do episódio sem o prefixo "Série - S01E02 - ". */
private fun episodeName(e: Episode): String {
    val n = e.title.substringAfterLast(" - ").trim()
    return if (n.isBlank() || Regex("""(?i)^s\d+\s*e\d+$""").matches(n)) "Episódio ${e.num}" else n
}

@Composable
private fun EpisodeRow(series: Title, e: Episode, watch: WatchData, onClick: () -> Unit) {
    val p = watch.progress["ep:${e.id}"]
    val done = "ep:${e.id}" in watch.watched
    Surface(
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 36.dp, vertical = 3.dp).widthIn(max = 1300.dp).fillMaxWidth()
            .restoreFocus("ep:${e.id}"),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, contentColor = Color.White,
            focusedContainerColor = Panel, focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(12.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(200.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
                    .background(posterGradient(series.displayName + e.season)),
            ) {
                val img = e.image ?: series.backdrop
                if (img != null) AsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (done) Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Check, contentDescription = "Assistido", tint = Color.White, modifier = Modifier.size(18.dp)) }
                if (p != null && p.dur > 0) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
                        Box(Modifier.fillMaxWidth((p.pos.toFloat() / p.dur).coerceIn(0f, 1f)).height(4.dp).background(Accent))
                    }
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text("${e.num}. ${episodeName(e)}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    e.durationSecs?.takeIf { it > 0 }?.let { "${it / 60} min" },
                    when {
                        p != null && p.dur > 0 -> "Faltam ${fmtRemaining(p.dur - p.pos)}"
                        done -> "Assistido"
                        else -> null
                    },
                ).joinToString("  ·  ")
                if (meta.isNotBlank()) Text(meta, fontSize = 14.sp, color = Muted)
                e.plot?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, fontSize = 15.sp, color = Color(0xFFC9CFDB), maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
                }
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
    (omdb?.rotten ?: t.omdb?.rotten)?.let { Pill("Rotten Tomatoes $it%", if (it >= 60) Color(0xFFFA320A) else Color(0xFF6B8E23), Color.White) }
    (omdb?.metacritic ?: t.omdb?.metacritic)?.let { Pill("Metacritic $it", Color(0xFF66CC33), Color.Black) }
    t.bestQuality?.let { Tag(it) }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold,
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

