package com.fadiga.cinetv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.tv.material3.Border
import com.fadiga.cinetv.data.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    val app = CineApp.instance
    val ctx = LocalContext.current
    val minR = app.prefs.homeMinRating.toDouble()
    // fileiras montadas fora da thread de interface
    val rows by produceState<List<HomeRow>?>(null, state.stamp, state.aiPicks, watch.history) {
        value = withContext(Dispatchers.Default) { buildRows(state, watch, minR) }
    }
    val continueItems = remember(watch.progress) {
        watch.progress.values.sortedByDescending { it.at }.take(20)
    }
    val byStream = remember(state.stamp) {
        val m = HashMap<String, Title>()
        state.movies.forEach { t -> t.variants.forEach { m["movie:${it.streamId}"] = t } }
        state.series.forEach { t -> t.variants.forEach { m["series:${it.streamId}"] = t } }
        m
    }
    val byKey = remember(state.stamp) { (state.movies + state.series).associateBy { it.key } }

    // destaque: segue o item focado, com atraso curto para não carregar imagens na navegação rápida
    var focused by remember { mutableStateOf<Title?>(null) }
    var heroKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(focused) {
        val f = focused ?: return@LaunchedEffect
        if (heroKey != null) delay(280)
        heroKey = f.key
    }
    val fallback = continueItems.firstOrNull()?.let { byStream["${it.kind}:${it.titleStream}"] }
        ?: rows?.firstOrNull()?.items?.firstOrNull()
    val hero = heroKey?.let { byKey[it] } ?: fallback

    val playFr = remember { FocusRequester() }
    InitialFocus(playFr, hero != null)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // imagem ocupa a largura toda, como nos serviços de streaming; texto compacto à esquerda
        val heroH = maxHeight * 0.56f
        Backdrop(hero?.backdrop, Modifier.align(Alignment.TopEnd).fillMaxWidth().height(maxHeight * 0.78f))
        // escurece o topo para a barra de abas ficar legível sobre imagens claras
        Box(Modifier.fillMaxWidth().height(110.dp).background(topScrim))
        Column(Modifier.fillMaxSize()) {
            HeroInfo(
                hero, watch, Modifier.fillMaxWidth().height(heroH), playFr,
                onPlay = { t ->
                    if (t.kind == Kind.MOVIE) {
                        val v = CatalogLogic.preferredVariant(t, app.prefs)
                        Actions.playMovie(ctx, t, v, resume = watch.progress.containsKey("movie:${v.streamId}"))
                    } else onOpen(t)
                },
                onDetails = onOpen,
            )
            val r = rows
            val listMod = Modifier.weight(1f)
            TopPivot {
                LazyColumn(listMod, contentPadding = PaddingValues(bottom = 40.dp)) {
                    if (continueItems.isNotEmpty()) item(key = "continue") {
                        ContinueRow(continueItems, byStream, compact = true) { focused = it }
                    }
                    if (r != null) items(r, key = { it.title }) { row ->
                        LandscapeRow(row.title, row.items, onClick = onOpen, onFocus = { focused = it }, subtitle = row.subtitle, tag = row.tag)
                    }
                    if (r != null && r.isEmpty() && continueItems.isEmpty()) item {
                        Text(
                            "Nada por aqui ainda. Confira o login em Ajustes.",
                            color = Muted, fontSize = 18.sp, modifier = Modifier.padding(48.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Fileira de capas horizontais (16:9), sem texto embaixo: o destaque mostra os dados do item focado. */
@Composable
private fun LandscapeRow(
    title: String,
    items: List<Title>,
    onClick: (Title) -> Unit,
    onFocus: (Title) -> Unit,
    subtitle: String? = null,
    tag: String? = null,
) {
    if (items.isEmpty()) return
    Column(Modifier.padding(bottom = 10.dp)) {
        RowHeader(title, subtitle, tag, small = true)
        HorizontalRow {
            LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.key }) { t ->
                    LandscapeCard(t, onClick = { onClick(t) }, onFocus = { onFocus(t) }, focusId = "$title:${t.key}")
                }
            }
        }
    }
}

@Composable
private fun LandscapeCard(t: Title, onClick: () -> Unit, onFocus: () -> Unit, focusId: String) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(208.dp).aspectRatio(16f / 9f).restoreFocus(focusId)
            .onFocusChanged { if (it.isFocused) onFocus() },
        scale = CardDefaults.scale(focusedScale = 1.06f),
        shape = CardDefaults.shape(RoundedCornerShape(8.dp)),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(8.dp)),
        ),
    ) {
        Box(Modifier.fillMaxSize().background(posterGradient(t.displayName))) {
            if (t.backdrop != null) {
                AsyncImage(model = t.backdrop, contentDescription = t.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(cardScrim))
                Text(
                    t.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 7.dp),
                )
            } else {
                // sem imagem horizontal: capa vertical à esquerda e nome ao lado
                Row(Modifier.fillMaxSize()) {
                    if (t.poster != null) AsyncImage(
                        model = t.poster, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxHeight().aspectRatio(2f / 3f),
                    )
                    Column(Modifier.weight(1f).fillMaxHeight().padding(10.dp), verticalArrangement = Arrangement.Bottom) {
                        Text(t.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                        t.displayYear?.let { Text("$it", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp) }
                    }
                }
            }
            if (t.bestQuality == "4K") Tag("4K", Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
    }
}

private val topScrim = androidx.compose.ui.graphics.Brush.verticalGradient(0f to Bg.copy(alpha = 0.85f), 1f to Color.Transparent)
private val cardScrim = androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))

