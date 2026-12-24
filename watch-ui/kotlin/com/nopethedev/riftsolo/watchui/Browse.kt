@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nopethedev.riftsolo.watchui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.ui.platform.LocalDensity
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

/** A narrow touch screen (a phone held upright): smaller margins, a poster-shaped banner, and cards that don't widen. */
private val LocalCompact = compositionLocalOf { false }

/** The side margin of the page. */
private val Edge: Dp
    @Composable get() = if (LocalCompact.current) 16.dp else 24.dp

/**
 * A section of Watch as on the website: the rotating banner, then rows of posters that open into 16:9 banners when the
 * remote rests on them (TV) or the mouse points at them (desktop). On a phone the banner is upright and a tap opens the
 * title. [header] sits above everything (search box). [bottomSpace] clears a bar floating over the page.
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
    bottomSpace: Dp = 32.dp,
) {
    val style = LocalWatchStyle.current
    val shelves = remember(state.home, state.picks, state.rift, state.searchResults, section) { state.shelves(section) }
    val grid = section == WatchSection.MY_LIST || section == WatchSection.SEARCH
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp && !style.tv
        val edge = if (compact) 16.dp else 24.dp
        // A phone's rows show three posters and the edge of a fourth; its grids are three across.
        val cardW = if (!compact) (maxWidth * 0.135f).coerceIn(106.dp, 210.dp) else if (grid) (maxWidth - edge * 2 - 20.dp) / 3 else (maxWidth - edge - 30.dp) / 3.3f
        val cardH = cardW * 1.5f
        val heroH = if (compact) (maxHeight * 0.68f).coerceIn(320.dp, 540.dp) else if (style.tv) (maxHeight * 0.74f).coerceIn(260.dp, 520.dp) else (maxHeight * 0.72f).coerceIn(250.dp, 620.dp)
        // Grid sections are rows of as many cards as fit, keeping room for one to open.
        val perRow = if (compact) 3 else (((maxWidth - edge * 2 - cardH * (16f / 9f)) / (cardW + 10.dp)).toInt() + 1).coerceAtLeast(2)

        // A TV moves a whole row at a time: the selected row goes to the top, and the banner is always shown whole.
        val scope = rememberCoroutineScope()
        val pageSpec = LocalBringIntoViewSpec.current
        val inset = with(LocalDensity.current) { 4.dp.roundToPx() }
        fun rowModifier(index: Int): Modifier = if (!style.tv) Modifier else Modifier.onFocusChanged {
            if (it.hasFocus) scope.launch { listState.animateScrollToItem(index, if (index == 0) 0 else -inset) }
        }
        val top = if (header != null) 1 else 0
        val heroShown = shelves.hero.isNotEmpty() || (!grid && state.home.isEmpty() && state.homeError == null)
        val firstRow = top + if (heroShown) 1 else 0

        CompositionLocalProvider(LocalCompact provides compact, LocalBringIntoViewSpec provides if (style.tv) StillSpec else pageSpec) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = if (style.tv) maxHeight * 0.6f else bottomSpace)) {
            if (header != null) item(key = "header") { header() }
            // The banner keeps its place while the catalogue loads; added later, it would land above what's on screen.
            val waiting = !grid && state.home.isEmpty() && state.homeError == null
            if (shelves.hero.isNotEmpty() || waiting) item(key = "hero") {
                if (shelves.hero.isNotEmpty()) Box(rowModifier(top)) { Hero(shelves.hero, state, actions, heroH, autoFocus) }
                else Box(Modifier.padding(horizontal = edge).fillMaxWidth().height(heroH).clip(RoundedCornerShape(16.dp)).background(style.surface), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = style.accentLight)
                }
            }
            if (grid) {
                val cards = shelves.rows.firstOrNull()
                if (cards != null) {
                    item(key = "title") { RowTitle(if (section == WatchSection.MY_LIST) "My List" else "Results for “${state.query.trim()}”") }
                    items(cards.items.chunked(perRow).withIndex().toList(), key = { "g-${it.index}" }) { (i, chunk) ->
                        Box(rowModifier(firstRow + 1 + i).padding(bottom = if (compact) 10.dp else 0.dp)) { CardRow(Shelf("${cards.id}$i", "", chunk), state, actions, cardW) }
                    }
                }
            } else {
                itemsIndexed(shelves.rows, key = { _, it -> it.id }) { i, shelf ->
                    Column(rowModifier(firstRow + i).padding(bottom = if (compact) 4.dp else 0.dp)) {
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
                Column(Modifier.fillMaxWidth().padding(edge), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(error, color = style.muted, fontSize = 13.sp)
                    Pill("Try again", actions.retry, solid = true)
                }
            } else if (shelves.rows.isEmpty()) {
                val empty = when {
                    section == WatchSection.MY_LIST -> "Nothing in My List yet. Add movies and shows with the + button."
                    section == WatchSection.SEARCH && state.searched -> "No movies or shows match “${state.query.trim()}”."
                    else -> null
                }
                if (empty != null) item(key = "empty") { Text(empty, Modifier.padding(edge), color = style.muted, fontSize = 14.sp) }
            }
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
        if (style.tv || hovered || focused || items.size < 2) return@LaunchedEffect
        delay(9000)
        index = (index + 1) % items.size
    }
    val item = items[if (style.tv) 0 else index.coerceIn(0, items.lastIndex)]
    val card = item.card
    val detail by produceState<MediaDetail?>(null, card.kind, card.id) { value = null; value = actions.peek(card) }
    val d = detail?.takeIf { it.card.id == card.id }
    val first = remember { FocusRequester() }
    if (style.tv && autoFocus) LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    val shape = RoundedCornerShape(16.dp)
    if (LocalCompact.current) {
        UprightHero(items, index, { index = it }, d, state, actions, height)
        return
    }
    if (style.tv) {
        TvHero(card, d, actions, height, first)
        return
    }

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
            TitleArt(card.title, d?.logoUrl, 80.dp, 320.dp, 30.sp, pending = d == null)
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

/** The banner on a TV: edge to edge and fading into the page, with the title's own logo. It holds still. */
@Composable
private fun TvHero(card: MediaCard, detail: MediaDetail?, actions: BrowseActions, height: Dp, first: FocusRequester) {
    val style = LocalWatchStyle.current
    Box(Modifier.fillMaxWidth().height(height).focusGroup()) {
        AsyncImage(detail?.backdropUrl ?: card.backdropUrl ?: card.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to style.bg.copy(alpha = 0.94f), 0.35f to style.bg.copy(alpha = 0.6f), 0.65f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to style.bg)))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 14.dp).fillMaxWidth(0.46f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TitleArt(card.title, detail?.logoUrl, 84.dp, 300.dp, 34.sp, pending = detail == null)
            Facts(card, detail)
            val overview = detail?.overview?.takeIf { it.isNotBlank() } ?: card.overview
            if (overview.isNotBlank()) Text(overview, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Play", { actions.play(card) }, Modifier.focusRequester(first), Icons.Rounded.PlayArrow, solid = true, focus = "hero-play")
                Pill("More info", { actions.open(card) }, icon = Icons.Rounded.Info, glass = true, focus = "hero-info")
            }
        }
    }
}

