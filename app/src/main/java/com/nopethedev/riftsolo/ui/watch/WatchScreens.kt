package com.nopethedev.riftsolo.ui.watch

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.sync.RiftFeed
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaDetail
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.MediaRow
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import com.nopethedev.riftsolo.ui.components.GeneratedArt
import com.nopethedev.riftsolo.ui.components.Shimmer
import com.nopethedev.riftsolo.ui.components.Spinner
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.LocalTvFocus
import com.nopethedev.riftsolo.ui.tv.TvKeyboard
import com.nopethedev.riftsolo.ui.tv.tvClickableFocus
import com.nopethedev.riftsolo.ui.tv.tvFocus
import kotlinx.coroutines.delay

private val Monitor = Color(0xFF0B0B12)

/** Card tag used by the TV focus memory to return to the same poster after a detail page. */
fun watchCardTag(c: MediaCard) = "watch-card-${c.kind.api}-${c.id}"

@Composable
private fun initialFocus(request: FocusRequester) {
    if (!LocalIsTv.current) return
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { request.requestFocus() }
    }
}

@Composable
fun WatchHomeScreen(state: WatchUiState, actions: WatchActions, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val tv = LocalIsTv.current
    val firstFocus = remember { FocusRequester() }
    initialFocus(firstFocus)
    LazyColumn(
        modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(Color(0xFF1A1238), Rift.Bg), 0f, 520f)) },
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item {
            Row(
                Modifier.statusTop(contentPadding).padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Watch", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Text("Movies and TV via Vidrift", style = MaterialTheme.typography.bodyMedium, color = Rift.Muted)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Rift.Surface2)
                        .tvClickableFocus(RoundedCornerShape(50), tag = "watch-search-btn", register = true) { actions.openSearch() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = Rift.Text, modifier = Modifier.size(if (tv) 24.dp else 20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Search", fontWeight = FontWeight.SemiBold)
                    }
                }
                IconButton(actions.refreshHome) { Icon(Icons.Rounded.Refresh, "Refresh", tint = Rift.Text) }
            }
        }
        val own = ownRows(state.rift)
        itemsIndexed(own, key = { _, r -> r.row.id }) { rowIndex, r ->
            WatchRowView(r.row, tv, firstCardFocus = if (rowIndex == 0) firstFocus else null, onOpen = actions.openDetail, marks = r.marks)
        }
        if (state.homeError != null && state.home.isEmpty()) {
            item { WatchErrorCard(state.homeError.orEmpty(), actions.refreshHome) }
        } else if (state.homeLoading && state.home.isEmpty()) {
            item { WatchHomeSkeleton() }
        } else {
            itemsIndexed(state.home, key = { _, r -> r.id }) { rowIndex, row ->
                WatchRowView(
                    row, tv,
                    firstCardFocus = if (rowIndex == 0 && own.isEmpty()) firstFocus else null,
                    onOpen = actions.openDetail,
                )
            }
            if (state.home.isEmpty() && !state.homeLoading) {
                item { WatchErrorCard("Nothing to show yet. Pull refresh, or check your connection.", actions.refreshHome) }
            }
        }
    }
}

@Composable
private fun Modifier.statusTop(pad: PaddingValues): Modifier = this.padding(top = 0.dp)

@Composable
private fun WatchErrorCard(message: String, retry: () -> Unit) {
    Column(Modifier.padding(20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Rift.Surface).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.SearchOff, null, Modifier.size(44.dp), tint = Rift.Muted)
        Spacer(Modifier.height(10.dp))
        Text("Couldn't load Watch", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Rift.Muted)
        Spacer(Modifier.height(14.dp))
        Button(retry, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) {
            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Try again")
        }
    }
}

@Composable
private fun WatchHomeSkeleton() {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        repeat(3) {
            Column {
                Shimmer(Modifier.padding(start = 20.dp).width(180.dp).height(24.dp))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.padding(start = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(4) { Shimmer(Modifier.width(150.dp).aspectRatio(2f / 3f)) }
                }
            }
        }
    }
}

