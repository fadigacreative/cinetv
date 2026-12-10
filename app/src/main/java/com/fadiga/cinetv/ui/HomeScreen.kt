package com.fadiga.cinetv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.fadiga.cinetv.data.Section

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

/** Barra superior visível só quando a página está no topo (como nos serviços de streaming). */
val LocalTopBarVisible = androidx.compose.runtime.staticCompositionLocalOf { mutableStateOf(true) }

/**
 * Página no padrão dos serviços de streaming: destaque grande em carrossel que rola junto com a página,
 * depois fileiras de capas horizontais. Usada no Início (kind = null), em Filmes e em Séries.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: RepoState,
    watch: WatchData,
    onOpen: (Title) -> Unit,
    kind: Kind? = null,
    onBrowse: (Kind, String) -> Unit = { _, _ -> },
) {
    val app = CineApp.instance
    val ctx = LocalContext.current
    val minR = app.prefs.homeMinRating.toDouble()
    val rows by produceState<List<HomeRow>?>(null, state.stamp, state.aiPicks, watch.history, kind) {
        value = withContext(Dispatchers.Default) { buildRows(state, watch, minR, kind) }
    }
    val featured by produceState(emptyList<Title>(), state.stamp, kind) {
        value = withContext(Dispatchers.Default) { featured(state, kind, minR) }
    }
    val continueItems = remember(watch.progress, kind) {
        if (kind != null) emptyList() else watch.progress.values.sortedByDescending { it.at }.take(20)
    }
    val byStream = remember(state.stamp) {
        val m = HashMap<String, Title>()
        state.movies.forEach { t -> t.variants.forEach { m["movie:${it.streamId}"] = t } }
        state.series.forEach { t -> t.variants.forEach { m["series:${it.streamId}"] = t } }
        m
    }
    val sections = remember(state.stamp, kind) {
        if (kind == null) emptyList()
        else CatalogLogic.sections(if (kind == Kind.MOVIE) state.movies else state.series, if (kind == Kind.MOVIE) state.vodCats else state.seriesCats)
            .filter { (s, n) -> n != 0 && s != Section.Continue && s != Section.Favorites }
    }

    val listState = rememberLazyListState()
    val topBar = LocalTopBarVisible.current
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60 }
            .collect { topBar.value = it }
    }
    DisposableEffect(Unit) { onDispose { topBar.value = true } }

    val playFr = remember { FocusRequester() }
    InitialFocus(playFr, featured.isNotEmpty())
    val heroFocused = remember { booleanArrayOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heroH = maxHeight * 0.74f
        val heroPx = with(density) { heroH.toPx() }
        // destaque: volta ao topo; fileiras: a focada sobe para perto do topo, deixando um pouco da anterior
        val spec = remember(listState, heroPx) {
            object : androidx.compose.foundation.gestures.BringIntoViewSpec {
                override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = androidx.compose.animation.core.tween(240)
                override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                    if (heroFocused[0]) {
                        return when (listState.firstVisibleItemIndex) {
                            0 -> -listState.firstVisibleItemScrollOffset.toFloat()
                            1 -> -(heroPx + listState.firstVisibleItemScrollOffset)
                            else -> offset - containerSize * 0.5f
                        }
                    }
                    return offset - containerSize * 0.10f
                }
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 60.dp)) {
                item(key = "hero") {
                    HeroCarousel(
                        featured, watch, Modifier.fillMaxWidth().height(heroH), playFr,
                        onFocus = { heroFocused[0] = it },
                        onPlay = { t ->
                            if (t.kind == Kind.MOVIE) {
                                val v = CatalogLogic.preferredVariant(t, app.prefs)
                                Actions.playMovie(ctx, t, v, resume = watch.progress.containsKey("movie:${v.streamId}"))
                            } else onOpen(t)
                        },
                        onDetails = onOpen,
                    )
                }
                if (continueItems.isNotEmpty()) item(key = "continue") {
                    ContinueRow(continueItems, byStream, compact = true) {}
                }
                val r = rows
                if (r != null) items(r, key = { it.title }) { row ->
                    LandscapeRow(row.title, row.items, onClick = onOpen, subtitle = row.subtitle, tag = row.tag)
                }
                if (sections.isNotEmpty() && kind != null) item(key = "explore") {
                    Column(Modifier.padding(bottom = 10.dp)) {
                        RowHeader("Categorias", small = true)
                        HorizontalRow {
                            LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(sections, key = { it.first.label }) { (sec, n) ->
                                    TvButton(
                                        if (n > 0) "${sec.label}  $n" else sec.label, small = true,
                                        onClick = { onBrowse(kind, sec.label) },
                                        modifier = Modifier.restoreFocus("explore:${sec.label}"),
                                    )
                                }
                            }
                        }
                    }
                }
                if (r != null && r.isEmpty() && continueItems.isEmpty() && featured.isEmpty()) item {
                    Text("Nada por aqui ainda. Confira o login em Ajustes.", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(48.dp))
                }
            }
        }
    }
}

/** Destaques que passam sozinhos; seta para a direita no último botão avança. */
@Composable
private fun HeroCarousel(
    items: List<Title>,
    watch: WatchData,
    modifier: Modifier,
    playFr: FocusRequester,
    onFocus: (Boolean) -> Unit,
    onPlay: (Title) -> Unit,
    onDetails: (Title) -> Unit,
) {
    var index by rememberSaveable { mutableStateOf(0) }
    if (items.isEmpty()) { Box(modifier); return }
    val i = index.mod(items.size)
    LaunchedEffect(i, items.size) {
        delay(9000)
        index = (i + 1) % items.size
    }
    val t = items[i]
    Box(modifier.onFocusChanged { onFocus(it.hasFocus) }) {
        androidx.compose.animation.Crossfade(t.backdrop, animationSpec = androidx.compose.animation.core.tween(500), label = "hero") { url ->
            if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(posterGradient(t.displayName)))
        }
        Box(Modifier.fillMaxSize().background(heroLeftScrim))
        Box(Modifier.fillMaxSize().background(heroBottomScrim))
        Box(Modifier.fillMaxWidth().height(110.dp).background(topScrim))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 30.dp).widthIn(max = 480.dp)) {
            Text(
                t.displayName, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 32.sp,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val imdb = t.omdb?.imdb
                if (imdb != null) ScorePill("IMDb ${fmtRating(imdb)}", Color(0xFFF5C518), Color.Black)
                else t.rating?.let { RatingBadge(it) }
                Text(
                    listOfNotNull(
                        t.displayYear?.toString(),
                        t.genres.firstOrNull(),
                        if (t.kind == Kind.SERIES) "Série"
                        else t.info?.runtime?.takeIf { it > 0 }?.let { "${it / 60}h${"%02d".format(it % 60)}" },
                    ).joinToString("  ·  "),
                    color = Color(0xFFD5DAE5), fontSize = 13.sp, maxLines = 1,
                )
                t.bestQuality?.let { Tag(it) }
            }
            if (t.overview.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(t.overview, color = Color(0xFFE2E6EE), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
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
                    modifier = Modifier.restoreFocus("hero:details").onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight && items.size > 1) {
                            index = (i + 1) % items.size; true
                        } else false
                    },
                )
            }
        }
        if (items.size > 1) Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.indices.forEach { k ->
                Box(
                    Modifier.size(width = if (k == i) 16.dp else 6.dp, height = 6.dp)
                        .background(if (k == i) Color.White else Color.White.copy(alpha = 0.4f), RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

/** Fileira de capas horizontais (16:9), com o nome discreto sobre a imagem. */
@Composable
private fun LandscapeRow(
    title: String,
    items: List<Title>,
    onClick: (Title) -> Unit,
    subtitle: String? = null,
    tag: String? = null,
) {
    if (items.isEmpty()) return
    Column(Modifier.padding(bottom = 8.dp)) {
        RowHeader(title, subtitle, tag, small = true)
        HorizontalRow {
            LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.key }) { t ->
                    LandscapeCard(t, onClick = { onClick(t) }, focusId = "$title:${t.key}")
                }
            }
        }
    }
}

