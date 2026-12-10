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
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import coil.compose.AsyncImage
import com.fadiga.cinetv.data.Title
import java.util.Locale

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

fun fmtRating(r: Double) = String.format(Locale.US, "%.1f", r)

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
fun RatingBadge(r: Double, modifier: Modifier = Modifier) {
    val color = when {
        r >= 7.5 -> Color(0xFF2ECC71)
        r >= 6.5 -> Gold
        r >= 5.5 -> Color(0xFFFF9F43)
        else -> Color(0xFFE74C3C)
    }
    Box(
        modifier.background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) { Text("★ ${fmtRating(r)}", color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, color: Color = Accent) {
    Box(
        modifier.background(color.copy(alpha = 0.9f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    ) { Text(text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun PosterCard(
    t: Title,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 140.dp,
    progress: Float? = null,
    onFocus: (() -> Unit)? = null,
    focusId: String? = null,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
) {
    Column(if (width == Dp.Unspecified) modifier.fillMaxWidth() else modifier.width(width)) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (focusId != null) Modifier.restoreFocus(focusId) else Modifier)
                .onFocusChanged { if (it.isFocused) onFocus?.invoke() },
            scale = CardDefaults.scale(focusedScale = 1.06f),
            border = CardDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(10.dp)),
            ),
            shape = CardDefaults.shape(RoundedCornerShape(10.dp)),
        ) {
            Box(Modifier.fillMaxSize().background(posterGradient(t.displayName))) {
                Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                    Text(
                        t.displayName, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 4, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
                    )
                    t.displayYear?.let { Text("$it", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp) }
                }
                if (t.poster != null) {
                    AsyncImage(
                        model = t.poster, contentDescription = t.displayName,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                }
                t.rating?.let { RatingBadge(it, Modifier.align(Alignment.TopStart).padding(6.dp)) }
                t.bestQuality?.takeIf { it == "4K" }?.let { Tag(it, Modifier.align(Alignment.TopEnd).padding(6.dp)) }
                if (progress != null) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(Accent))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(t.displayName, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
        Text(
            listOfNotNull(t.displayYear?.toString(), t.genres.firstOrNull()).joinToString(" · "),
            fontSize = 12.sp, color = Muted, maxLines = 1,
        )
    }
}

@Composable
fun TitleRow(
    title: String,
    items: List<Title>,
    onClick: (Title) -> Unit,
    onFocus: (Title) -> Unit = {},
    progressOf: ((Title) -> Float?)? = null,
    subtitle: String? = null,
    tag: String? = null,
    cardWidth: Dp = 140.dp,
) {
    if (items.isEmpty()) return
    Column(Modifier.padding(bottom = 18.dp)) {
        RowHeader(title, subtitle, tag)
        HorizontalRow {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(items, key = { it.key }) { t ->
                    PosterCard(
                        t, onClick = { onClick(t) }, onFocus = { onFocus(t) }, progress = progressOf?.invoke(t),
                        width = cardWidth, focusId = "$title:${t.key}",
                    )
                }
            }
        }
    }
}

/** Aplica a rolagem horizontal suave com folga (ver [RowSpec]). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HorizontalRow(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides RowSpec, content = content,
    )
}

/** Lista vertical em que a fileira focada sobe para o topo. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TopPivot(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides TopPivotSpec, content = content,
    )
}

/** Cabeçalho de fileira: título, selo discreto (ex.: IA) e subtítulo opcional. */
@Composable
fun RowHeader(title: String, subtitle: String? = null, tag: String? = null, small: Boolean = false) {
    Column(Modifier.padding(start = 48.dp, end = 48.dp, bottom = if (small) 2.dp else 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = if (small) 17.sp else 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (tag != null) {
                Spacer(Modifier.width(10.dp))
                AiTag(tag)
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, fontSize = if (small) 13.sp else 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Selo das funções de IA: contorno fino na cor da marca, sem ícones chamativos. */
@Composable
fun AiTag(text: String = "IA") {
    Box(
        Modifier.border(BorderStroke(1.dp, Accent.copy(alpha = 0.7f)), RoundedCornerShape(4.dp))
            .background(Accent.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) { Text(text, color = AccentSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp) }
}

/** Gradientes para texto sobre imagem de fundo. */
val heroScrim = Brush.horizontalGradient(0f to Bg, 0.35f to Bg.copy(alpha = 0.82f), 0.7f to Bg.copy(alpha = 0.15f), 1f to Color.Transparent)
val bottomScrim = Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Bg)

@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier) {
    if (url == null) return
    Box(modifier) {
        AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(), alpha = 0.9f,
        )
        Box(Modifier.fillMaxSize().background(heroScrim))
        Box(Modifier.fillMaxSize().background(bottomScrim))
    }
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

private val posterPalette = listOf(
    Color(0xFF7C5CFF) to Color(0xFF1B1F3B), Color(0xFFE5484D) to Color(0xFF2A1215),
    Color(0xFF12A594) to Color(0xFF0C2420), Color(0xFFF76B15) to Color(0xFF2B1608),
    Color(0xFF3E63DD) to Color(0xFF111A35), Color(0xFFD6409F) to Color(0xFF2A0F22),
    Color(0xFF46A758) to Color(0xFF0F2214), Color(0xFFFFB224) to Color(0xFF2B2108),
)

/** Capa gerada quando o título não tem imagem. */
fun posterGradient(name: String): Brush {
    val (a, b) = posterPalette[(name.hashCode() and 0x7fffffff) % posterPalette.size]
    return Brush.linearGradient(listOf(a.copy(alpha = 0.85f), b))
}
