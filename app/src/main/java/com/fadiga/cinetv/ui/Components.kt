package com.fadiga.cinetv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import coil.compose.AsyncImage
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Card

val Accent = Color(0xFF7C5CFF)
val Bg = Color(0xFF0B0D12)
val Panel = Color(0xFF151923)
val Muted = Color(0xFF9AA3B5)
val Gold = Color(0xFFFFC94D)
val AccentSoft = Color(0xFFB9A8FF)

private val scheme: ColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    background = Bg,
    surface = Panel,
    onSurface = Color.White,
    onBackground = Color.White,
)

@Composable
fun CineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = androidx.compose.material3.darkColorScheme(primary = Accent, background = Bg, surface = Panel),
        ) {
            Box(Modifier.fillMaxSize().background(Bg)) { content() }
        }
    }
}

/** Botão/chip focável no padrão da TV. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    small: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Row(
            Modifier.padding(horizontal = if (small) 16.dp else 22.dp, vertical = if (small) 7.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                androidx.tv.material3.Icon(icon, contentDescription = null, modifier = Modifier.size(if (small) 18.dp else 22.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, fontSize = if (small) 15.sp else 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Item de lista lateral (categorias). */
@Composable
fun SideItem(
    text: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    dimmed: Boolean = false,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus?.invoke() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Accent.copy(alpha = 0.30f) else Color.Transparent,
            contentColor = if (selected) Color.White else if (dimmed) Muted.copy(alpha = 0.6f) else Color(0xFFD5DAE5),
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, modifier = Modifier.weight(1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null && count >= 0) Text("$count", fontSize = 13.sp, color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, color: Color = Accent) {
    Box(
        modifier.background(color.copy(alpha = 0.9f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    ) { Text(text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun Loading(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.CircularProgressIndicator(color = Accent, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text(text, color = Muted, fontSize = 16.sp)
        }
    }
}

private val tmdbSize = Regex("""(image\.tmdb\.org/t/p/)[^/]+/""")

/** Capas hospedadas no TMDB (o endereço vem da própria lista): pede o tamanho que a tela mostra, não o original. */
fun smallPoster(url: String?, big: Boolean = false): String? {
    val hd = CineApp.instance.resources.displayMetrics.widthPixels <= 1400
    val size = if (big) "w342" else if (hd) "w185" else "w342"
    return url?.replace(tmdbSize, "$1$size/")
}

/** Capa simples: imagem, ou o nome quando não há imagem. */
@Composable
fun PosterCard(c: Card, onClick: () -> Unit, modifier: Modifier = Modifier, progress: Float? = null) {
    var failed by remember(c.icon) { mutableStateOf(c.icon == null) }
    Column(Modifier.fillMaxWidth()) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().aspectRatio(2f / 3f),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(containerColor = Panel, focusedContainerColor = Panel, contentColor = Color.White, focusedContentColor = Color.White),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(8.dp)),
            ),
        ) {
            if (failed) Text(
                c.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 5,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(10.dp), textAlign = TextAlign.Center,
            ) else AsyncImage(
                model = smallPoster(c.icon), contentDescription = c.name, contentScale = ContentScale.Crop,
                onError = { failed = true }, modifier = Modifier.fillMaxSize(),
            )
            if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(Accent))
            }
        }
        Text(
            c.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFFD5DAE5),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