/** The banner on a phone: the poster, with the title and buttons centred under it. */
@Composable
private fun UprightHero(items: List<ShelfItem>, index: Int, select: (Int) -> Unit, detail: MediaDetail?, state: WatchUiState, actions: BrowseActions, height: Dp) {
    val style = LocalWatchStyle.current
    val item = items[index.coerceIn(0, items.lastIndex)]
    val card = item.card
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.padding(horizontal = Edge).fillMaxWidth().height(height).clip(shape).background(style.surface).border(1.dp, Color.White.copy(alpha = 0.12f), shape).clickable { actions.open(card) }) {
        Crossfade(card.posterUrl ?: detail?.backdropUrl ?: card.backdropUrl, animationSpec = tween(700), label = "hero") { url ->
            AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 0.75f to Color.Black.copy(alpha = 0.72f), 1f to Color.Black.copy(alpha = 0.95f))))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            TitleArt(card.title, detail?.logoUrl, 72.dp, 260.dp, 26.sp, centered = true, pending = detail == null)
            Facts(card, detail)
            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Play", { actions.play(card) }, icon = Icons.Rounded.PlayArrow, solid = true)
                Pill("More info", { actions.open(card) }, icon = Icons.Rounded.Info, glass = true)
                val listed = state.listed(card.kind, card.id)
                Pill(null, { actions.toggleList(card) }, icon = if (listed) Icons.Rounded.Check else Icons.Rounded.Add, glass = true, contentDescription = if (listed) "Remove from My List" else "Add to My List")
            }
            if (items.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(items.size) { n ->
                    Box(Modifier.clip(CircleShape).clickable { select(n) }.padding(vertical = 4.dp)) {
                        Box(Modifier.width(if (n == index) 22.dp else 10.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = if (n == index) 1f else 0.3f)))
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
    Text(facts.joinToString("  •  "), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        PinnedRow(style.tv, Edge) {
            LazyRow(Modifier.focusGroup(), row, contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shelf.items, key = { "${it.card.kind.api}-${it.card.id}" }) { item -> ExpandingCard(shelf.id, item, state, actions, cardW) }
            }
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
    val compact = LocalCompact.current
    LaunchedEffect(hovered, focused) {
        if (compact || (!hovered && !focused)) { expanded = false; return@LaunchedEffect }
        delay(if (style.tv) 550L else if (focused) 220L else 350L)
        expanded = true
        delay(320) // once it has widened, keep all of it on screen
        into.bringIntoView()
    }
    val detail by produceState<MediaDetail?>(null, expanded, card.id) { if (expanded && value == null) value = actions.peek(card) }
    val cardH = cardW * 1.5f
    val width by animateDpAsState(if (expanded) cardH * (16f / 9f) else cardW, if (style.tv && !expanded) snap() else tween(280), label = "card")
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
                    if (expanded) TitleArt(card.title, detail?.logoUrl, cardH * 0.38f, cardH * 1.3f, 18.sp, Modifier.padding(bottom = 4.dp), pending = detail == null)
                    item.label?.let { Text(if (expanded) it else "$it · ${card.title}", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
        if (!compact) Column(Modifier.fillMaxWidth().height(48.dp).padding(top = 7.dp)) {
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
