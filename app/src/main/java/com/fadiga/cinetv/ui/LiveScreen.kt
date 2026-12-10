package com.fadiga.cinetv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Border
import com.fadiga.cinetv.data.EpgEntry
import com.fadiga.cinetv.data.Http
import com.fadiga.cinetv.data.PLAYER_UA
import com.fadiga.cinetv.data.Title
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Channel
import com.fadiga.cinetv.data.OpenTv
import com.fadiga.cinetv.data.LiveGroups
import com.fadiga.cinetv.data.Region
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.WatchData
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FAVS = "__favs"
private const val ALL = "__all"
private const val ADULT = "__adult"
private const val OPEN = "__open"
private const val OTHER = "__other"
private const val MAIN = "__main"
private const val H24 = "__24h"
private const val INTL = "__intl"
private var lastLiveCat: String = MAIN

@Composable
fun LiveScreen(state: RepoState, watch: WatchData) {
    val app = CineApp.instance
    val ctx = LocalContext.current
    val region = app.prefs.region
    var onlyMyRegion by remember { mutableStateOf(region.isNotBlank()) }
    var cat by remember { mutableStateOf(lastLiveCat) }
    var askPin by remember { mutableStateOf(false) }
    var chooser by remember { mutableStateOf<Pair<List<Channel>, Int>?>(null) }
    var focusedCh by remember { mutableStateOf<Channel?>(null) }
    val firstFr = remember { androidx.compose.ui.focus.FocusRequester() }
    var hidden by remember { mutableStateOf(app.prefs.hiddenLiveCats) }
    var showHidden by remember { mutableStateOf(false) }
    var showIntl by remember { mutableStateOf(false) }
    var showCats by remember { mutableStateOf(false) }
    var catsHadFocus by remember { mutableStateOf(false) }
    val catsFr = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(showCats) { if (showCats) { delay(60); runCatching { catsFr.requestFocus() } } }
    androidx.activity.compose.BackHandler(enabled = showCats) { showCats = false }
    var localGlobo by remember { mutableStateOf(app.prefs.localGlobo) }
    LaunchedEffect(cat) { lastLiveCat = cat }

    val mine = { c: Channel -> !(region.isNotBlank() && c.region != null && c.region != region) }
    val visible = remember(state.stamp, onlyMyRegion, state.adultUnlocked) {
        state.channels.filter { c -> !onlyMyRegion || mine(c) }
    }
    // categorias de outros países e canais 24 horas ficam em seções próprias, fora das listas gerais
    val intlCats = remember(state.liveCats) { state.liveCats.filter { LiveGroups.isForeignCat(it.name) }.map { it.id }.toSet() }
    val h24Cats = remember(state.liveCats) { state.liveCats.filter { LiveGroups.is24hCat(it.name) }.map { it.id }.toSet() }
    val isIntl = { c: Channel -> (c.catIds.isNotEmpty() && c.catIds.all { it in intlCats }) || LiveGroups.isForeignName(c.name) }
    val is24h = { c: Channel -> c.catIds.any { it in h24Cats } || LiveGroups.is24hName(c.name) }
    // canal fica fora das listas gerais se todas as suas categorias estão ocultas
    val shown = remember(visible, hidden, intlCats, h24Cats) {
        visible.filter { c -> !c.adult && !isIntl(c) && !is24h(c) && (c.catIds.isEmpty() || c.catIds.any { it !in hidden }) }
    }
    val h24Channels = remember(visible, h24Cats) { visible.filter { !it.adult && is24h(it) } }
    val intlChannels = remember(visible, intlCats) { visible.filter { !it.adult && isIntl(it) && !is24h(it) } }
    val openChannels = remember(state.stamp, localGlobo) { OpenTv.pick(state.channels, region, localGlobo) }
    val otherRegions = remember(state.stamp) { state.channels.filter { !it.adult && !mine(it) } }
    // grade completa, como numa operadora: abertos, depois os pagos mais assistidos, depois o resto
    val mainChannels = remember(shown, openChannels) {
        (openChannels + LiveGroups.premium(shown) + shown.filter { OpenTv.network(it.name) == null }).distinctBy { it.key }
    }
    val allCats = remember(visible, state.liveCats) {
        val count = visible.filter { !it.adult }.flatMap { it.catIds }.groupingBy { it }.eachCount()
        state.liveCats.filter { it.id !in state.adultLiveCats && (count[it.id] ?: 0) > 0 }.map { it to (count[it.id] ?: 0) }
    }
    val intlCatList = allCats.filter { it.first.id in intlCats && it.first.id !in h24Cats }
    val cats = allCats.filter { it.first.id !in hidden && it.first.id !in intlCats && it.first.id !in h24Cats }
    val hiddenCats = allCats.filter { it.first.id in hidden }
    fun toggleHidden(id: String) {
        hidden = if (id in hidden) hidden - id else hidden + id
        app.prefs.hiddenLiveCats = hidden
        if (id in hidden && cat == id) cat = MAIN
    }
    val list = remember(shown, visible, cat, watch.favs, state.adultUnlocked, openChannels, otherRegions, mainChannels) {
        when (cat) {
            MAIN -> mainChannels
            H24 -> h24Channels
            INTL -> intlChannels
            OPEN -> openChannels
            OTHER -> otherRegions
            FAVS -> state.channels.filter { "live:${it.key}" in watch.favs && !it.adult }
            ALL -> shown
            ADULT -> if (state.adultUnlocked) visible.filter { it.adult } else emptyList()
            else -> visible.filter { cat in it.catIds && !it.adult }
        }
    }

    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(30_000); value = System.currentTimeMillis() }
    }
    val slot = 30 * 60_000L
    val winStart = now - now % slot
    val winLen = 5 * slot
    val previewOn = app.prefs.livePreview

    Row(Modifier.fillMaxSize()) {
        if (showCats) LazyColumn(
            Modifier.width(230.dp).fillMaxHeight()
                .onFocusChanged { if (it.hasFocus) catsHadFocus = true else if (catsHadFocus) { catsHadFocus = false; showCats = false } },
            contentPadding = PaddingValues(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                SideItem(
                    if (onlyMyRegion) "Região: ${Region.states[region] ?: "minha"}" else "Região: todas",
                    null, onlyMyRegion, onClick = { onlyMyRegion = !onlyMyRegion },
                    modifier = Modifier.focusRequester(catsFr),
                )
                Spacer(Modifier.size(8.dp))
            }
            item { SideItem("Grade de canais", mainChannels.size, cat == MAIN, onClick = { cat = MAIN; showCats = false }) }
            item { SideItem("Canais abertos", openChannels.size, cat == OPEN, onClick = { cat = OPEN }) }
            item { SideItem("Favoritos", watch.favs.count { it.startsWith("live:") }, cat == FAVS, onClick = { cat = FAVS }) }
            item {
                Text("CATEGORIAS", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp))
            }
            cats.forEach { (c, n) ->
                item(key = c.id) { SideItem(c.name, n, cat == c.id, onClick = { cat = c.id; showCats = false }, onLongClick = { toggleHidden(c.id) }) }
            }
            if (h24Channels.isNotEmpty()) item {
                SideItem("Canais 24 horas", h24Channels.size, cat == H24, onClick = { cat = H24 })
            }
            if (intlCatList.isNotEmpty()) {
                item {
                    SideItem(
                        if (showIntl) "Esconder internacionais" else "Internacionais (${intlCatList.size})", null, cat == INTL,
                        onClick = { showIntl = !showIntl }, dimmed = true,
                    )
                }
                if (showIntl) intlCatList.forEach { (c, n) ->
                    item(key = "i:" + c.id) { SideItem(c.name, n, cat == c.id, onClick = { cat = c.id }, dimmed = true) }
                }
            }
            if (onlyMyRegion && otherRegions.isNotEmpty()) item {
                SideItem("Outras regiões", otherRegions.size, cat == OTHER, onClick = { cat = OTHER })
            }
            if (hiddenCats.isNotEmpty()) {
                item {
                    SideItem(
                        if (showHidden) "Esconder ocultas" else "Ocultas (${hiddenCats.size})", null, false,
                        onClick = { showHidden = !showHidden }, dimmed = true,
                    )
                }
                if (showHidden) hiddenCats.forEach { (c, n) ->
                    item(key = "h:" + c.id) { SideItem(c.name, n, cat == c.id, onClick = { cat = c.id }, onLongClick = { toggleHidden(c.id) }, dimmed = true) }
                }
            }
            if (state.channels.any { it.adult }) item {
                SideItem("Adultos (PIN)", null, cat == ADULT, onClick = {
                    cat = ADULT
                    if (!state.adultUnlocked) askPin = true
                })
            }
        }

        Column(Modifier.weight(1f).padding(start = if (showCats) 16.dp else 40.dp, end = 40.dp)) {
            // ---- canal focado: programa atual e prévia opcional ----
            NowPanel(focusedCh ?: list.firstOrNull(), now, previewOn)

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) {
                Text(
                    when (cat) {
                        MAIN -> "Grade de canais"; H24 -> "Canais 24 horas"; INTL -> "Internacionais"
                        OPEN -> "Canais abertos"; OTHER -> "Outras regiões"; FAVS -> "Favoritos"; ALL -> "Todos os canais"
                        ADULT -> "Adultos"; else -> allCats.firstOrNull { it.first.id == cat }?.first?.name ?: ""
                    },
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
                Text("   ${list.size} canais", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.width(16.dp))
                TvButton("Categorias", small = true, onClick = { showCats = true })
                if (cat != MAIN) {
                    Spacer(Modifier.width(8.dp))
                    TvButton("Voltar à grade", small = true, onClick = { cat = MAIN })
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (cat.startsWith("__"))
                        "Segure OK num canal para qualidade e favoritos"
                    else "Segure OK na categoria, à esquerda, para ocultá-la",
                    color = Muted, fontSize = 12.sp,
                )
            }
            if (list.isEmpty()) {
                Text(
                    if (cat == ADULT && !state.adultUnlocked) "Conteúdo restrito." else "Nenhum canal aqui.",
                    color = Muted, fontSize = 18.sp, modifier = Modifier.padding(top = 24.dp),
                )
            } else {
                TimeHeader(winStart, winLen, now)
                InitialFocus(firstFr, list.isNotEmpty())
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(top = 2.dp, bottom = 40.dp)) {
                    itemsIndexed(list, key = { _, c -> c.key }) { i, c ->
                        GuideRow(
                            c, number = i + 1, isFav = "live:${c.key}" in watch.favs, showNetwork = cat == OPEN || cat == MAIN,
                            winStart = winStart, winLen = winLen, now = now,
                            onClick = { Actions.playChannels(ctx, list, i) },
                            onLongClick = { chooser = list to i },
                            onFocus = { focusedCh = c },
                            modifier = if (i == 0) Modifier.focusRequester(firstFr) else Modifier,
                        )
                    }
                }
            }
        }
    }

    if (askPin) PinDialog(
        onDismiss = { askPin = false; if (!state.adultUnlocked) cat = ALL },
        onUnlocked = { askPin = false; app.repo.setAdultUnlocked(true) },
    )

    chooser?.let { (chs, idx) ->
        val c = chs[idx]
        Dialog(onDismissRequest = { chooser = null }) {
            Column(Modifier.background(Panel, RoundedCornerShape(16.dp)).padding(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(c.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                c.variants.forEachIndexed { vi, v ->
                    TvButton("Assistir · ${v.label}", onClick = { chooser = null; Actions.playChannels(ctx, chs, idx, vi) })
                }
                if (OpenTv.network(c.name) == "Globo") {
                    val isLocal = localGlobo == c.key
                    TvButton(if (isLocal) "Voltar à Globo automática" else "Usar como minha Globo nos canais abertos", onClick = {
                        localGlobo = if (isLocal) "" else c.key
                        app.prefs.localGlobo = localGlobo
                        chooser = null
                    })
                }
                val favKey = "live:${c.key}"
                TvButton(if (favKey in watch.favs) "Remover dos favoritos" else "★ Adicionar aos favoritos", onClick = {
                    app.watch.toggleFav(favKey); chooser = null
                })
            }
        }
    }
}

private const val CHANNEL_CELL = 250

/** Cache da programação: carregada sob demanda, poucas consultas ao mesmo tempo. */
private object EpgCache {
    val data = mutableStateMapOf<Int, List<EpgEntry>>()
    private val at = HashMap<Int, Long>()
    private val sem = Semaphore(3)

    suspend fun load(id: Int) {
        val t = at[id]
        if (t != null && System.currentTimeMillis() - t < 20 * 60_000L) return
        sem.withPermit {
            if (at[id]?.let { System.currentTimeMillis() - it < 20 * 60_000L } == true) return
            val list = CineApp.instance.repo.epg(id)
            at[id] = System.currentTimeMillis()
            data[id] = list.sortedBy { it.start }
        }
    }
}

private val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault())

