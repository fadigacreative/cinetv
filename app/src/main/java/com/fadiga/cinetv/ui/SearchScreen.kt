package com.fadiga.cinetv.ui

import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
    // busca fora da thread de interface: com catálogos grandes (e a entrada por voz) a tela não trava
    val index by produceState<List<CatalogLogic.SearchEntry>?>(null, state.stamp) {
        value = withContext(Dispatchers.Default) { CatalogLogic.searchIndex(state.movies + state.series) }
    }
    val local by produceState(emptyList<Title>(), q, index) {
        val idx = index ?: return@produceState
        delay(180)
        value = withContext(Dispatchers.Default) { CatalogLogic.searchIn(q, idx) }
    }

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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp)) {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it; lastQuery = it; ai = null; lastAi = null; aiError = null },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
                placeholder = { androidx.compose.material3.Text("Título, ator ou o que você quer assistir", fontSize = 18.sp) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (repo.aiAvailable && local.isEmpty()) askAi() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF3A4255),
                    cursorColor = Accent, unfocusedPlaceholderColor = Muted, focusedPlaceholderColor = Muted,
                ),
                modifier = Modifier.weight(1f).widthIn(max = 900.dp),
            )
            Spacer(Modifier.width(16.dp))
            if (repo.aiAvailable) TvButton(
                if (aiLoading) "Analisando o catálogo…" else "Busca inteligente",
                selected = ai != null,
                onClick = { if (!aiLoading) askAi() },
            )
        }
        val aiRes = ai
        val results = aiRes?.second ?: local
        when {
            aiLoading -> AiNote("Procurando no seu catálogo os títulos que combinam com o pedido…")
            aiError != null -> Text(aiError!!, color = Color(0xFFFF8A80), fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
            aiRes != null -> AiNote(
                aiRes.first.ifBlank { "Seleção feita pela IA." } + "  ·  ${aiRes.second.size} títulos disponíveis no catálogo",
            )
        }
        if (q.length >= 2 && results.isEmpty() && !aiLoading) {
            Text(
                if (repo.aiAvailable && aiRes == null) "Nada com esse nome. Use a Busca inteligente para descrever o que procura."
                else "Nada encontrado no catálogo.",
                color = Muted, fontSize = 16.sp, modifier = Modifier.padding(top = 16.dp),
            )
        }
        if (q.isBlank()) {
            Text(
                if (repo.aiAvailable) "Digite ou fale pelo microfone do controle. Na Busca inteligente, descreva o que quer ver: " +
                    "\"filmes de alienígenas bem avaliados\", \"comédias leves para ver em família\", \"séries parecidas com Dark\"."
                else "Digite ou fale pelo microfone do controle o nome de um filme, série ou ator.",
                color = Muted, fontSize = 16.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 12.dp).widthIn(max = 1000.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(132.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 40.dp, start = 6.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            items(results, key = { it.key }) { t ->
                PosterCard(t, onClick = { onOpen(t) }, width = androidx.compose.ui.unit.Dp.Unspecified, focusId = "s:${t.key}")
            }
        }
    }
}

/** Faixa discreta com a explicação da IA. */
@Composable
private fun AiNote(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 6.dp)
            .background(Panel, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        AiTag()
        Spacer(Modifier.width(12.dp))
        Text(text, color = Color(0xFFD5DAE5), fontSize = 16.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
