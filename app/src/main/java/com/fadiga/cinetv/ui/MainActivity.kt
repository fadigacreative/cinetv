package com.fadiga.cinetv.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.fadiga.cinetv.BuildConfig
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Card
import com.fadiga.cinetv.data.Kind

enum class Tab(val label: String) {
    LIVE("TV ao vivo"), MOVIES("Filmes"), SERIES("Séries"), SEARCH("Buscar"), SETTINGS("Ajustes");

    val icon: ImageVector
        get() = when (this) {
            LIVE -> CineIcons.LiveTv
            MOVIES -> CineIcons.Movie
            SERIES -> CineIcons.Tv
            SEARCH -> Icons.Filled.Search
            SETTINGS -> Icons.Filled.Settings
        }
}

/** tela aberta direto pelo teste automático; no uso normal o app abre no menu principal */
private var startTab: Tab? = null

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val app = CineApp.instance
        if (BuildConfig.CI_TEST) {
            // só no pacote de teste automático: login de um servidor de mentira
            intent.getStringExtra("server")?.let { app.prefs.server1 = it; app.prefs.user = "teste"; app.prefs.pass = "teste" }
            startTab = intent.getStringExtra("tab")?.let { t -> Tab.entries.firstOrNull { it.name == t } }
            intent.getStringExtra("query")?.let { lastQuery = it }
        }
        if (app.prefs.configured) app.repo.start()
        setContent { CineTheme { App(onExit = { finish() }) } }
    }

    override fun onResume() {
        super.onResume()
        CineApp.instance.repo.playerOpen.set(false)
    }

    override fun onStop() {
        super.onStop()
        // ao sair do app, bloqueia de novo o conteúdo adulto
        val repo = CineApp.instance.repo
        if (!repo.playerOpen.get()) repo.setAdultUnlocked(false)
    }
}

@Composable
fun App(onExit: () -> Unit) {
    val app = CineApp.instance
    var setup by remember { mutableStateOf(!app.prefs.configured) }
    val stack = remember { mutableStateListOf<Card>() }
    /** null = menu principal */
    var tab by remember { mutableStateOf(startTab) }
    var lastTab by remember { mutableStateOf(Tab.LIVE) }
    var askExit by remember { mutableStateOf(false) }
    val state by app.repo.state.collectAsStateWithLifecycle()
    val watch by app.watch.data.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    val noMenu = remember { mutableStateOf(false) }

    if (setup) {
        BackHandler { onExit() }
        SettingsScreen(firstRun = true, onDone = { setup = false; app.repo.start(force = true) })
        return
    }

    // Voltar: descrição -> capas -> menu principal
    BackHandler {
        val t = tab
        when {
            stack.isNotEmpty() -> {
                val c = stack.removeAt(stack.lastIndex)
                holder.removeState("details:${c.key}")
                FocusMemory.pending = stack.lastOrNull()?.let { "details:${it.key}" } ?: t?.name
            }
            t != null -> {
                holder.removeState("tab:${t.name}")
                FocusMemory.pending = null
                lastTab = t
                tab = null
            }
            else -> askExit = true
        }
    }

    val top = stack.lastOrNull()
    if (top != null) {
        CompositionLocalProvider(LocalFocusScope provides "details:${top.key}") {
            holder.SaveableStateProvider("details:${top.key}") { DetailsScreen(top, state, watch) }
        }
        return
    }

    val current = tab
    if (current == null) {
        Lobby(lastTab, state.error ?: state.message, onOpen = { tab = it })
        if (askExit) ExitDialog(onStay = { askExit = false }, onExit = onExit)
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 36.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(current.icon, contentDescription = null, tint = AccentSoft, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(current.label, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(state.message, fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 20.dp))
            Text("Botão Voltar: menu principal", fontSize = 14.sp, color = Muted)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalFocusScope provides current.name, LocalRailFocused provides noMenu) {
                holder.SaveableStateProvider("tab:${current.name}") {
                    if (state.loading && !state.hasData && current != Tab.SETTINGS) Loading(state.message.ifBlank { "Conectando ao servidor…" })
                    else when (current) {
                        Tab.LIVE -> LiveScreen(state, watch)
                        Tab.MOVIES -> CatalogScreen(Kind.MOVIE, state, watch, onOpen = { stack.add(it) })
                        Tab.SERIES -> CatalogScreen(Kind.SERIES, state, watch, onOpen = { stack.add(it) })
                        Tab.SEARCH -> SearchScreen(state, onOpen = { stack.add(it) })
                        Tab.SETTINGS -> SettingsScreen(firstRun = false, onDone = { app.repo.start(force = true) })
                    }
                }
            }
            state.error?.let { err ->
                if (current != Tab.SETTINGS) Text(
                    err, color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp)
                        .background(Color(0xCCB3261E), RoundedCornerShape(8.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Menu principal: três botões grandes, fáceis de ver de longe; busca e ajustes discretos embaixo. */
@Composable
private fun Lobby(focus: Tab, status: String, onOpen: (Tab) -> Unit) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(12) {
            if (runCatching { fr.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(60)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("O que você quer assistir?", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf(Tab.LIVE, Tab.MOVIES, Tab.SERIES).forEach { t ->
                Surface(
                    onClick = { onOpen(t) },
                    modifier = Modifier.weight(1f).fillMaxHeight().then(if (t == focus) Modifier.focusRequester(fr) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
                    colors = ClickableSurfaceDefaults.colors(containerColor = Panel, contentColor = Color(0xFFD5DAE5), focusedContainerColor = Accent, focusedContentColor = Color.White),
                    border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(5.dp, Color.White), shape = RoundedCornerShape(22.dp))),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                ) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(t.icon, contentDescription = null, modifier = Modifier.size(104.dp))
                        Spacer(Modifier.height(18.dp))
                        Text(t.label, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Tab.SEARCH, Tab.SETTINGS).forEach { t ->
                TvButton(t.label, icon = t.icon, onClick = { onOpen(t) }, modifier = if (t == focus) Modifier.focusRequester(fr) else Modifier)
            }
        }
        Text(status, fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Evita sair do app sem querer. */
@Composable
private fun ExitDialog(onStay: () -> Unit, onExit: () -> Unit) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); runCatching { fr.requestFocus() } }
    Dialog(onDismissRequest = onStay) {
        Column(Modifier.background(Panel, RoundedCornerShape(18.dp)).padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Quer sair do CineTV?", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                TvButton("Continuar aqui", onClick = onStay, modifier = Modifier.focusRequester(fr))
                TvButton("Sair", onClick = onExit)
            }
        }
    }
}
