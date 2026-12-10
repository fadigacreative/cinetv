package com.fadiga.cinetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.CatalogLogic
import com.fadiga.cinetv.data.DECADES
import com.fadiga.cinetv.data.Filters
import com.fadiga.cinetv.data.Kind
import com.fadiga.cinetv.data.MIN_RATINGS
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.Section
import com.fadiga.cinetv.data.Sort
import com.fadiga.cinetv.data.Title
import com.fadiga.cinetv.data.WatchData
import com.fadiga.cinetv.data.applyFilters
import com.fadiga.cinetv.data.decadeLabel

// guarda seção/filtros por aba enquanto o app está aberto
private val savedSection = HashMap<Kind, Section>()
private val savedFilters = HashMap<Kind, Filters>()

@Composable
fun CatalogScreen(kind: Kind, state: RepoState, watch: WatchData, onOpen: (Title) -> Unit, initialSection: String? = null) {
    val repo = CineApp.instance.repo
    val titles = if (kind == Kind.MOVIE) state.movies else state.series
    val cats = if (kind == Kind.MOVIE) state.vodCats else state.seriesCats
    var section by remember(kind) { mutableStateOf(savedSection[kind] ?: Section.All) }
    var filters by remember(kind) { mutableStateOf(savedFilters[kind] ?: Filters()) }
    var askPin by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val firstFr = remember { FocusRequester() }
    var focusGrid by remember { mutableStateOf(false) }
    LaunchedEffect(section, filters) { savedSection[kind] = section; savedFilters[kind] = filters }

    val sections = remember(state.stamp, kind) { CatalogLogic.sections(titles, cats) }
    var initialApplied by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sections) {
        val want = DemoHooks.section ?: initialSection?.takeIf { !initialApplied } ?: return@LaunchedEffect
        sections.firstOrNull { it.first.label == want }?.let {
            section = it.first; DemoHooks.section = null; initialApplied = true
            if (it.first == Section.AdultSec && !state.adultUnlocked) askPin = true
        }
    }
    val shown = remember(state.stamp, section, filters, watch, state.adultUnlocked) {
        if (section == Section.AdultSec && !state.adultUnlocked) emptyList()
        else {
            val (base, defSort) = CatalogLogic.items(section, titles, watch, kind)
            val f = if (filters.sort == Sort.RELEVANCE && defSort != null) filters.copy(sort = defSort) else filters
            if (section == Section.Continue || section == Section.Favorites) {
                val keep = base.applyFilters(f).toSet()
                base.filter { it in keep }
            } else base.applyFilters(f)
        }
    }
    fun changed(toGrid: Boolean) {
        scope.launch { runCatching { gridState.scrollToItem(0) } }
        focusGrid = toGrid
    }
    InitialFocus(firstFr, shown.isNotEmpty())
    LaunchedEffect(shown, focusGrid) {
        if (!focusGrid || shown.isEmpty()) return@LaunchedEffect
        delay(60)
        runCatching { firstFr.requestFocus() }
        focusGrid = false
    }

    Row(Modifier.fillMaxSize()) {
        SectionsDrawer(
            sections, section, state.adultUnlocked,
            onPick = { sec ->
                if (sec == Section.AdultSec && !state.adultUnlocked) askPin = true
                if (sec != section) { section = sec; changed(toGrid = sec != Section.AdultSec || state.adultUnlocked) }
                else focusGrid = true
            },
        )

        Column(Modifier.weight(1f).padding(start = 8.dp, end = 40.dp)) {
            Row(Modifier.padding(top = 26.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(section.label, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                Text("   ${shown.size} títulos", fontSize = 16.sp, color = Muted)
                if (section == Section.AdultSec && state.adultUnlocked) {
                    Box(Modifier.padding(start = 16.dp)) {
                        TvButton("Bloquear", small = true, icon = Icons.Filled.Lock, onClick = { repo.setAdultUnlocked(false) })
                    }
                }
            }
            LazyRow(
                Modifier.padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item { TvButton("Ordenar: ${filters.sort.label}", small = true, icon = CineIcons.Tune, onClick = { dialog = "sort" }, modifier = Modifier.restoreFocus("f:sort")) }
                item {
                    TvButton(
                        "Nota: " + if (filters.minRating == 0.0) "todas" else "${fmtRating(filters.minRating)}+",
                        small = true, selected = filters.minRating > 0, onClick = { dialog = "rating" }, modifier = Modifier.restoreFocus("f:rating"),
                    )
                }
                item {
                    TvButton(
                        "Áudio: " + audioLabel(filters.audio), small = true, selected = filters.audio != null,
                        onClick = { dialog = "audio" }, modifier = Modifier.restoreFocus("f:audio"),
                    )
                }
                item {
                    TvButton(
                        "Qualidade: " + (filters.quality ?: "todas"), small = true, selected = filters.quality != null,
                        onClick = { dialog = "quality" }, modifier = Modifier.restoreFocus("f:quality"),
                    )
                }
                item {
                    TvButton(
                        "Década: " + decadeLabel(filters.decade), small = true, selected = filters.decade != null,
                        onClick = { dialog = "decade" }, modifier = Modifier.restoreFocus("f:decade"),
                    )
                }
                if (filters != Filters()) item {
                    TvButton("Limpar filtros", small = true, icon = Icons.Filled.Close, onClick = { filters = Filters(); changed(false) })
                }
            }
            if (shown.isEmpty()) {
                Text(
                    when {
                        section == Section.AdultSec && !state.adultUnlocked -> "Conteúdo restrito. Selecione a seção para digitar o PIN."
                        section == Section.Continue -> "Você ainda não assistiu nada aqui."
                        section == Section.Favorites -> "Nada na sua lista ainda. Use \"Minha lista\" na tela do título."
                        else -> "Nenhum título com esses filtros."
                    },
                    color = Muted, fontSize = 18.sp, modifier = Modifier.padding(top = 24.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(116.dp),
                    state = gridState,
                    contentPadding = PaddingValues(top = 10.dp, bottom = 40.dp, start = 8.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    itemsIndexed(shown, key = { _, t -> t.key }) { i, t ->
                        PosterCard(
                            t, onClick = { onOpen(t) }, width = Dp.Unspecified, progress = Actions.progressFor(t, watch),
                            focusId = "grid:${t.key}",
                            focusRequester = if (i == 0) firstFr else null,
                        )
                    }
                }
            }
        }
    }

    when (dialog) {
        "sort" -> OptionDialog("Ordenar por", Sort.entries.map { it.label }, filters.sort.ordinal,
            onPick = { filters = filters.copy(sort = Sort.entries[it]); dialog = null; changed(false) }, onDismiss = { dialog = null })
        "rating" -> OptionDialog("Nota mínima", MIN_RATINGS.map { if (it == 0.0) "Todas" else "${fmtRating(it)} ou mais" },
            MIN_RATINGS.indexOf(filters.minRating),
            onPick = { filters = filters.copy(minRating = MIN_RATINGS[it]); dialog = null; changed(false) }, onDismiss = { dialog = null })
        "audio" -> {
            val opts = listOf<String?>(null, "DUB", "LEG")
            OptionDialog("Áudio", opts.map { audioLabel(it).replaceFirstChar { c -> c.uppercase() } }, opts.indexOf(filters.audio),
                onPick = { filters = filters.copy(audio = opts[it]); dialog = null; changed(false) }, onDismiss = { dialog = null })
        }
        "quality" -> {
            val opts = listOf<String?>(null, "4K", "FHD", "HD")
            OptionDialog("Qualidade", opts.map { it ?: "Todas" }, opts.indexOf(filters.quality),
                onPick = { filters = filters.copy(quality = opts[it]); dialog = null; changed(false) }, onDismiss = { dialog = null })
        }
        "decade" -> OptionDialog("Década", DECADES.map { decadeLabel(it) }, DECADES.indexOf(filters.decade),
            onPick = { filters = filters.copy(decade = DECADES[it]); dialog = null; changed(false) }, onDismiss = { dialog = null })
    }

    if (askPin) PinDialog(
        onDismiss = { askPin = false; if (!state.adultUnlocked) section = Section.All },
        onUnlocked = { askPin = false; repo.setAdultUnlocked(true); focusGrid = true },
    )
}

private fun audioLabel(a: String?) = when (a) { "DUB" -> "dublado"; "LEG" -> "legendado"; else -> "todos" }

/**
 * Coluna de seções recolhível: recolhida, mostra só um botão; com foco, abre por cima da grade
 * já no item selecionado. Sair dela (seta para a direita) recolhe.
 */
@Composable
private fun SectionsDrawer(
    sections: List<Pair<Section, Int>>,
    selected: Section,
    adultUnlocked: Boolean,
    onPick: (Section) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val selFr = remember { FocusRequester() }
    Box(
        Modifier.width(64.dp).fillMaxHeight().zIndex(1f)
            .onFocusChanged { if (!it.hasFocus) expanded = false }
            .focusGroup(),
    ) {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier.padding(top = 28.dp, start = 12.dp).size(44.dp)
                .onFocusChanged { if (it.isFocused) expanded = true },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.08f), contentColor = Color.White,
                focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            ),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Seções", modifier = Modifier.size(24.dp))
            }
        }
        if (expanded) {
            // índice do item selecionado na lista (cabeçalhos de grupo contam como itens)
            val rows = remember(sections) {
                val out = mutableListOf<Any>()
                var last = ""
                sections.forEach { (sec, n) ->
                    if (sec.group != last && sec.group.isNotBlank()) out += sec.group
                    last = sec.group
                    out += sec to n
                }
                out
            }
            LaunchedEffect(Unit) {
                val idx = rows.indexOfFirst { it is Pair<*, *> && it.first == selected }.coerceAtLeast(0)
                runCatching { listState.scrollToItem((idx - 3).coerceAtLeast(0)) }
                repeat(10) {
                    delay(40)
                    if (runCatching { selFr.requestFocus() }.isSuccess) return@LaunchedEffect
                }
            }
            Column(
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(300.dp).fillMaxHeight()
                    .background(Brush.horizontalGradient(0f to Bg, 0.94f to Bg, 1f to Panel))
                    .padding(start = 16.dp, end = 12.dp, top = 34.dp),
            ) {
                Text("Seções", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 12.dp))
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(rows.size) { i ->
                        when (val r = rows[i]) {
                            is String -> Text(
                                r.uppercase(), fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                            )
                            is Pair<*, *> -> {
                                val sec = r.first as Section
                                val n = r.second as Int
                                SideItem(
                                    text = if (sec == Section.AdultSec && !adultUnlocked) "${sec.label} (PIN)" else sec.label,
                                    count = n.takeIf { it >= 0 },
                                    selected = sec == selected,
                                    onClick = { onPick(sec) },
                                    modifier = if (sec == selected) Modifier.focusRequester(selFr) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
