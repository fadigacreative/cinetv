package com.fadiga.cinetv.ui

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
fun CatalogScreen(kind: Kind, state: RepoState, watch: WatchData, onOpen: (Title) -> Unit) {
    val repo = CineApp.instance.repo
    val titles = if (kind == Kind.MOVIE) state.movies else state.series
    val cats = if (kind == Kind.MOVIE) state.vodCats else state.seriesCats
    var section by remember(kind) { mutableStateOf(savedSection[kind] ?: Section.All) }
    var filters by remember(kind) { mutableStateOf(savedFilters[kind] ?: Filters()) }
    var askPin by remember { mutableStateOf(false) }
    LaunchedEffect(section, filters) { savedSection[kind] = section; savedFilters[kind] = filters }

    val sections = remember(state.stamp, kind) { CatalogLogic.sections(titles, cats) }
    LaunchedEffect(sections) {
        val want = DemoHooks.section ?: return@LaunchedEffect
        sections.firstOrNull { it.first.label == want }?.let { section = it.first; DemoHooks.section = null }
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

    Row(Modifier.fillMaxSize().padding(start = 32.dp)) {
        // ---- coluna de seções ----
        LazyColumn(
            Modifier.width(250.dp).fillMaxHeight(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            var lastGroup = ""
            sections.forEach { (sec, count) ->
                if (sec.group != lastGroup && sec.group.isNotBlank()) {
                    val g = sec.group
                    item(key = "g:$g") {
                        Text(g.uppercase(), fontSize = 11.sp, color = Muted, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 4.dp))
                    }
                }
                lastGroup = sec.group
                item(key = "s:${sec.group}:${sec.label}") {
                    SideItem(
                        text = if (sec == Section.AdultSec) "🔒 ${sec.label}" else sec.label,
                        count = count.takeIf { it >= 0 },
                        selected = sec == section,
                        onClick = {
                            if (sec == Section.AdultSec && !state.adultUnlocked) askPin = true
                            section = sec
                        },
                    )
                }
            }
        }

        // ---- filtros + grade ----
        Column(Modifier.weight(1f).padding(start = 20.dp, end = 32.dp)) {
            androidx.compose.foundation.lazy.LazyRow(
                Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) { item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton("Ordem: ${filters.sort.label}", small = true, onClick = {
                    filters = filters.copy(sort = Sort.entries[(filters.sort.ordinal + 1) % Sort.entries.size])
                })
                TvButton(
                    "Nota: " + if (filters.minRating == 0.0) "todas" else "${fmtRating(filters.minRating)}+", small = true,
                    selected = filters.minRating > 0,
                    onClick = {
                        val i = MIN_RATINGS.indexOf(filters.minRating)
                        filters = filters.copy(minRating = MIN_RATINGS[(i + 1) % MIN_RATINGS.size])
                    },
                )
                TvButton(
                    "Áudio: " + when (filters.audio) { "DUB" -> "dublado"; "LEG" -> "legendado"; else -> "todos" },
                    small = true, selected = filters.audio != null,
                    onClick = {
                        filters = filters.copy(audio = when (filters.audio) { null -> "DUB"; "DUB" -> "LEG"; else -> null })
                    },
                )
                TvButton(
                    "Qualidade: " + (filters.quality ?: "todas"), small = true, selected = filters.quality != null,
                    onClick = {
                        val qs = listOf(null, "4K", "FHD", "HD")
                        filters = filters.copy(quality = qs[(qs.indexOf(filters.quality) + 1) % qs.size])
                    },
                )
                TvButton(
                    "Década: " + decadeLabel(filters.decade), small = true, selected = filters.decade != null,
                    onClick = { filters = filters.copy(decade = DECADES[(DECADES.indexOf(filters.decade) + 1) % DECADES.size]) },
                )
                } } ; if (filters != Filters()) item { TvButton("Limpar", small = true, onClick = { filters = Filters() }) }
            }
            Row(Modifier.padding(bottom = 4.dp)) {
                Text(section.label, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("   ${shown.size} títulos", fontSize = 14.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))
                if (section == Section.AdultSec && state.adultUnlocked) {
                    Box(Modifier.padding(start = 16.dp)) {
                        TvButton("🔒 Bloquear", small = true, onClick = { repo.setAdultUnlocked(false) })
                    }
                }
            }
            if (shown.isEmpty()) {
                Text(
                    when {
                        section == Section.AdultSec && !state.adultUnlocked -> "Conteúdo restrito. Selecione a seção para digitar o PIN."
                        section == Section.Continue -> "Você ainda não assistiu nada aqui."
                        section == Section.Favorites -> "Sem favoritos ainda. Use ★ na tela do título."
                        else -> "Nenhum título com esses filtros."
                    },
                    color = Muted, modifier = Modifier.padding(top = 24.dp),
                )
            } else {
                val gridState = rememberLazyGridState()
                LaunchedEffect(section, filters) { runCatching { gridState.scrollToItem(0) } }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    state = gridState,
                    contentPadding = PaddingValues(top = 10.dp, bottom = 40.dp, start = 6.dp, end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    items(shown, key = { it.key }) { t ->
                        PosterCard(t, onClick = { onOpen(t) }, width = 150.dp, progress = Actions.progressFor(t, watch))
                    }
                }
            }
        }
    }

    if (askPin) PinDialog(
        onDismiss = { askPin = false; if (!state.adultUnlocked) section = Section.All },
        onUnlocked = { askPin = false; repo.setAdultUnlocked(true) },
    )
}
