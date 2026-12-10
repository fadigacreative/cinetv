package com.fadiga.cinetv.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.BuildConfig
import com.fadiga.cinetv.data.Kind
import com.fadiga.cinetv.data.Updater
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import com.fadiga.cinetv.data.Title

/** Parâmetros do modo demonstração (prints automáticos). */
object DemoHooks {
    var tab: Tab? = null
    var section: String? = null
    var open: String? = null
    var query: String? = null
}

sealed class Screen {
    data object Setup : Screen()
    data object Main : Screen()
    data class Details(val title: Title) : Screen()
}

enum class Tab(val label: String) {
    HOME("Início"), MOVIES("Filmes"), SERIES("Séries"), LIVE("TV ao vivo"), SEARCH("Buscar"), SETTINGS("Ajustes")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = CineApp.instance
        val demo = intent.getBooleanExtra("demo", false)
        if (demo) {
            app.repo.startDemo()
            DemoHooks.tab = intent.getStringExtra("tab")?.let { t -> Tab.entries.firstOrNull { it.name == t } }
            DemoHooks.section = intent.getStringExtra("section")
            DemoHooks.open = intent.getStringExtra("open")
            DemoHooks.query = intent.getStringExtra("query")
        } else if (app.prefs.configured) app.repo.start()
        setContent { CineTheme { App(onExit = { finish() }, demo = demo) } }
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
fun App(onExit: () -> Unit, demo: Boolean = false) {
    val app = CineApp.instance
    val stack = remember { mutableStateListOf<Screen>(if (app.prefs.configured || demo) Screen.Main else Screen.Setup) }
    var tab by remember { mutableStateOf(DemoHooks.tab ?: Tab.HOME) }
    val state by app.repo.state.collectAsStateWithLifecycle()
    val watch by app.watch.data.collectAsStateWithLifecycle()
    LaunchedEffect(state.stamp) {
        val name = DemoHooks.open ?: return@LaunchedEffect
        val t = (state.movies + state.series).firstOrNull { it.name == name || it.displayName == name } ?: return@LaunchedEffect
        DemoHooks.open = null
        stack.add(Screen.Details(t))
    }

    fun open(t: Title) { stack.add(Screen.Details(t)) }

    // atualização automática
    val update by Updater.status.collectAsStateWithLifecycle()
    var showUpdate by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!demo) Updater.check() }
    LaunchedEffect(update) {
        if (update is Updater.Status.Available && !Updater.dismissed) showUpdate = true
    }

    BackHandler {
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            stack.last() == Screen.Main && tab != Tab.HOME -> tab = Tab.HOME
            else -> onExit()
        }
    }

    when (val s = stack.last()) {
        Screen.Setup -> SettingsScreen(firstRun = true, onDone = {
            stack.clear(); stack.add(Screen.Main); app.repo.start(force = true)
        })
        is Screen.Details -> DetailsScreen(s.title, state, watch, onOpen = ::open)
        Screen.Main -> Column(Modifier.fillMaxSize()) {
            TopBar(tab, state.enrichDone, state.enrichTotal, state.message) { tab = it }
            Box(Modifier.weight(1f)) {
                when {
                    state.loading && !state.hasData && tab != Tab.SETTINGS -> Loading(state.message.ifBlank { "Carregando…" })
                    else -> when (tab) {
                        Tab.HOME -> HomeScreen(state, watch, onOpen = ::open)
                        Tab.MOVIES -> CatalogScreen(Kind.MOVIE, state, watch, onOpen = ::open)
                        Tab.SERIES -> CatalogScreen(Kind.SERIES, state, watch, onOpen = ::open)
                        Tab.LIVE -> LiveScreen(state, watch)
                        Tab.SEARCH -> SearchScreen(state, onOpen = ::open)
                        Tab.SETTINGS -> SettingsScreen(firstRun = false, onDone = { app.repo.start(force = true); tab = Tab.HOME })
                    }
                }
                state.error?.let { err ->
                    if (tab != Tab.SETTINGS) ErrorBanner(err, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
    if (showUpdate && update !is Updater.Status.Checking && update !is Updater.Status.UpToDate) {
        UpdateDialog(update, onClose = { showUpdate = false })
    }
}

@Composable
private fun UpdateDialog(status: Updater.Status, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.background(Panel, RoundedCornerShape(16.dp)).padding(32.dp).width(520.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Atualização do CineTV", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            when (status) {
                is Updater.Status.Available -> {
                    Text("A versão ${status.version} está disponível (você usa a ${BuildConfig.VERSION_NAME}).", color = Color(0xFFD5DAE5))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("Atualizar agora", modifier = Modifier.focusRequester(fr), onClick = {
                            scope.launch { Updater.downloadAndInstall(ctx, status.url) }
                        })
                        TvButton("Depois", onClick = { Updater.dismissed = true; onClose() })
                    }
                }
                is Updater.Status.Downloading -> Text("Baixando… ${status.percent}%", color = Color(0xFFD5DAE5))
                is Updater.Status.Error -> {
                    Text(status.message, color = Gold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("Tentar de novo", modifier = Modifier.focusRequester(fr), onClick = { scope.launch { Updater.check() } })
                        TvButton("Fechar", onClick = { Updater.dismissed = true; onClose() })
                    }
                }
                else -> {
                    Text("Abrindo o instalador…", color = Color(0xFFD5DAE5))
                    TvButton("Fechar", modifier = Modifier.focusRequester(fr), onClick = onClose)
                }
            }
        }
    }
}

@Composable
private fun TopBar(tab: Tab, done: Int, total: Int, message: String, onTab: (Tab) -> Unit) {
    Row(
        Modifier.padding(start = 48.dp, end = 48.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Cine", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
        Text("TV", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Accent)
        Spacer(Modifier.width(24.dp))
        Tab.entries.forEach { t -> TvButton(t.label, onClick = { onTab(t) }, selected = t == tab, small = true) }
        Spacer(Modifier.weight(1f))
        val status = when {
            total > 0 -> "Organizando catálogo ${done * 100 / total}%"
            message.isNotBlank() -> message
            else -> ""
        }
        if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = Muted)
    }
}

@Composable
private fun ErrorBanner(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontSize = 13.sp,
        modifier = modifier
            .padding(16.dp)
            .background(Color(0xCCB3261E), RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
