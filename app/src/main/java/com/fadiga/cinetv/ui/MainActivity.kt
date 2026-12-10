package com.fadiga.cinetv.ui

import android.os.Bundle
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.focusProperties
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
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
    /** Grade com seções e filtros, aberta a partir de "Categorias" em Filmes/Séries. */
    data class Browse(val kind: Kind, val section: String) : Screen()
}

enum class Tab(val label: String) {
    SEARCH("Buscar"), HOME("Início"), MOVIES("Filmes"), SERIES("Séries"), LIVE("TV ao vivo"),
    MYLIST("Minha lista"), SETTINGS("Ajustes");

    val icon: ImageVector
        get() = when (this) {
            SEARCH -> Icons.Filled.Search
            HOME -> Icons.Filled.Home
            MOVIES -> CineIcons.Movie
            SERIES -> CineIcons.Tv
            LIVE -> CineIcons.LiveTv
            MYLIST -> CineIcons.Bookmark
            SETTINGS -> Icons.Filled.Settings
        }

    /** Abas da barra superior (as demais ficam no menu lateral). */
    val top: Boolean get() = this == HOME || this == MOVIES || this == SERIES || this == LIVE
}

val RailWidth = 64.dp
val TopBarHeight = 64.dp
private val railTabs = listOf(Tab.SEARCH, Tab.HOME, Tab.MYLIST, Tab.SETTINGS)
private val topTabs = Tab.entries.filter { it.top }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // tela cheia: sem relógio, Wi-Fi e bateria por cima (projetor/TV)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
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
        repo.persist()
    }
}

@Composable
fun App(onExit: () -> Unit, demo: Boolean = false) {
    val app = CineApp.instance
    val stack = remember { mutableStateListOf<Screen>(if (app.prefs.configured || demo) Screen.Main else Screen.Setup) }
    var tab by remember { mutableStateOf(DemoHooks.tab ?: Tab.HOME) }
    val state by app.repo.state.collectAsStateWithLifecycle()
    val watch by app.watch.data.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    val railFr = remember { Tab.entries.associateWith { FocusRequester() } }
    val topFr = remember { Tab.entries.associateWith { FocusRequester() } }
    val railState = remember { mutableStateOf(false) }
    var railFocused by railState
    var sideFocused by remember { mutableStateOf(false) }
    var topFocused by remember { mutableStateOf(false) }
    val topBarVisible = remember { mutableStateOf(true) }
    fun focusMenu(t: Tab) {
        runCatching { if (t.top) topFr.getValue(t).requestFocus() else railFr.getValue(t).requestFocus() }
    }

    fun scopeOf(s: Screen): String = when (s) {
        is Screen.Details -> "details:${s.title.key}"
        is Screen.Browse -> "browse:${s.kind}"
        else -> tab.name
    }
    fun open(t: Title) { stack.add(Screen.Details(t)) }
    fun pop() {
        val top = stack.removeAt(stack.lastIndex)
        if (top is Screen.Details) holder.removeState("details:${top.title.key}:${stack.size + 1}")
        if (top is Screen.Browse) holder.removeState("browse:${top.kind}:${stack.size + 1}")
        FocusMemory.pending = scopeOf(stack.last())
    }

    fun browse(k: Kind, section: String) { stack.add(Screen.Browse(k, section)) }
    LaunchedEffect(state.stamp) {
        val sec = DemoHooks.section
        if (sec != null && state.hasData && (tab == Tab.MOVIES || tab == Tab.SERIES) && stack.last() == Screen.Main) {
            DemoHooks.section = null
            browse(if (tab == Tab.MOVIES) Kind.MOVIE else Kind.SERIES, sec)
        }
    }
    LaunchedEffect(state.stamp) {
        val name = DemoHooks.open ?: return@LaunchedEffect
        val t = (state.movies + state.series).firstOrNull { it.name == name || it.displayName == name } ?: return@LaunchedEffect
        DemoHooks.open = null
        stack.add(Screen.Details(t))
    }

    // atualização automática
    val update by Updater.status.collectAsStateWithLifecycle()
    var showUpdate by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!demo) Updater.check() }
    LaunchedEffect(update) {
        if (update is Updater.Status.Available && !Updater.dismissed) showUpdate = true
    }

    BackHandler {
        when {
            stack.size > 1 -> pop()
            stack.last() == Screen.Main && !railFocused -> focusMenu(tab)
            stack.last() == Screen.Main && tab != Tab.HOME -> {
                tab = Tab.HOME
                focusMenu(Tab.HOME)
            }
            else -> onExit()
        }
    }

    when (val s = stack.last()) {
        Screen.Setup -> SettingsScreen(firstRun = true, onDone = {
            stack.clear(); stack.add(Screen.Main); app.repo.start(force = true)
        })
        is Screen.Browse -> CompositionLocalProvider(LocalFocusScope provides "browse:${s.kind}") {
            holder.SaveableStateProvider("browse:${s.kind}:${stack.size}") {
                Box(Modifier.fillMaxSize().padding(start = 16.dp)) {
                    CatalogScreen(s.kind, state, watch, onOpen = ::open, initialSection = s.section)
                }
            }
        }
        is Screen.Details -> CompositionLocalProvider(LocalFocusScope provides "details:${s.title.key}") {
            holder.SaveableStateProvider("details:${s.title.key}:${stack.size}") {
                DetailsScreen(s.title, state, watch, onOpen = ::open)
            }
        }
        Screen.Main -> Box(Modifier.fillMaxSize()) {
            val page = tab == Tab.HOME || tab == Tab.MOVIES || tab == Tab.SERIES
            Box(Modifier.fillMaxSize().padding(start = RailWidth, top = if (page) 0.dp else TopBarHeight)) {
                CompositionLocalProvider(LocalFocusScope provides tab.name, LocalRailFocused provides railState, LocalTopBarVisible provides topBarVisible) {
                    holder.SaveableStateProvider("tab:${tab.name}") {
                        when {
                            state.loading && !state.hasData && tab != Tab.SETTINGS -> Loading(state.message.ifBlank { "Carregando…" })
                            else -> when (tab) {
                                Tab.HOME -> HomeScreen(state, watch, onOpen = ::open)
                                Tab.MOVIES -> HomeScreen(state, watch, onOpen = ::open, kind = Kind.MOVIE, onBrowse = ::browse)
                                Tab.SERIES -> HomeScreen(state, watch, onOpen = ::open, kind = Kind.SERIES, onBrowse = ::browse)
                                Tab.LIVE -> LiveScreen(state, watch)
                                Tab.MYLIST -> MyListScreen(state, watch, onOpen = ::open)
                                Tab.SEARCH -> SearchScreen(state, onOpen = ::open)
                                Tab.SETTINGS -> SettingsScreen(firstRun = false, onDone = { app.repo.start(force = true); tab = Tab.HOME })
                            }
                        }
                    }
                }
                state.error?.let { err ->
                    if (tab != Tab.SETTINGS) ErrorBanner(err, Modifier.align(Alignment.BottomCenter))
                }
            }
            val status = when {
                state.enrichTotal > 0 -> "Organizando catálogo ${state.enrichDone * 100 / state.enrichTotal}%"
                else -> state.message
            }
            if (topBarVisible.value || !page) TopTabs(tab, topFr, Modifier.padding(start = RailWidth), onTab = { tab = it }, onFocus = { topFocused = it; railFocused = it || sideFocused })
            NavRail(tab, status, railFr, onTab = { tab = it }, onFocus = { sideFocused = it; railFocused = it || topFocused })
        }
    }
    if (showUpdate && update !is Updater.Status.Checking && update !is Updater.Status.UpToDate) {
        UpdateDialog(update, onClose = { showUpdate = false })
    }
}

