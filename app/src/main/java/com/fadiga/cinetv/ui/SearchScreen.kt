package com.fadiga.cinetv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Card
import com.fadiga.cinetv.data.Channel
import com.fadiga.cinetv.data.Kind
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.norm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class Found(val q: String, val channels: List<Channel>, val cards: List<Card>)

var lastQuery = ""
private var lastFound: Found? = null

/** Busca pelo nome em canais, filmes e séries. */
@Composable
fun SearchScreen(state: RepoState, onOpen: (Card) -> Unit) {
    val repo = CineApp.instance.repo
    val ctx = LocalContext.current
    var q by remember { mutableStateOf(lastQuery) }
    var found by remember { mutableStateOf(lastFound) }
    LaunchedEffect(q, state.itemStamp) {
        val n = norm(q)
        if (n.length < 2) { found = null; lastFound = null; return@LaunchedEffect }
        delay(350)
        val words = n.split(' ')
        val ch = withContext(Dispatchers.Default) {
            state.channels.asSequence().filter { c -> !c.adult && norm(c.name).let { x -> words.all { it in x } } }.take(12).toList()
        }
        found = Found(n, ch, repo.search(Kind.MOVIE, n) + repo.search(Kind.SERIES, n)).also { lastFound = it }
    }
    val fieldFr = remember { androidx.compose.ui.focus.FocusRequester() }
    InitialFocus(fieldFr, true)
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp)) {
        OutlinedTextField(
            value = q, onValueChange = { q = it; lastQuery = it }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
            placeholder = { androidx.compose.material3.Text("Nome do filme, série ou canal", fontSize = 18.sp) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF3A4255),
                cursorColor = Accent, unfocusedPlaceholderColor = Muted, focusedPlaceholderColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).focusRequester(fieldFr),
        )
        val f = found
        if (f != null && f.cards.isEmpty() && f.channels.isEmpty()) {
            Text(if (state.message.isNotBlank()) "Nada encontrado ainda. ${state.message}" else "Nada encontrado com esse nome.", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
        }
        if (f != null && f.channels.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
            itemsIndexed(f.channels, key = { _, c -> c.key }) { i, c ->
                TvButton(c.name, small = true, icon = CineIcons.LiveTv, onClick = { Actions.playChannels(ctx, f.channels, i) }, modifier = Modifier.restoreFocus("c:${c.key}"))
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(118.dp),
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(f?.cards.orEmpty(), key = { it.key }) { c -> PosterCard(c, onClick = { onOpen(c) }, modifier = Modifier.restoreFocus("s:${c.key}")) }
        }
    }
}
