@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nopethedev.riftsolo.watchui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaDetail
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.watch.Shelf
import com.nopethedev.riftsolo.core.watch.ShelfItem
import com.nopethedev.riftsolo.core.watch.WatchSection
import com.nopethedev.riftsolo.core.watch.WatchUiState
import com.nopethedev.riftsolo.core.watch.shelves
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BrowseActions(
    val open: (MediaCard) -> Unit,
    val play: (MediaCard) -> Unit,
    val toggleList: (MediaCard) -> Unit,
    val removeContinue: (RiftTitle) -> Unit,
    val retry: () -> Unit,
    val peek: suspend (MediaCard) -> MediaDetail?,
)

private val Match = Color(0xFF34D399)

/** The side margin of the page. */
private val Edge = 24.dp

/**
 * A section of Watch as on the website: the rotating banner, then rows of posters that open into 16:9 banners when the
 * remote rests on them (TV) or the mouse points at them (desktop). [header] sits above everything (search box).
 */
@Composable
fun BrowsePage(
    state: WatchUiState,
    section: WatchSection,
    actions: BrowseActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    header: (@Composable () -> Unit)? = null,
    /** TV: start with the banner's Play selected. Off when coming back to a card. */
    autoFocus: Boolean = true,
) {
    val style = LocalWatchStyle.current
    val shelves = remember(state.home, state.rift, state.searchResults, section) { state.shelves(section) }
    val grid = section == WatchSection.MY_LIST || section == WatchSection.SEARCH
    BoxWithConstraints(modifier.fillMaxSize()) {
        val cardW = (maxWidth * 0.135f).coerceIn(106.dp, 210.dp)
        val cardH = cardW * 1.5f
        val heroH = (maxHeight * 0.72f).coerceIn(250.dp, 620.dp)
        // Grid sections are rows of as many cards as fit, keeping room for one to open.
        val perRow = (((maxWidth - Edge * 2 - cardH * (16f / 9f)) / (cardW + 10.dp)).toInt() + 1).coerceAtLeast(2)

        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 32.dp)) {
            if (header != null) item(key = "header") { header() }
            // The banner keeps its place while the catalogue loads; added later, it would land above what's on screen.
            val waiting = !grid && state.home.isEmpty() && state.homeError == null
            if (shelves.hero.isNotEmpty() || waiting) item(key = "hero") {
                if (shelves.hero.isNotEmpty()) Hero(shelves.hero, state, actions, heroH, autoFocus)
                else Box(Modifier.padding(horizontal = Edge).fillMaxWidth().height(heroH).clip(RoundedCornerShape(16.dp)).background(style.surface), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = style.accentLight)
                }
            }
            if (grid) {
                val cards = shelves.rows.firstOrNull()
                if (cards != null) {
                    item(key = "title") { RowTitle(if (section == WatchSection.MY_LIST) "My List" else "Results for “${state.query.trim()}”") }
                    items(cards.items.chunked(perRow).withIndex().toList(), key = { "g-${it.index}" }) { (i, chunk) ->
                        CardRow(Shelf("${cards.id}$i", "", chunk), state, actions, cardW)
                    }
                }
            } else {
                items(shelves.rows, key = { it.id }) { shelf ->
                    Column {
                        RowTitle(shelf.title)
                        CardRow(shelf, state, actions, cardW)
                    }
                }
            }
            val error = if (section == WatchSection.SEARCH) state.searchError else state.homeError.takeIf { section != WatchSection.MY_LIST }
            val loading = if (section == WatchSection.SEARCH) state.searchLoading else state.homeLoading && section != WatchSection.MY_LIST
            if (waiting) Unit // the banner's place shows the spinner
            else if (loading && (section == WatchSection.SEARCH || state.home.isEmpty())) item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = style.accentLight) }
            } else if (error != null) item(key = "error") {
                Column(Modifier.fillMaxWidth().padding(Edge), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(error, color = style.muted, fontSize = 13.sp)
                    Pill("Try again", actions.retry, solid = true)
                }
            } else if (shelves.rows.isEmpty()) {
                val empty = when {
                    section == WatchSection.MY_LIST -> "Nothing in My List yet. Add movies and shows with the + button."
                    section == WatchSection.SEARCH && state.searched -> "No movies or shows match “${state.query.trim()}”."
                    else -> null
                }
                if (empty != null) item(key = "empty") { Text(empty, Modifier.padding(Edge), color = style.muted, fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun RowTitle(title: String) = Text(
    title, Modifier.padding(start = Edge, top = 16.dp, bottom = 8.dp), color = LocalWatchStyle.current.text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
)

/** The featured banner: a rounded card rotating through what's trending, with the text on the left. */
@Composable
private fun Hero(items: List<ShelfItem>, state: WatchUiState, actions: BrowseActions, height: Dp, autoFocus: Boolean) {
    val style = LocalWatchStyle.current
    var index by rememberSaveable { mutableStateOf(0) }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) } // rotating while selected would change what Play plays
    LaunchedEffect(items.size, index, hovered, focused) {
        if (hovered || focused || items.size < 2) return@LaunchedEffect
        delay(9000)
        index = (index + 1) % items.size
    }
    val item = items[index.coerceIn(0, items.lastIndex)]
    val card = item.card
    val detail by produceState<MediaDetail?>(null, card.kind, card.id) { value = null; value = actions.peek(card) }
    val d = detail?.takeIf { it.card.id == card.id }
    val first = remember { FocusRequester() }
    if (style.tv && autoFocus) LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    val shape = RoundedCornerShape(16.dp)

    Box(
        Modifier.padding(horizontal = Edge).fillMaxWidth().height(height).clip(shape).background(style.surface)
            .border(1.dp, Color.White.copy(alpha = 0.1f), shape).hoverable(hover).onFocusChanged { focused = it.hasFocus }.focusGroup(),
    ) {
        Crossfade(d?.backdropUrl ?: card.backdropUrl ?: card.posterUrl, animationSpec = tween(700), label = "hero") { url ->
            AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.88f), 0.5f to Color.Black.copy(alpha = 0.35f), 0.8f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        Column(Modifier.align(Alignment.BottomStart).padding(22.dp).fillMaxWidth(0.55f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (card.kind == MediaKind.TV) "SERIES" else "FILM", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(card.title, color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Facts(card, d)
            val overview = d?.overview?.takeIf { it.isNotBlank() } ?: card.overview
            if (overview.isNotBlank()) Text(overview, color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Play", { actions.play(card) }, Modifier.focusRequester(first), Icons.Rounded.PlayArrow, solid = true, focus = "hero-play")
                Pill("More info", { actions.open(card) }, icon = Icons.Rounded.Info, glass = true, focus = "hero-info")
                val listed = state.listed(card.kind, card.id)
                Pill(null, { actions.toggleList(card) }, icon = if (listed) Icons.Rounded.Check else Icons.Rounded.Add, glass = true, contentDescription = if (listed) "Remove from My List" else "Add to My List", focus = "hero-list")
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(18.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (item.inLibrary) "In your library" else "Trending this week",
                Modifier.glass(CircleShape, 0.14f).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            )
            if (items.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(items.size) { n ->
                    Box(Modifier.clip(CircleShape).clickable { index = n }.padding(vertical = 4.dp)) {
                        Box(Modifier.width(if (n == index) 24.dp else 10.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = if (n == index) 1f else 0.3f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun Facts(card: MediaCard, detail: MediaDetail?) {
    val facts = listOfNotNull(
        detail?.genres?.firstOrNull(), card.year.takeIf { it.isNotBlank() },
        detail?.seasons?.size?.takeIf { it > 0 }?.let { "$it season${if (it > 1) "s" else ""}" },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (card.rating > 0) Text("${(card.rating * 10).toInt()}% match", color = Match, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(facts.joinToString("  •  "), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A row of posters. With a mouse, arrows at the ends scroll it. */
@Composable
private fun CardRow(shelf: Shelf, state: WatchUiState, actions: BrowseActions, cardW: Dp) {
    val style = LocalWatchStyle.current
    val row = rememberLazyListState()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val scope = rememberCoroutineScope()
    // What an opened card says under itself needs room, so rows don't jump as cards open and close.
    Box(Modifier.fillMaxWidth().hoverable(hover)) {
        LazyRow(Modifier.focusGroup(), row, contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shelf.items, key = { "${it.card.kind.api}-${it.card.id}" }) { item -> ExpandingCard(shelf.id, item, state, actions, cardW) }
        }
        if (!style.tv && hovered) {
            fun page(dir: Int) = scope.launch { row.animateScrollToItem((row.firstVisibleItemIndex + dir * (row.layoutInfo.visibleItemsInfo.size - 1).coerceAtLeast(1)).coerceAtLeast(0)) }
            if (row.canScrollBackward) Arrow(Icons.Rounded.ChevronLeft, "Scroll back", Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = cardW * 0.75f - 20.dp)) { page(-1) }
            if (row.canScrollForward) Arrow(Icons.Rounded.ChevronRight, "Scroll on", Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = cardW * 0.75f - 20.dp)) { page(1) }
        }
    }
}

@Composable
private fun Arrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.7f))) { Pill(null, onClick, icon = icon, contentDescription = label) }
}

/**
 * A 2:3 poster that widens in place to a 16:9 banner when selected or pointed at, pushing its neighbours aside, with
 * the facts and overview underneath. Clicking it opens the title.
 */
@Composable
private fun ExpandingCard(rowId: String, item: ShelfItem, state: WatchUiState, actions: BrowseActions, cardW: Dp) {
    val style = LocalWatchStyle.current
    val card = item.card
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val into = remember { BringIntoViewRequester() }
    LaunchedEffect(hovered, focused) {
        if (!hovered && !focused) { expanded = false; return@LaunchedEffect }
        delay(if (focused) 220L else 350L)
        expanded = true
        delay(320) // once it has widened, keep all of it on screen
        into.bringIntoView()
    }
    val detail by produceState<MediaDetail?>(null, expanded, card.id) { if (expanded && value == null) value = actions.peek(card) }
    val cardH = cardW * 1.5f
    val width by animateDpAsState(if (expanded) cardH * (16f / 9f) else cardW, tween(280), label = "card")
    val shape = RoundedCornerShape(8.dp)

    Column(Modifier.width(width).bringIntoViewRequester(into).hoverable(hover)) {
        Box(
            Modifier.fillMaxWidth().height(cardH).then(if (expanded) Modifier.shadow(18.dp, shape) else Modifier).clip(shape).background(style.surface)
                .then(if (focused || expanded) Modifier.border(3.dp, Color.White, shape) else Modifier)
                .then(focusKey("card-$rowId-${card.kind.api}-${card.id}"))
                .onFocusChanged { focused = it.isFocused }
                .clickable(remember { MutableInteractionSource() }, indication = null) { actions.open(card) },
        ) {
            val art = if (expanded) detail?.backdropUrl ?: card.backdropUrl ?: card.posterUrl else card.posterUrl
            if (art == null) Text(card.title, Modifier.align(Alignment.Center).padding(8.dp), color = style.muted, fontSize = 13.sp)
            else AsyncImage(art, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (item.inLibrary) LibraryBadge(Modifier.align(Alignment.TopStart).padding(6.dp))
            if (expanded || item.progress != null || item.label != null) {
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)))).padding(start = 9.dp, end = 9.dp, top = 24.dp, bottom = 9.dp)) {
                    if (expanded) Text(card.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    item.label?.let { Text("$it · ${card.title}", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    item.progress?.let {
                        Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                            Box(Modifier.fillMaxWidth(it).fillMaxHeight().background(style.accent))
                        }
                    }
                }
            }
            if (expanded && !style.tv) {
                Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val listed = state.listed(card.kind, card.id)
                    CardAction(Icons.Rounded.PlayArrow, "Play") { actions.play(card) }
                    CardAction(if (listed) Icons.Rounded.Check else Icons.Rounded.Add, if (listed) "Remove from My List" else "Add to My List") { actions.toggleList(card) }
                    item.resume?.let { r -> CardAction(Icons.Rounded.Close, "Remove from Continue Watching") { actions.removeContinue(r) } }
                }
            }
        }
        // Always the same height, so the rows below stay put.
        Column(Modifier.fillMaxWidth().height(48.dp).padding(top = 7.dp)) {
            if (expanded) {
                Facts(card, detail)
                val overview = detail?.overview?.takeIf { it.isNotBlank() } ?: card.overview
                if (overview.isNotBlank()) Text(overview, color = style.muted, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A round button on an opened card (mouse only). */
@Composable
private fun CardAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(if (hovered) Color.White else Color.Black.copy(alpha = 0.72f))
            .hoverable(hover).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(18.dp), tint = if (hovered) Color.Black else Color.White) }
}
