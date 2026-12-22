package com.fadiga.cinetv.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import kotlinx.coroutines.delay

/** Ícones que não existem no pacote básico do Material (traçados do Material Design, 24dp). */
object CineIcons {
    private fun icon(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White))
        .build()

    val Movie by lazy {
        icon("movie", "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4h-4z")
    }
    val Tv by lazy {
        icon("tv", "M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 1.99-.9 1.99-2L23 5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z")
    }
    val LiveTv by lazy {
        icon("live", "M21 6h-7.59l3.29-3.29L16 2l-4 4-4-4-.71.71L10.59 6H3c-1.1 0-2 .89-2 2v12c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.11-.9-2-2-2zm0 14H3V8h18v12zM9 10v8l7-4z")
    }
    val Bookmark by lazy {
        icon("bookmark", "M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2z")
    }
    val Tune by lazy {
        icon("tune", "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z")
    }
}

/**
 * Memória de foco: guarda o último item focado em cada tela ("escopo") e o devolve
 * quando o usuário volta para ela (ex.: ao sair dos detalhes de um título).
 */
object FocusMemory {
    val last = HashMap<String, String>()
    var pending by mutableStateOf<String?>(null)
    /** foco inicial do app já foi dado */
    var started = false
}

val LocalFocusScope = staticCompositionLocalOf { "" }

/** Se o menu lateral está com o foco (aí as telas não roubam o foco ao abrir). */
val LocalRailFocused = staticCompositionLocalOf<androidx.compose.runtime.State<Boolean>> { mutableStateOf(false) }

/** Foco inicial de uma tela: só quando o usuário não está no menu nem voltando de outra tela. */
@Composable
fun InitialFocus(fr: FocusRequester, ready: Boolean) {
    val rail = LocalRailFocused.current
    LaunchedEffect(ready) {
        // ao abrir o app, o foco vai para o conteúdo mesmo que o sistema o tenha posto no menu
        val opening = !FocusMemory.started
        if (!ready || (rail.value && !opening) || FocusMemory.pending != null) return@LaunchedEffect
        repeat(12) {
            delay(60)
            if (rail.value && !opening) return@LaunchedEffect
            if (runCatching { fr.requestFocus() }.isSuccess) { FocusMemory.started = true; return@LaunchedEffect }
        }
    }
}

@Composable
fun Modifier.restoreFocus(id: String): Modifier {
    val scope = LocalFocusScope.current
    if (scope.isEmpty()) return this
    val fr = remember { FocusRequester() }
    val pending = FocusMemory.pending
    if (pending == scope && FocusMemory.last[scope] == id) {
        LaunchedEffect(pending, id) {
            delay(80)
            if (runCatching { fr.requestFocus() }.isSuccess) FocusMemory.pending = null
        }
    }
    return this.focusRequester(fr).onFocusChanged { if (it.isFocused) FocusMemory.last[scope] = id }
}

/** Lista vertical: a fileira focada sobe para o topo (como nos apps de streaming). */
@OptIn(ExperimentalFoundationApi::class)
val TopPivotSpec = object : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = tween(220)
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset
}

/** Fileira horizontal: mantém o item visível com folga para ver o próximo. */
@OptIn(ExperimentalFoundationApi::class)
val RowSpec = object : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = tween(180)
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val margin = containerSize * 0.18f
        val leading = offset - margin
        val trailing = offset + size - (containerSize - margin)
        return when {
            leading < 0 -> leading
            trailing > 0 -> trailing
            else -> 0f
        }
    }
}

/** Seleção direta de uma opção (filtros, ajustes). */
@Composable
fun OptionDialog(
    title: String,
    options: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val fr = remember { FocusRequester() }
    val listState = rememberLazyListState((selected - 2).coerceAtLeast(0))
    LaunchedEffect(Unit) { delay(60); runCatching { fr.requestFocus() } }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.background(Panel, RoundedCornerShape(16.dp)).padding(24.dp).widthIn(min = 340.dp, max = 480.dp),
        ) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.heightIn(max = 380.dp), state = listState) {
                itemsIndexed(options) { i, o ->
                    SideItem(
                        o, null, i == selected,
                        onClick = { onPick(i) },
                        modifier = if (i == selected.coerceAtLeast(0)) Modifier.focusRequester(fr) else Modifier,
                    )
                }
            }
        }
    }
}
