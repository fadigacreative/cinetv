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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.CatalogLogic
import com.fadiga.cinetv.data.Progress
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.Title
import com.fadiga.cinetv.data.WatchData

private data class HomeRow(val title: String, val items: List<Title>, val subtitle: String? = null, val tag: String? = null)

@Composable
fun HomeScreen(state: RepoState, watch: WatchData, onOpen: (Title) -> Unit) {
    val prefs = CineApp.instance.prefs
    val minR = prefs.homeMinRating.toDouble()
    val rows = remember(state.stamp, state.aiPicks, watch.history) { buildRows(state, watch, minR) }
    var focused by remember { mutableStateOf<Title?>(null) }
    val hero = focused ?: rows.firstOrNull()?.items?.firstOrNull()
    val continueItems = remember(watch.progress) {
        watch.progress.values.sortedByDescending { it.at }.take(20)
    }
    val byStream = remember(state.stamp) {
        val m = HashMap<String, Title>()
        state.movies.forEach { t -> t.variants.forEach { m["movie:${it.streamId}"] = t } }
        state.series.forEach { t -> t.variants.forEach { m["series:${it.streamId}"] = t } }
        m
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(hero?.backdrop, Modifier.fillMaxWidth().fillMaxHeight(0.62f).align(Alignment.TopEnd))
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item { Hero(hero) }
            if (continueItems.isNotEmpty()) item {
                ContinueRow(continueItems, byStream) { focused = it }
            }
            items(rows, key = { it.title }) { r ->
                TitleRow(r.title, r.items, onClick = onOpen, onFocus = { focused = it }, subtitle = r.subtitle, tag = r.tag)
            }
            if (rows.isEmpty()) item {
                Text(
                    "Nada por aqui ainda. Confira o login em Ajustes.",
                    color = Muted, modifier = Modifier.padding(48.dp),
                )
            }
        }
    }
}

@Composable
private fun Hero(t: Title?) {
    Column(Modifier.padding(start = 48.dp, top = 12.dp, end = 48.dp, bottom = 12.dp).width(620.dp).height(190.dp)) {
        if (t == null) return@Column
        Text(t.displayName, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            t.rating?.let { RatingBadge(it) }
            Text(
                listOfNotNull(
                    t.displayYear?.toString(),
                    t.genres.take(3).joinToString(", ").ifBlank { null },
                    t.info?.runtime?.takeIf { it > 0 }?.let { "${it / 60}h${"%02d".format(it % 60)}" },
                ).joinToString("  ·  "),
                color = Muted, fontSize = 14.sp,
            )
            t.bestQuality?.let { Tag(it) }
        }
        Spacer(Modifier.height(8.dp))
        Text(t.overview, color = Color(0xFFD5DAE5), fontSize = 14.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ContinueRow(items: List<Progress>, byStream: Map<String, Title>, onFocus: (Title) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.padding(bottom = 18.dp)) {
        Text("Continuar assistindo", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(items, key = { it.id }) { p ->
                val t = byStream["${p.kind}:${p.titleStream}"]
                Column(Modifier.width(260.dp)) {
                    Card(
                        onClick = { Actions.resume(ctx, p) },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            .onFocusChanged { if (it.isFocused && t != null) onFocus(t) },
                        scale = CardDefaults.scale(focusedScale = 1.06f),
                        shape = CardDefaults.shape(RoundedCornerShape(10.dp)),
                    ) {
                        Box(Modifier.fillMaxSize().background(posterGradient(t?.displayName ?: p.label))) {
                            Text(
                                t?.displayName ?: p.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                            )
                            val img = t?.backdrop ?: t?.poster
                            if (img != null) AsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = 0.6f))) {
                                Box(Modifier.fillMaxWidth(if (p.dur > 0) (p.pos.toFloat() / p.dur).coerceIn(0f, 1f) else 0f).height(5.dp).background(Accent))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(p.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                }
            }
        }
    }
}

private fun buildRows(state: RepoState, watch: WatchData, minR: Double): List<HomeRow> {
    val movies = state.movies.filter { !it.adult }
    val series = state.series.filter { !it.adult }
    val good = { t: Title -> t.passesMinRating(minR) || t.info == null }
    val rows = mutableListOf<HomeRow>()
    fun add(title: String, l: List<Title>) { if (l.size >= 3) rows += HomeRow(title, l.take(30)) }

    fun fromHistory(h: String): Title? {
        val id = h.substringAfter(':').toIntOrNull()
        return (if (h.startsWith("movie")) movies else series).firstOrNull { t -> t.variants.any { it.streamId == id } }
    }
    val recent = watch.history.take(6).mapNotNull { fromHistory(it) }.distinct()

    // recomendações da IA (só títulos do catálogo, já casados pelo Repository)
    if (state.aiPicks.size >= 3) {
        val basis = recent.take(2).map { it.displayName }
        rows += HomeRow(
            "Recomendados para você", state.aiPicks.filter { !it.adult }.take(30),
            subtitle = if (basis.isNotEmpty()) "Porque você assistiu ${basis.joinToString(" e ")}" else null,
            tag = "IA",
        )
    }

    // "Porque você assistiu X" (sem IA, por gêneros e temas)
    val last = recent.firstOrNull()
    if (last != null) add("Porque você assistiu ${last.displayName}", CatalogLogic.similar(last, if (last.kind == com.fadiga.cinetv.data.Kind.MOVIE) movies else series))

    add("Lançamentos", CatalogLogic.launches(movies).filter(good).sortedByDescending { it.popularity })
    add("Em alta nos filmes", movies.filter { it.popularity > 0 && good(it) }.sortedByDescending { it.popularity })
    add("Séries em alta", series.filter { it.popularity > 0 && good(it) }.sortedByDescending { it.popularity })
    add("Mais bem avaliados", movies.filter { it.votes >= 500 }.sortedByDescending { it.score })
    add("Adicionados recentemente", movies.filter(good).sortedByDescending { it.added })
    add("Novelas", series.filter { "Novela" in it.genres }.sortedByDescending { it.added })
    add("Séries mais bem avaliadas", series.filter { it.votes >= 200 }.sortedByDescending { it.score })

    val genreRows = listOf("Ação", "Comédia", "Terror", "Ficção científica", "Suspense", "Animação", "Drama", "Romance", "Crime", "Documentário")
    genreRows.forEach { g -> add(g, movies.filter { g in it.genres && good(it) }.sortedByDescending { it.relevance }) }

    // temas variam a cada dia
    val day = (System.currentTimeMillis() / 86_400_000L).toInt()
    val themes = movies.flatMap { it.themes }.groupingBy { it }.eachCount().filter { it.value >= 8 }.keys.sorted()
    if (themes.isNotEmpty()) {
        (0 until minOf(4, themes.size)).map { themes[(day + it * 3) % themes.size] }.distinct().forEach { th ->
            add(th, (movies + series).filter { th in it.themes && good(it) }.sortedByDescending { it.relevance })
        }
    }
    add("Nacionais", (movies + series).filter { "Nacionais" in it.themes }.sortedByDescending { it.relevance })
    return rows
}