@Composable
private fun WatchRowView(row: MediaRow, tv: Boolean, firstCardFocus: FocusRequester?, onOpen: (MediaCard) -> Unit, marks: Map<String, CardMark> = emptyMap()) {
    val cardW = if (tv) 200.dp else 142.dp
    Column(Modifier.padding(bottom = 26.dp)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
            Text(row.title, style = if (tv) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            if (row.subtitle.isNotBlank()) Text(row.subtitle, style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(if (tv) 18.dp else 12.dp)) {
            itemsIndexed(row.items, key = { _, c -> "${c.kind.api}-${c.id}" }) { i, card ->
                WatchPosterCard(card, cardW, tv, focus = if (i == 0) firstCardFocus else null, mark = marks["${card.kind.api}-${card.id}"]) { onOpen(card) }
            }
        }
    }
}

@Composable
private fun WatchPosterCard(card: MediaCard, width: Dp, tv: Boolean, focus: FocusRequester?, mark: CardMark? = null, onClick: () -> Unit) {
    Column(
        Modifier.width(width)
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            .tvClickableFocus(RoundedCornerShape(12.dp), tag = watchCardTag(card), register = true) { onClick() }
            .padding(4.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp))) {
            GeneratedArt("watch-${card.kind.api}-${card.id}", Modifier.fillMaxSize())
            if (card.posterUrl != null) {
                AsyncImage(card.posterUrl, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            if (card.kind == MediaKind.TV) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                    Text("TV", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            if (mark?.progress != null) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.White.copy(alpha = 0.28f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(mark.progress).background(Rift.Accent))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(card.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (tv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            mark?.label ?: listOf(card.year, if (card.rating > 0) "★ %.1f".format(card.rating) else "").filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = Rift.Muted, maxLines = 1,
        )
    }
}

@Composable
fun WatchSearchScreen(state: WatchUiState, actions: WatchActions, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val tv = LocalIsTv.current
    val keyboardFocus = remember { FocusRequester() }
    initialFocus(keyboardFocus)
    LazyColumn(
        modifier.fillMaxSize().background(Rift.Bg),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Search movies & TV", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        item {
            if (tv) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Rift.Surface2).padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Search, null, tint = Rift.AccentLight, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                state.query.ifBlank { "Use the remote keyboard below" },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (state.query.isBlank()) Rift.Muted else Rift.Text,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            if (state.searchLoading) { Spacer(Modifier.weight(1f)); Spinner(Modifier.size(20.dp), strokeWidth = 2.dp) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    TvKeyboard(
                        onKey = { actions.query(state.query + it) },
                        onBackspace = { actions.query(state.query.dropLast(1)) },
                        onClear = { actions.query("") },
                        onSearch = actions.submitSearch,
                        focusRequester = keyboardFocus,
                    )
                }
            } else {
                TextField(
                    value = state.query, onValueChange = actions.query,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Movies, shows, actors") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color(0xFF111111)) },
                    trailingIcon = { if (state.searchLoading) androidx.compose.foundation.layout.Box(Modifier.padding(10.dp)) { Spinner(Modifier.size(18.dp), strokeWidth = 2.dp) } },
                    singleLine = true, shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { actions.submitSearch() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                        focusedTextColor = Color(0xFF111111), unfocusedTextColor = Color(0xFF111111),
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = Rift.AccentDark,
                        focusedPlaceholderColor = Color(0xFF555566), unfocusedPlaceholderColor = Color(0xFF555566),
                    ),
                )
            }
        }
        if (state.searchError != null) {
            item { WatchErrorCard(state.searchError.orEmpty()) { actions.submitSearch() } }
        } else if (state.searchLoading && state.searchResults.isEmpty()) {
            items(5) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Shimmer(Modifier.width(74.dp).height(110.dp))
                    Spacer(Modifier.width(14.dp))
                    Column { Shimmer(Modifier.width(220.dp).height(18.dp)); Spacer(Modifier.height(8.dp)); Shimmer(Modifier.width(120.dp).height(12.dp)) }
                }
            }
        } else if (state.searched && state.searchResults.isEmpty() && !state.searchLoading) {
            item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.SearchOff, null, Modifier.size(44.dp), tint = Rift.Muted)
                    Spacer(Modifier.height(10.dp))
                    Text("No results", style = MaterialTheme.typography.titleMedium)
                    Text("Try other words, or check the spelling.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                }
            }
        } else {
            items(state.searchResults, key = { "${it.kind.api}-${it.id}" }) { card ->
                WatchResultRow(card, tv) { actions.openDetail(card) }
            }
        }
    }
}

