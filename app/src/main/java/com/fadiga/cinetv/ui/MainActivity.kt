package com.fadiga.cinetv.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
            intent.getStringExtra("tab")?.let { app.prefs.lastTab = it }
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
    var tab by remember { mutableStateOf(Tab.entries.firstOrNull { it.name == app.prefs.lastTab } ?: Tab.LIVE) }
    val state by app.repo.state.collectAsStateWithLifecycle()
    val watch by app.watch.data.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    val tabFr = remember { Tab.entries.associateWith { FocusRequester() } }
    val menuFocused = remember { mutableStateOf(false) }

    if (setup) {
        BackHandler { onExit() }
        SettingsScreen(firstRun = true, onDone = { setup = false; app.repo.start(force = true) })
        return
    }

    BackHandler {
        when {
            stack.isNotEmpty() -> {
                val c = stack.removeAt(stack.lastIndex)
                holder.removeState("details:${c.key}")
                FocusMemory.pending = stack.lastOrNull()?.let { "details:${it.key}" } ?: tab.name
            }
            !menuFocused.value -> runCatching { tabFr.getValue(tab).requestFocus() }
            else -> onExit()
        }
    }

    val top = stack.lastOrNull()
    if (top != null) {
        CompositionLocalProvider(LocalFocusScope provides "details:${top.key}") {
            holder.SaveableStateProvider("details:${top.key}") { DetailsScreen(top, state, watch) }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopMenu(tab, state.message, tabFr, onTab = { if (it != tab) { tab = it; if (it != Tab.SETTINGS) app.prefs.lastTab = it.name } }, onFocus = { menuFocused.value = it })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalFocusScope provides tab.name, LocalRailFocused provides menuFocused) {
                holder.SaveableStateProvider("tab:${tab.name}") {
                    if (state.loading && !state.hasData && tab != Tab.SETTINGS) Loading(state.message.ifBlank { "Conectando ao servidor…" })
                    else when (tab) {
                        Tab.LIVE -> LiveScreen(state, watch)
                        Tab.MOVIES -> CatalogScreen(Kind.MOVIE, state, watch, onOpen = { stack.add(it) })
                        Tab.SERIES -> CatalogScreen(Kind.SERIES, state, watch, onOpen = { stack.add(it) })
                        Tab.SEARCH -> SearchScreen(state, onOpen = { stack.add(it) })
                        Tab.SETTINGS -> SettingsScreen(firstRun = false, onDone = { app.repo.start(force = true) })
                    }
                }
            }
            state.error?.let { err ->
                if (tab != Tab.SETTINGS) Text(
                    err, color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp)
                        .background(Color(0xCCB3261E), RoundedCornerShape(8.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TopMenu(tab: Tab, status: String, fr: Map<Tab, FocusRequester>, onTab: (Tab) -> Unit, onFocus: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(58.dp).padding(start = 28.dp, end = 28.dp, top = 12.dp)
            .onFocusChanged { onFocus(it.hasFocus) }
            // entrar no menu cai sempre na aba atual
            .focusProperties { enter = { fr.getValue(tab) } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("CineTV", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White)
        Text("Lite", fontSize = 20.sp, fontWeight = FontWeight.Light, color = AccentSoft, modifier = Modifier.padding(end = 14.dp))
        Tab.entries.forEach { t ->
            val sel = t == tab
            Surface(
                onClick = { onTab(t) }, modifier = Modifier.focusRequester(fr.getValue(t)),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (sel) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                    contentColor = if (sel) Color.White else Color(0xFFC9CFDB),
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(t.label, fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(status, fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