@Composable
private fun HeroInfo(
    t: Title?,
    watch: WatchData,
    modifier: Modifier,
    playFr: FocusRequester,
    onPlay: (Title) -> Unit,
    onDetails: (Title) -> Unit,
) {
    Column(modifier.padding(start = 48.dp, top = TopBarHeight, end = 48.dp, bottom = 12.dp), verticalArrangement = Arrangement.Bottom) {
        if (t == null) return@Column
        Text(
            t.displayName, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 34.sp, modifier = Modifier.widthIn(max = 520.dp),
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val imdb = t.omdb?.imdb
            if (imdb != null) ScorePill("IMDb ${fmtRating(imdb)}", Color(0xFFF5C518), Color.Black)
            else t.rating?.let { RatingBadge(it) }
            Text(
                listOfNotNull(
                    t.displayYear?.toString(),
                    t.genres.take(3).joinToString(", ").ifBlank { null },
                    t.info?.runtime?.takeIf { it > 0 }?.let {
                        if (t.kind == Kind.MOVIE) "${it / 60}h${"%02d".format(it % 60)}" else "Série"
                    } ?: if (t.kind == Kind.SERIES) "Série" else null,
                ).joinToString("  ·  "),
                color = Color(0xFFD5DAE5), fontSize = 14.sp, maxLines = 1,
            )
            t.bestQuality?.let { Tag(it) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            t.overview.ifBlank { " " }, color = Color(0xFFE2E6EE), fontSize = 14.sp, lineHeight = 20.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(0.5f),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val resume = t.kind == Kind.MOVIE && t.variants.any { watch.progress.containsKey("movie:${it.streamId}") }
            TvButton(
                when { t.kind == Kind.SERIES -> "Ver episódios"; resume -> "Continuar"; else -> "Assistir" },
                onClick = { onPlay(t) }, icon = Icons.Filled.PlayArrow, small = true,
                modifier = Modifier.focusRequester(playFr).restoreFocus("hero:play"),
            )
            TvButton(
                "Mais detalhes", onClick = { onDetails(t) }, icon = Icons.Outlined.Info, small = true,
                modifier = Modifier.restoreFocus("hero:details"),
            )
        }
    }
}

@Composable
fun ScorePill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun ContinueRow(items: List<Progress>, byStream: Map<String, Title>, compact: Boolean = false, onFocus: (Title) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.padding(bottom = if (compact) 10.dp else 18.dp)) {
        RowHeader("Continuar assistindo", small = compact)
        HorizontalRow {
            LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = if (compact) 8.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp)) {
                items(items, key = { it.id }) { p ->
                    val t = byStream["${p.kind}:${p.titleStream}"]
                    Column(Modifier.width(if (compact) 208.dp else 250.dp)) {
                        Card(
                            onClick = { Actions.resume(ctx, p) },
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                .restoreFocus("continue:${p.id}")
                                .onFocusChanged { if (it.isFocused && t != null) onFocus(t) },
                            scale = CardDefaults.scale(focusedScale = 1.05f),
                            shape = CardDefaults.shape(RoundedCornerShape(10.dp)),
                            border = CardDefaults.border(
                                focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(10.dp)),
                            ),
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
                        Spacer(Modifier.height(if (compact) 5.dp else 8.dp))
                        if (compact) {
                            Text(
                                listOfNotNull(p.label, if (p.dur > 0) "faltam ${fmtRemaining(p.dur - p.pos)}" else null).joinToString(" · "),
                                fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(p.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                            if (p.dur > 0) Text("Faltam ${fmtRemaining(p.dur - p.pos)}", fontSize = 12.sp, color = Muted)
                        }
                    }
                }
            }
        }
    }
}

fun fmtRemaining(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(1)
    return if (m >= 60) "${m / 60}h${"%02d".format(m % 60)}" else "$m min"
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
    if (last != null) add("Porque você assistiu ${last.displayName}", CatalogLogic.similar(last, if (last.kind == Kind.MOVIE) movies else series))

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