/**
 * Coluna lateral: recolhida mostra só os ícones; com foco, abre por cima do conteúdo com os nomes.
 * Selecionar troca a aba; a seta para a direita volta ao conteúdo.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NavRail(
    tab: Tab,
    status: String,
    requesters: Map<Tab, FocusRequester>,
    onTab: (Tab) -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (expanded) 240.dp else RailWidth, tween(160), label = "rail")
    val bg = if (expanded) Brush.horizontalGradient(0f to Bg, 0.9f to Bg, 1f to Bg.copy(alpha = 0f))
    else Brush.horizontalGradient(listOf(Bg, Bg.copy(alpha = 0.6f)))
    Box(
        Modifier.fillMaxHeight().width(width).background(bg)
            .onFocusChanged { expanded = it.hasFocus; onFocus(it.hasFocus) }
            // entrar no menu cai sempre na aba atual
            .focusProperties { enter = { requesters.getValue(if (tab in railTabs) tab else Tab.HOME) } }
            .focusGroup(),
    ) {
        Column(Modifier.fillMaxSize().padding(vertical = 22.dp, horizontal = 10.dp)) {
            Row(Modifier.height(36.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (expanded) {
                    Text("Cine", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Text("TV", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Accent)
                } else {
                    Text("C", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Accent)
                }
            }
            Spacer(Modifier.weight(1f))
            railTabs.filter { it != Tab.SETTINGS }.forEach { t ->
                RailItem(t, t == tab, expanded, requesters.getValue(t)) { onTab(t) }
            }
            Spacer(Modifier.weight(1f))
            RailItem(Tab.SETTINGS, tab == Tab.SETTINGS, expanded, requesters.getValue(Tab.SETTINGS)) { onTab(Tab.SETTINGS) }
            if (expanded && status.isNotBlank()) {
                Text(status, fontSize = 13.sp, color = Muted, maxLines = 2, modifier = Modifier.padding(start = 12.dp, top = 10.dp))
            }
        }
    }
}

/** Barra superior no estilo dos serviços de streaming: Início, Filmes, Séries e TV ao vivo. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TopTabs(
    tab: Tab,
    requesters: Map<Tab, FocusRequester>,
    modifier: Modifier,
    onTab: (Tab) -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    Row(
        modifier.fillMaxWidth().height(TopBarHeight).padding(start = 40.dp, top = 16.dp)
            .onFocusChanged { onFocus(it.hasFocus) }
            .focusProperties { enter = { requesters.getValue(if (tab.top) tab else Tab.HOME) } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        topTabs.forEach { t ->
            val selected = t == tab
            Surface(
                onClick = { onTab(t) },
                modifier = Modifier.focusRequester(requesters.getValue(t)),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                    contentColor = if (selected) Color.White else Color(0xFFC9CFDB),
                    focusedContainerColor = Color.White,
                    focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
            ) {
                Text(
                    if (t == Tab.HOME) "Página inicial" else t.label,
                    fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun RailItem(t: Tab, selected: Boolean, expanded: Boolean, fr: FocusRequester, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().height(40.dp).focusRequester(fr),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (selected) Color.White else Muted,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(t.icon, contentDescription = t.label, modifier = Modifier.size(20.dp))
                if (expanded) {
                    Spacer(Modifier.width(14.dp))
                    Text(t.label, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
        if (selected) {
            Box(
                Modifier.align(Alignment.CenterStart).offset(x = (-9).dp).width(3.dp).height(20.dp)
                    .background(Accent, RoundedCornerShape(2.dp)),
            )
        }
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
