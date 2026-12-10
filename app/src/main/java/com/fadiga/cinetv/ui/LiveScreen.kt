package com.fadiga.cinetv.ui

import androidx.compose.foundation.background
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
private var lastLiveCat: String = ALL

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
    val epg = remember { mutableStateMapOf<Int, String>() }
    LaunchedEffect(cat) { lastLiveCat = cat }

    val visible = remember(state.stamp, onlyMyRegion, state.adultUnlocked) {
        state.channels.filter { c ->
            !(onlyMyRegion && region.isNotBlank() && c.region != null && c.region != region)
        }
    }
    val cats = remember(visible, state.liveCats) {
        val count = visible.filter { !it.adult }.flatMap { it.catIds }.groupingBy { it }.eachCount()
        state.liveCats.filter { it.id !in state.adultLiveCats && (count[it.id] ?: 0) > 0 }.map { it to (count[it.id] ?: 0) }
    }
    val list = remember(visible, cat, watch.favs, state.adultUnlocked) {
        when (cat) {
            FAVS -> visible.filter { "live:${it.key}" in watch.favs && !it.adult }
            ALL -> visible.filter { !it.adult }
            ADULT -> if (state.adultUnlocked) visible.filter { it.adult } else emptyList()
            else -> visible.filter { cat in it.catIds && !it.adult }
        }
    }

    // EPG do canal focado (com atraso para não sobrecarregar o servidor)
    LaunchedEffect(focusedCh) {
        val ch = focusedCh ?: return@LaunchedEffect
        val v = ch.variants.first()
        if (epg.containsKey(v.streamId)) return@LaunchedEffect
        delay(500)
        val api = app.repo.api ?: return@LaunchedEffect
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val now = System.currentTimeMillis()
        epg[v.streamId] = try {
            api.shortEpg(v.streamId).filter { it.end > now }.take(2).joinToString("\n") {
                "${fmt.format(Date(it.start))}  ${it.title}"
            }
        } catch (e: Exception) { "" }
    }

    Row(Modifier.fillMaxSize().padding(start = 32.dp)) {
        LazyColumn(Modifier.width(260.dp).fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SideItem(
                    if (onlyMyRegion) "📍 Só ${Region.states[region] ?: "minha região"}" else "📍 Todas as regiões",
                    null, onlyMyRegion, onClick = { onlyMyRegion = !onlyMyRegion },
                )
                Spacer(Modifier.size(8.dp))
            }
            item { SideItem("★ Favoritos", watch.favs.count { it.startsWith("live:") }, cat == FAVS, onClick = { cat = FAVS }) }
            item { SideItem("Todos os canais", visible.count { !it.adult }, cat == ALL, onClick = { cat = ALL }) }
            cats.forEach { (c, n) ->
                item(key = c.id) { SideItem(c.name, n, cat == c.id, onClick = { cat = c.id }) }
            }
            if (state.channels.any { it.adult }) item {
                SideItem("🔒 Adultos", null, cat == ADULT, onClick = {
                    cat = ADULT
                    if (!state.adultUnlocked) askPin = true
                })
            }
        }

        Column(Modifier.weight(1f).padding(start = 20.dp, end = 40.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                Text("${list.size} canais", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text("Segure OK para escolher a qualidade · ▲▼ troca de canal no player", color = Muted, fontSize = 12.sp)
            }
            if (list.isEmpty()) {
                Text(
                    if (cat == ADULT && !state.adultUnlocked) "Conteúdo restrito." else "Nenhum canal aqui.",
                    color = Muted, modifier = Modifier.padding(top = 24.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
                itemsIndexed(list, key = { _, c -> c.key }) { i, c ->
                    val fav = "live:${c.key}" in watch.favs
                    Surface(
                        onClick = { Actions.playChannels(ctx, list, i) },
                        onLongClick = { chooser = list to i },
                        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) focusedCh = c },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Panel, contentColor = Color.White,
                            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(width = 72.dp, height = 44.dp).background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(6.dp))) {
                                if (c.icon != null) AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val e = epg[c.variants.first().streamId]
                                if (!e.isNullOrBlank()) Text(e, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (fav) Text("★ ", color = Gold, fontSize = 16.sp)
                            c.variants.mapNotNull { it.quality }.distinct().forEach { q ->
                                Tag(q, Modifier.padding(start = 4.dp), color = if (q == "4K") Accent else Color(0xFF3A4255))
                            }
                        }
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
                    TvButton("▶ ${v.label}", onClick = { chooser = null; Actions.playChannels(ctx, chs, idx, vi) })
                }
                val favKey = "live:${c.key}"
                TvButton(if (favKey in watch.favs) "Remover dos favoritos" else "★ Adicionar aos favoritos", onClick = {
                    app.watch.toggleFav(favKey); chooser = null
                })
            }
        }
    }
}