@Composable
private fun WatchResultRow(card: MediaCard, tv: Boolean, onClick: () -> Unit) {
    val h = if (tv) 132.dp else 100.dp
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
            .tvClickableFocus(RoundedCornerShape(12.dp), tag = watchCardTag(card), register = true) { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.height(h).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))) {
            GeneratedArt("watch-${card.kind.api}-${card.id}", Modifier.fillMaxSize())
            if (card.posterUrl != null) AsyncImage(card.posterUrl, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(card.title, style = if (tv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (card.kind == MediaKind.TV) Icons.Rounded.LiveTv else Icons.Rounded.Movie, null, Modifier.size(16.dp), tint = Rift.AccentLight)
                Spacer(Modifier.width(5.dp))
                Text(
                    listOf(if (card.kind == MediaKind.TV) "TV show" else "Movie", card.year, if (card.rating > 0) "★ %.1f".format(card.rating) else "").filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Rift.Muted,
                )
            }
            if (card.overview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(card.overview, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = Rift.Text.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
fun WatchDetailScreen(state: WatchUiState, actions: WatchActions, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val tv = LocalIsTv.current
    val detail = state.detail
    val playFocus = remember { FocusRequester() }
    initialFocus(playFocus)
    Box(modifier.fillMaxSize().background(Rift.Bg)) {
        if (detail == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (state.detailError != null) {
                    Icon(Icons.Rounded.SearchOff, null, Modifier.size(48.dp), tint = Rift.Muted)
                    Spacer(Modifier.height(12.dp))
                    Text("Couldn't open this title", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(state.detailError.orEmpty(), color = Rift.Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.clip(CircleShape).background(Rift.Surface2).tvClickableFocus(CircleShape) { actions.back() }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("Back") }
                        Button(actions.retryDetail, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) { Text("Try again") }
                    }
                } else Spinner(Modifier.size(38.dp))
            }
            return@Box
        }
        val card = detail.card
        val episodes: List<EpisodeInfo> = state.episodes
        // Your own Rift's Continue Watching decides where Play carries on.
        val resume = state.resumeFor(card.kind, card.id)
        val playTarget: WatchTarget = if (card.kind == MediaKind.TV) {
            val ep = episodes.firstOrNull { resume != null && resume.season == state.season && it.number == resume.episode } ?: episodes.firstOrNull()
            WatchTarget(card.kind, card.id, card.title, state.season, ep?.number ?: 1, ep?.name, card.posterUrl, card.year)
        } else WatchTarget(card.kind, card.id, card.title, posterUrl = card.posterUrl, year = card.year)
        val resuming = resume != null && resume.positionSec > 0 && (card.kind == MediaKind.MOVIE || (resume.season == playTarget.season && resume.episode == playTarget.episode))

        LazyColumn(
            modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth().height(if (tv) 360.dp else 250.dp)) {
                    GeneratedArt("backdrop-${card.kind.api}-${card.id}", Modifier.fillMaxSize())
                    val back = detail.backdropUrl ?: card.backdropUrl
                    if (back != null) AsyncImage(back, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.45f to Color.Transparent, 1f to Rift.Bg)))
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).tvClickableFocus(CircleShape) { actions.back() }.padding(10.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 20.dp).offsetUp(if (tv) 150.dp else 110.dp), verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.width(if (tv) 190.dp else 120.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))) {
                        GeneratedArt("watch-${card.kind.api}-${card.id}", Modifier.fillMaxSize())
                        if (card.posterUrl != null) AsyncImage(card.posterUrl, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
                        Text(card.title, style = if (tv) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            listOf(card.year, if (detail.runtimeMin != null) "${detail.runtimeMin} min" else "", if (card.rating > 0) "★ %.1f".format(card.rating) else "").filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium, color = Rift.Muted,
                        )
                        if (detail.genres.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(detail.genres.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Rift.AccentPale)
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(if (tv) 14.dp else 4.dp))
                    Button(
                        onClick = { actions.play(playTarget) },
                        modifier = Modifier.focusRequester(playFocus),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF111111)),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        val verb = if (resuming) "Resume" else "Play"
                        Text(if (card.kind == MediaKind.TV) "$verb S${state.season} · E${playTarget.episode ?: 1}" else "$verb movie", fontWeight = FontWeight.Bold)
                    }
                    if (state.rift != null) {
                        val title = RiftTitle(card.id, card.kind.api, card.title, posterUrl = card.posterUrl)
                        val listed = state.listed(card.kind, card.id)
                        Spacer(Modifier.height(10.dp))
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val quiet = ButtonDefaults.buttonColors(containerColor = Rift.Surface2, contentColor = Rift.Text)
                            Button({ actions.setListed(title, !listed) }, shape = CircleShape, colors = quiet, modifier = Modifier.tvFocus(CircleShape)) {
                                Icon(if (listed) Icons.Rounded.Check else Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("My List")
                            }
                            if (resume != null) Button({ actions.removeContinue(resume) }, shape = CircleShape, colors = quiet, modifier = Modifier.tvFocus(CircleShape)) {
                                Text("Remove from Continue Watching")
                            }
                        }
                    }
                    if (state.detailError != null) Text(state.detailError.orEmpty(), color = Rift.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                    if (detail.overview.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        Text(detail.overview, style = MaterialTheme.typography.bodyLarge, color = Rift.Text.copy(alpha = 0.86f), lineHeight = if (tv) 30.sp else 22.sp)
                    }
                }
            }
            if (card.kind == MediaKind.TV) {
                item {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp)) {
                        Text("Seasons", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(detail.seasons, key = { it.number }) { s ->
                                FilterChip(
                                    selected = s.number == state.season,
                                    onClick = { actions.selectSeason(s.number) },
                                    modifier = Modifier.tvFocus(RoundedCornerShape(50)),
                                    label = { Text(s.name.ifBlank { "Season ${s.number}" }) },
                                    shape = RoundedCornerShape(50), border = null,
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Rift.Accent, selectedLabelColor = Color.White, containerColor = Rift.Surface2),
                                )
                            }
                        }
                    }
                }
                if (state.episodesError != null) {
                    item {
                        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(state.episodesError.orEmpty(), color = Rift.Muted, modifier = Modifier.weight(1f))
                            Button(actions.retryDetail, shape = CircleShape) { Text("Try again") }
                        }
                    }
                } else if (state.episodesLoading && episodes.isEmpty()) {
                    items(4) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Shimmer(Modifier.width(150.dp).aspectRatio(16f / 9f))
                            Spacer(Modifier.width(14.dp))
                            Column { Shimmer(Modifier.width(200.dp).height(16.dp)); Spacer(Modifier.height(8.dp)); Shimmer(Modifier.width(110.dp).height(12.dp)) }
                        }
                    }
                } else {
                    items(episodes, key = { "${it.season}-${it.number}" }) { ep ->
                        EpisodeRow(ep, tv, playFocus = null) {
                            actions.play(WatchTarget(card.kind, card.id, card.title, ep.season, ep.number, ep.name, card.posterUrl, card.year))
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.offsetUp(y: Dp): Modifier = this.offset(y = -y)

@Composable
private fun EpisodeRow(ep: EpisodeInfo, tv: Boolean, playFocus: FocusRequester?, onClick: () -> Unit) {
    val stillW = if (tv) 190.dp else 132.dp
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp)
            .tvClickableFocus(RoundedCornerShape(12.dp), tag = "watch-ep-${ep.season}-${ep.number}", register = true) { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(stillW).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Rift.Surface2), contentAlignment = Alignment.Center) {
            GeneratedArt("ep-${ep.season}-${ep.number}-${ep.name}", Modifier.fillMaxSize())
            if (ep.stillUrl != null) AsyncImage(ep.stillUrl, ep.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("S${ep.season} · E${ep.number}", style = MaterialTheme.typography.labelLarge, color = Rift.AccentLight)
            Text(ep.name, style = if (tv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ep.overview.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(ep.overview, maxLines = if (tv) 2 else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
            }
            val meta = listOf(ep.airDate, ep.runtime?.let { "$it min" } ?: "").filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = Rift.Muted)
        }
    }
}

/** The progress bar and second line of a Continue Watching card. */
private data class CardMark(val progress: Float?, val label: String?)
private data class OwnRow(val row: MediaRow, val marks: Map<String, CardMark> = emptyMap())

/** The rows from your own Rift, above the VidRift ones. */
private fun ownRows(feed: RiftFeed?): List<OwnRow> {
    if (feed == null) return emptyList()
    fun card(t: RiftTitle) = MediaCard(t.tmdbId, if (t.kind == MediaKind.TV.api) MediaKind.TV else MediaKind.MOVIE, t.title, year = t.year?.toString().orEmpty(), posterUrl = t.posterUrl)
    fun row(id: String, title: String, items: List<RiftTitle>) = MediaRow(id, title, items = items.map(::card).distinctBy { "${it.kind.api}-${it.id}" })
    val marks = feed.continueWatching.associate { t ->
        "${t.kind}-${t.tmdbId}" to CardMark(
            progress = if (t.durationSec > 0 && t.positionSec > 0) (t.positionSec / t.durationSec).toFloat().coerceIn(0.02f, 1f) else null,
            label = if (t.season != null && t.episode != null) "S${t.season} · E${t.episode}" else null,
        )
    }
    return listOf(
        OwnRow(row("rift-continue", "Continue Watching", feed.continueWatching), marks),
        OwnRow(row("rift-list", "My List", feed.myList)),
        OwnRow(row("rift-library", "On your server", feed.library)),
    ).filter { it.row.items.isNotEmpty() }
}
