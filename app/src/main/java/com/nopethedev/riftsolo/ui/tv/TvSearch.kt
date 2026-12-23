package com.nopethedev.riftsolo.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.watch.WatchUiState
import com.nopethedev.riftsolo.ui.components.Spinner
import com.nopethedev.riftsolo.ui.theme.Rift

/**
 * Search on the TV, as on Netflix: what's typed and a small keyboard on the left, posters on the right, popular titles
 * until something is typed. It searches as you type.
 */
@Composable
fun TvSearch(state: WatchUiState, open: (MediaCard) -> Unit, query: (String) -> Unit, autoFocus: Boolean) {
    val start = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { start.requestFocus() } }
    val typed = state.query.isNotBlank()
    val popular = remember(state.home) { state.home.flatMap { it.items }.distinctBy { it.kind to it.id }.take(40) }
    val cards = if (typed) state.searchResults else popular

    Row(Modifier.fillMaxSize().background(Rift.Bg).padding(start = 24.dp)) {
        Column(Modifier.width(TV_KEYBOARD_WIDTH).padding(top = 4.dp)) {
            Text(
                state.query.ifEmpty { "Movies and shows" }, Modifier.padding(bottom = 14.dp), color = if (typed) Rift.Text else Rift.Muted,
                fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.StartEllipsis,
            )
            TvKeyboard(
                onKey = { query(state.query + it) }, onBackspace = { query(state.query.dropLast(1)) },
                onClear = { query("") }, focusRequester = start,
            )
        }
        Column(Modifier.weight(1f).padding(start = 24.dp)) {
            Text(
                when {
                    !typed -> "Popular"
                    state.searchLoading -> "Searching…"
                    state.searchError != null -> state.searchError.orEmpty()
                    cards.isEmpty() && state.searched -> "Nothing found"
                    else -> "Results"
                },
                Modifier.padding(start = 8.dp, top = 4.dp, bottom = 6.dp), color = Rift.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
            )
            if (cards.isEmpty() && state.searchLoading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner(Modifier.size(36.dp)) }
            // The padding leaves room for the selected poster to grow.
            else LazyVerticalGrid(
                GridCells.Adaptive(112.dp), contentPadding = PaddingValues(start = 8.dp, end = 24.dp, top = 8.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(cards, key = { "${it.kind.api}-${it.id}" }) { card -> Poster(card) { open(card) } }
            }
        }
    }
}

@Composable
private fun Poster(card: MediaCard, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.aspectRatio(2f / 3f).scale(if (focused) 1.07f else 1f).onFocusChanged { focused = it.isFocused }.clip(shape).background(Rift.Surface)
            .tvClickableFocus(shape, tag = "search-${card.kind.api}-${card.id}", register = true, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (card.posterUrl == null) Text(card.title, Modifier.padding(8.dp), color = Rift.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        else AsyncImage(card.posterUrl, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