@Composable
private fun LandscapeCard(t: Title, onClick: () -> Unit, focusId: String) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(196.dp).aspectRatio(16f / 9f).restoreFocus(focusId),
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
                    t.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 9.dp, vertical = 6.dp),
                )
            } else {
                // sem imagem horizontal: capa vertical à esquerda e nome ao lado
                Row(Modifier.fillMaxSize()) {
                    if (t.poster != null) AsyncImage(
                        model = t.poster, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxHeight().aspectRatio(2f / 3f),
                    )
                    Column(Modifier.weight(1f).fillMaxHeight().padding(9.dp), verticalArrangement = Arrangement.Bottom) {
                        Text(t.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
                        t.displayYear?.let { Text("$it", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp) }
                    }
                }
            }
            if (t.bestQuality == "4K") Tag("4K", Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
    }
}

private val heroLeftScrim = androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Bg.copy(alpha = 0.92f), 0.38f to Bg.copy(alpha = 0.55f), 0.7f to Color.Transparent)
private val heroBottomScrim = androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to Bg)
private val topScrim = androidx.compose.ui.graphics.Brush.verticalGradient(0f to Bg.copy(alpha = 0.8f), 1f to Color.Transparent)
private val cardScrim = androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))

/** Destaques do carrossel: títulos com imagem horizontal, bem avaliados e populares. */
private fun featured(state: RepoState, kind: Kind?, minR: Double): List<Title> {
    val pool = when (kind) {
        Kind.MOVIE -> state.movies
        Kind.SERIES -> state.series
        null -> state.movies + state.series
    }.filter { !it.adult && (it.passesMinRating(minR) || it.info == null) }
        .let { all -> all.filter { it.backdrop != null }.ifEmpty { all } }
    val launches = CatalogLogic.launches(pool).sortedByDescending { it.popularity }.take(3)
    val trending = pool.sortedByDescending { it.popularity }.take(8)
    return (launches + trending).distinctBy { it.key }.take(7)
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
                    Column(Modifier.width(if (compact) 196.dp else 250.dp)) {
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
                                    t?.displayName ?: p.label, color = Color.White, fontSize = if (compact) 14.sp else 20.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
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

private fun buildRows(state: RepoState, watch: WatchData, minR: Double, kind: Kind?): List<HomeRow> {
    if (kind != null) return buildKindRows(state, minR, kind)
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

/** Fileiras das páginas de Filmes e de Séries. */
private fun buildKindRows(state: RepoState, minR: Double, kind: Kind): List<HomeRow> {
    val all = (if (kind == Kind.MOVIE) state.movies else state.series).filter { !it.adult }
    val good = { t: Title -> t.passesMinRating(minR) || t.info == null }
    val rows = mutableListOf<HomeRow>()
    fun add(title: String, l: List<Title>) { if (l.size >= 3) rows += HomeRow(title, l.take(30)) }
    val word = if (kind == Kind.MOVIE) "Filmes" else "Séries"
    add("Lançamentos", CatalogLogic.launches(all).filter(good).sortedByDescending { it.popularity })
    add("$word em alta", all.filter { it.popularity > 0 && good(it) }.sortedByDescending { it.popularity })
    if (kind == Kind.SERIES) add("Novelas", all.filter { "Novela" in it.genres }.sortedByDescending { it.added })
    add("Mais bem avaliados", all.filter { it.votes >= (if (kind == Kind.MOVIE) 500 else 200) }.sortedByDescending { it.score })
    add("Adicionados recentemente", all.filter(good).sortedByDescending { it.added })
    val genres = if (kind == Kind.MOVIE)
        listOf("Ação", "Comédia", "Terror", "Ficção científica", "Suspense", "Animação", "Drama", "Romance", "Crime", "Documentário")
    else listOf("Drama", "Comédia", "Crime", "Ação", "Ficção científica", "Animação", "Documentário", "Suspense")
    genres.forEach { g -> add(g, all.filter { g in it.genres && good(it) }.sortedByDescending { it.relevance }) }
    add("Nacionais", all.filter { "Nacionais" in it.themes }.sortedByDescending { it.relevance })
    return rows
}