@Composable
private fun NowPanel(c: Channel?, now: Long, previewOn: Boolean) {
    val id = c?.variants?.first()?.streamId
    if (id != null) LaunchedEffect(id) { delay(250); EpgCache.load(id) }
    val entries = id?.let { EpgCache.data[it] }.orEmpty()
    val cur = entries.firstOrNull { it.start <= now && it.end > now }
    val nxt = entries.firstOrNull { it.start >= (cur?.end ?: now) }
    Row(Modifier.fillMaxWidth().height(124.dp).padding(top = 8.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            if (c == null) return@Column
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, fontSize = 13.sp, color = Muted, maxLines = 1)
                c.variants.mapNotNull { it.quality }.distinct().forEach { q ->
                    Tag(q, Modifier.padding(start = 8.dp), color = if (q == "4K") Accent else Color(0xFF3A4255))
                }
            }
            Text(
                cur?.title ?: "Sem programação disponível", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (cur != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text("${hhmm.format(Date(cur.start))} – ${hhmm.format(Date(cur.end))}", fontSize = 13.sp, color = Color(0xFFD5DAE5))
                    Spacer(Modifier.width(12.dp))
                    val f = ((now - cur.start).toFloat() / (cur.end - cur.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                    Box(Modifier.width(160.dp).height(4.dp).background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(2.dp))) {
                        Box(Modifier.fillMaxWidth(f).height(4.dp).background(Accent, RoundedCornerShape(2.dp)))
                    }
                    nxt?.let {
                        Spacer(Modifier.width(16.dp))
                        Text("A seguir: ${hhmm.format(Date(it.start))} ${it.title}", fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                cur.desc?.let {
                    Text(it, fontSize = 13.sp, color = Color(0xFFC9CFDB), maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (previewOn && c != null) {
            Spacer(Modifier.width(20.dp))
            LivePreview(c, Modifier.height(124.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black))
        }
    }
}

@Composable
private fun TimeHeader(winStart: Long, winLen: Long, now: Long) {
    Row(Modifier.fillMaxWidth().height(24.dp)) {
        Spacer(Modifier.width(CHANNEL_CELL.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val w = maxWidth
            val slot = 30 * 60_000L
            var t = winStart
            while (t < winStart + winLen) {
                val x = w * ((t - winStart).toFloat() / winLen)
                Text(hhmm.format(Date(t)), fontSize = 13.sp, color = Muted, modifier = Modifier.offset(x = x + 6.dp))
                t += slot
            }
            val nx = w * ((now - winStart).toFloat() / winLen)
            Box(Modifier.offset(x = nx).width(2.dp).fillMaxHeight().background(Accent))
        }
    }
}

/** Linha do guia: canal + programas do período em blocos proporcionais à duração. */
@Composable
private fun GuideRow(
    c: Channel,
    number: Int,
    isFav: Boolean,
    showNetwork: Boolean,
    winStart: Long,
    winLen: Long,
    now: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val id = c.variants.first().streamId
    // carrega a programação só se a linha ficar visível por um instante (rolagem rápida não dispara)
    LaunchedEffect(id) { delay(400); EpgCache.load(id) }
    val entries = EpgCache.data[id].orEmpty().filter { it.end > winStart && it.start < winStart + winLen }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().height(54.dp).restoreFocus("live:${c.key}")
            .onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Panel, contentColor = Color.White,
            focusedContainerColor = Color(0xFF262C3A), focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(CHANNEL_CELL.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$number", fontSize = 13.sp, color = Muted, modifier = Modifier.width(30.dp))
                Box(Modifier.size(width = 56.dp, height = 36.dp).background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(6.dp))) {
                    if (c.icon != null) AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(3.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (c.variants.any { it.quality == "4K" }) Tag("4K", Modifier.padding(start = 6.dp))
                    }
                    val sub = listOfNotNull(if (showNetwork) OpenTv.network(c.name) else null, if (isFav) "Favorito" else null).joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = Muted, maxLines = 1)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(6.dp))) {
                val w = maxWidth
                if (entries.isEmpty()) {
                    Text("Programação indisponível", fontSize = 13.sp, color = Muted, modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
                }
                entries.forEach { e ->
                    val s = maxOf(e.start, winStart)
                    val en = minOf(e.end, winStart + winLen)
                    val x = w * ((s - winStart).toFloat() / winLen)
                    val bw = w * ((en - s).toFloat() / winLen)
                    val live = e.start <= now && e.end > now
                    Box(
                        Modifier.offset(x = x).width(bw).fillMaxHeight().padding(end = 3.dp)
                            .background(if (live) Accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(e.title, fontSize = 13.sp, color = if (live) Color.White else Color(0xFFC9CFDB), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val nx = w * ((now - winStart).toFloat() / winLen)
                Box(Modifier.offset(x = nx).width(2.dp).fillMaxHeight().background(Accent.copy(alpha = 0.8f)))
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** Prévia do canal focado (opcional em Ajustes). Pausa quando o app sai da tela. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun LivePreview(c: Channel, modifier: Modifier) {
    val ctx = LocalContext.current
    val app = CineApp.instance
    val player = remember {
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.client).setUserAgent(PLAYER_UA)))
            .build().apply { volume = 0.6f; playWhenReady = true }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player, lifecycle) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_PAUSE -> player.stop()
                Lifecycle.Event.ON_RESUME -> if (player.mediaItemCount > 0) { player.prepare(); player.play() }
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); player.release() }
    }
    // só toca se o foco ficar no canal por quase 1 s
    LaunchedEffect(c.key) {
        player.stop()
        delay(900)
        val api = app.repo.api ?: return@LaunchedEffect
        val v = c.variants.minByOrNull { Title.qualityRank(it.quality).let { r -> if (it.quality == "4K") 9 else r } } ?: return@LaunchedEffect
        player.setMediaItem(MediaItem.fromUri(api.liveUrl(v.streamId, app.prefs.liveFormat)))
        player.prepare()
        player.play()
    }
    Box(modifier) {
        AndroidView(
            factory = { PlayerView(it).apply { useController = false; this.player = player; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
            modifier = Modifier.fillMaxSize(),
        )
        if (app.repo.api == null) Text("Prévia", color = Muted, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
    }
}
