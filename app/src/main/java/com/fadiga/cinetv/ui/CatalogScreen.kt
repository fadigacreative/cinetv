package com.fadiga.cinetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Card
import com.fadiga.cinetv.data.Kind
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.WatchData
import kotlinx.coroutines.delay

private const val RECENT = "__recent"
private const val CONT = "__continue"
private const val FAVS = "__favs"
private const val ADULT = "__adult"

private class Loaded(val cat: String, val inputs: List<Any>, val list: List<Card>)

/** última categoria aberta e sua lista: voltar da descrição não recarrega nada */
private val lastLoaded = HashMap<Kind, Loaded>()
private val lastCat = HashMap<Kind, String>()

/** Categorias fixas à esquerda e capas à direita. Só a categoria aberta é lida. */
@Composable
fun CatalogScreen(kind: Kind, state: RepoState, watch: WatchData, onOpen: (Card) -> Unit) {
    val repo = CineApp.instance.repo
    var cat by remember(kind) { mutableStateOf(lastCat[kind] ?: RECENT) }
    var loaded by remember(kind) { mutableStateOf(lastLoaded[kind]?.takeIf { it.cat == cat }) }
    var fetching by remember(kind) { mutableStateOf(false) }
    var askPin by remember { mutableStateOf(false) }
    var focusGrid by remember { mutableStateOf(false) }
    var gridFocused by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val sideState = rememberLazyListState()
    val catFr = remember { FocusRequester() }
    val firstFr = remember { FocusRequester() }

    val all = state.cats(kind)
    val progress = remember(watch.progress, kind) { watch.progress.values.filter { it.kind == kind.prefix }.sortedByDescending { it.at } }
    val favs = remember(watch.favs, kind) { watch.favs.filter { it.startsWith(kind.prefix + ":") }.mapNotNull { it.substringAfter(':').toIntOrNull() } }
    val items = remember(all, progress.isEmpty(), favs.isEmpty(), state.adultUnlocked) {
        buildList {
            if (progress.isNotEmpty()) add(CONT to "Continuar assistindo")
            if (favs.isNotEmpty()) add(FAVS to "Minha lista")
            add(RECENT to "Recentes")
            all.filter { !it.adult }.forEach { add(it.id to it.name) }
            val adult = all.filter { it.adult }
            if (adult.isNotEmpty() && repo.prefs.showAdult) {
                if (state.adultUnlocked) adult.forEach { add(it.id to it.name) } else add(ADULT to "Adultos (PIN)")
            }
        }
    }
    LaunchedEffect(state.adultUnlocked) {
        if (!state.adultUnlocked && all.any { it.id == cat && it.adult }) { cat = RECENT; lastCat[kind] = RECENT }
    }

    val extra: Any = when (cat) { CONT -> progress.map { it.titleStream }; FAVS -> favs; else -> 0 }
    val inputs = listOf(state.itemStamp, state.connected, extra)
    LaunchedEffect(kind, cat, inputs) {
        if (loaded?.cat != cat) loaded = null
        if (loaded?.inputs == inputs) return@LaunchedEffect
        fun done(l: List<Card>) { loaded = Loaded(cat, inputs, l).also { lastLoaded[kind] = it } }
        when (cat) {
            CONT -> done(repo.bySids(kind, progress.map { it.titleStream }))
            FAVS -> done(repo.bySids(kind, favs))
            RECENT -> done(repo.recent(kind))
            else -> {
                val adult = all.any { it.id == cat && it.adult }
                if (loaded == null) {
                    // primeiro o que cabe na tela, depois o resto
                    val first = repo.category(kind, cat, 60, adult)
                    if (first.isNotEmpty()) loaded = Loaded(cat, emptyList(), first)
                    else {
                        fetching = true
                        try { repo.fetchCategory(kind, cat) } finally { fetching = false }
                    }
                }
                done(repo.category(kind, cat, 5000, adult))
            }
        }
    }

    val list = loaded?.list.orEmpty()
    InitialFocus(catFr, items.isNotEmpty())
    LaunchedEffect(focusGrid, loaded) {
        if (!focusGrid || list.isEmpty()) return@LaunchedEffect
        runCatching { gridState.scrollToItem(0) }
        delay(60)
        runCatching { firstFr.requestFocus() }
        focusGrid = false
    }
    BackHandler(enabled = gridFocused) {
        focusGrid = false
        runCatching { catFr.requestFocus() }
    }

    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.width(236.dp).fillMaxHeight(), state = sideState,
            contentPadding = PaddingValues(start = 28.dp, end = 6.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.first }) { i, (id, name) ->
                val sel = id == cat
                SideItem(
                    name, null, sel,
                    onClick = {
                        if (id == ADULT) askPin = true
                        else { cat = id; lastCat[kind] = id; focusGrid = true }
                    },
                    modifier = Modifier.restoreFocus("cat:$id").then(if (sel || (i == 0 && items.none { it.first == cat })) Modifier.focusRequester(catFr) else Modifier),
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 10.dp, end = 28.dp).onFocusChanged { gridFocused = it.hasFocus }) {
            if (list.isEmpty()) {
                val msg = when {
                    loaded == null || fetching -> "Carregando…"
                    cat == RECENT && state.itemStamp == 0L || state.message.isNotBlank() -> "${state.message.ifBlank { "Preparando a lista…" }}\nEnquanto isso, escolha uma categoria ao lado."
                    else -> "Nada nesta categoria."
                }
                Text(msg, color = Muted, fontSize = 17.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 20.dp, start = 10.dp))
            } else Column {
                val name = items.firstOrNull { it.first == cat }?.second.orEmpty()
                Row(Modifier.padding(start = 10.dp, bottom = 2.dp)) {
                    Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                    Text("   ${list.size}", fontSize = 14.sp, color = Muted)
                }
                val frac = remember(progress) { progress.associate { it.titleStream to (if (it.dur > 0) it.pos.toFloat() / it.dur else 0f) } }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(118.dp), state = gridState,
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(list, key = { _, c -> c.key }) { i, c ->
                        PosterCard(
                            c, onClick = { onOpen(c) }, progress = frac[c.sid],
                            modifier = Modifier.restoreFocus("grid:${c.key}").then(if (i == 0) Modifier.focusRequester(firstFr) else Modifier),
                        )
                    }
                }
            }
        }
    }

    if (askPin) PinDialog(onDismiss = { askPin = false }, onUnlocked = {
        askPin = false
        repo.setAdultUnlocked(true)
        all.firstOrNull { it.adult }?.let { cat = it.id; lastCat[kind] = it.id; focusGrid = true }
    })
}
