package com.fadiga.cinetv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.fadiga.cinetv.data.Channel
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.Title
import com.fadiga.cinetv.data.WatchData

/** Minha lista: continuar assistindo, favoritos (filmes, séries, canais) e histórico. */
@Composable
fun MyListScreen(state: RepoState, watch: WatchData, onOpen: (Title) -> Unit) {
    val byStream = remember(state.stamp) {
        val m = HashMap<String, Title>()
        state.movies.forEach { t -> t.variants.forEach { m["movie:${it.streamId}"] = t } }
        state.series.forEach { t -> t.variants.forEach { m["series:${it.streamId}"] = t } }
        m
    }
    val continueItems = remember(watch.progress) { watch.progress.values.sortedByDescending { it.at }.take(20) }
    val favMovies = remember(watch.favs, byStream) {
        watch.favs.filter { it.startsWith("movie:") }.mapNotNull { byStream[it] }.filter { !it.adult }.distinct()
    }
    val favSeries = remember(watch.favs, byStream) {
        watch.favs.filter { it.startsWith("series:") }.mapNotNull { byStream[it] }.filter { !it.adult }.distinct()
    }
    val favChannels = remember(watch.favs, state.stamp) {
        state.channels.filter { "live:${it.key}" in watch.favs && !it.adult }
    }
    val history = remember(watch.history, byStream) {
        watch.history.mapNotNull { byStream[it] }.filter { !it.adult }.distinct()
    }
    val empty = continueItems.isEmpty() && favMovies.isEmpty() && favSeries.isEmpty() && favChannels.isEmpty() && history.isEmpty()

    Column(Modifier.fillMaxSize()) {
        Text(
            "Minha lista", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.padding(start = 48.dp, top = 32.dp, bottom = 12.dp),
        )
        if (empty) {
            Text(
                "Os títulos que você favoritar e o que assistir aparecem aqui.",
                color = Muted, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 48.dp),
            )
            return@Column
        }
        val fr = remember { androidx.compose.ui.focus.FocusRequester() }
        InitialFocus(fr, true)
        TopPivot {
            LazyColumn(Modifier.focusRequester(fr).focusGroup(), contentPadding = PaddingValues(bottom = 40.dp)) {
                if (continueItems.isNotEmpty()) item(key = "continue") { ContinueRow(continueItems, byStream) {} }
                if (favMovies.isNotEmpty()) item(key = "movies") { TitleRow("Filmes favoritos", favMovies, onClick = onOpen, cardWidth = 128.dp) }
                if (favSeries.isNotEmpty()) item(key = "series") { TitleRow("Séries favoritas", favSeries, onClick = onOpen, cardWidth = 128.dp) }
                if (favChannels.isNotEmpty()) item(key = "channels") { ChannelRow(favChannels) }
                if (history.isNotEmpty()) item(key = "history") {
                    TitleRow("Assistidos recentemente", history, onClick = onOpen, cardWidth = 128.dp)
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(channels: List<Channel>) {
    val ctx = LocalContext.current
    Column(Modifier.padding(bottom = 18.dp)) {
        RowHeader("Canais favoritos")
        HorizontalRow {
            LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(channels, key = { _, c -> c.key }) { i, c ->
                    Surface(
                        onClick = { Actions.playChannels(ctx, channels, i) },
                        modifier = Modifier.width(220.dp).height(110.dp).restoreFocus("ch:${c.key}"),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                        colors = ClickableSurfaceDefaults.colors(containerColor = Panel, focusedContainerColor = Panel),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(10.dp)),
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                    ) {
                        Box(Modifier.fillMaxSize().padding(14.dp)) {
                            if (c.icon != null) AsyncImage(
                                model = c.icon, contentDescription = null, contentScale = ContentScale.Fit,
                                modifier = Modifier.align(Alignment.TopStart).size(width = 80.dp, height = 44.dp),
                            )
                            Text(
                                c.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                    }
                }
            }
        }
    }
}
