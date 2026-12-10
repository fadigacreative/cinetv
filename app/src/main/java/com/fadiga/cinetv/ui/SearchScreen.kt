package com.fadiga.cinetv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.CatalogLogic
import com.fadiga.cinetv.data.RepoState
import com.fadiga.cinetv.data.Title
import kotlinx.coroutines.launch

private var lastQuery = ""
private var lastAi: Pair<String, List<Title>>? = null

@Composable
fun SearchScreen(state: RepoState, onOpen: (Title) -> Unit) {
    val repo = CineApp.instance.repo
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf(DemoHooks.query?.also { DemoHooks.query = null } ?: lastQuery) }
    var ai by remember { mutableStateOf(lastAi) }
    var aiLoading by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    val local = remember(q, state.stamp) { CatalogLogic.search(q, state.movies + state.series) }

    fun askAi() {
        if (q.isBlank()) return
        aiLoading = true; aiError = null
        scope.launch {
            try {
                val r = repo.aiSearch(q)
                ai = r.explanation to r.titles
                lastAi = ai
            } catch (e: Exception) {
                aiError = e.message ?: "Erro na IA"
            } finally {
                aiLoading = false
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it; lastQuery = it; ai = null; lastAi = null },
                singleLine = true,
                placeholder = { androidx.compose.material3.Text("Título, ator… ou peça à IA: \"ficção dos anos 90 com nota alta\"") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (repo.aiAvailable && local.isEmpty()) askAi() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF3A4255),
                    cursorColor = Accent,
                ),
                modifier = Modifier.width(720.dp),
            )
            Spacer(Modifier.width(16.dp))
            if (repo.aiAvailable) TvButton(if (aiLoading) "Pensando…" else "✨ Perguntar à IA", onClick = { askAi() })
        }
        aiError?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp) }
        val aiRes = ai
        val results = aiRes?.second ?: local
        if (aiRes != null && aiRes.first.isNotBlank()) {
            Text("✨ ${aiRes.first}", color = Color(0xFFD5DAE5), fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
        }
        if (q.length >= 2 && results.isEmpty() && !aiLoading) {
            Text(
                if (repo.aiAvailable) "Nada com esse nome. Tente \"Perguntar à IA\"." else "Nada encontrado.",
                color = Muted, modifier = Modifier.padding(top = 16.dp),
            )
        }
        if (q.isBlank()) {
            Text(
                "Dica: use o microfone do controle para falar. Com a IA você pode pedir coisas como " +
                    "\"filmes de alienígenas bem avaliados\", \"comédias leves para ver em família\" ou \"séries parecidas com Dark\".",
                color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 40.dp, start = 6.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(results, key = { it.key }) { t -> PosterCard(t, onClick = { onOpen(t) }, width = 150.dp) }
        }
    }
}
