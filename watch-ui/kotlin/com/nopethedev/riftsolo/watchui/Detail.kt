package com.nopethedev.riftsolo.watchui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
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
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaDetail
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import com.nopethedev.riftsolo.core.watch.WatchUiState
import kotlinx.coroutines.delay

class DetailActions(
    val back: () -> Unit,
    val play: (WatchTarget) -> Unit,
    val selectSeason: (Int) -> Unit,
    val setListed: (RiftTitle, Boolean) -> Unit,
    val removeContinue: (RiftTitle) -> Unit,
    val retry: () -> Unit,
)

/**
 * A movie or show's own page: the backdrop with Play over it, then seasons and episodes. On a phone the text sits under
 * the picture instead, and [topInset] keeps Back clear of the status bar.
 */
@Composable
fun DetailPage(state: WatchUiState, actions: DetailActions, modifier: Modifier = Modifier, topInset: Dp = 0.dp) {
    val style = LocalWatchStyle.current
    val detail = state.detail
    val playFocus = remember { FocusRequester() }
    Box(modifier.fillMaxSize().background(style.bg)) {
        if (detail == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                if (state.detailError != null) {
                    Text("Couldn't open this title", color = style.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(state.detailError.orEmpty(), color = style.muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Back", actions.back, glass = true)
                        Pill("Try again", actions.retry, solid = true)
                    }
                } else CircularProgressIndicator(color = style.accentLight)
            }
            return@Box
        }
        val card = detail.card
        val resume = state.resumeFor(card.kind, card.id)
        val target = if (card.kind == MediaKind.TV) {
            val ep = state.episodes.firstOrNull { resume != null && resume.season == state.season && it.number == resume.episode } ?: state.episodes.firstOrNull()
            WatchTarget(card.kind, card.id, card.title, state.season, ep?.number ?: 1, ep?.name, card.posterUrl, card.year)
        } else WatchTarget(card.kind, card.id, card.title, posterUrl = card.posterUrl, year = card.year)
        val resuming = resume != null && resume.positionSec > 0 && (card.kind == MediaKind.MOVIE || (resume.season == target.season && resume.episode == target.episode))
        if (style.tv) LaunchedEffect(card.id) { delay(150); runCatching { playFocus.requestFocus() } }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val top = (maxHeight * 0.82f).coerceIn(300.dp, 640.dp)
            val screenW = maxWidth
            val compact = screenW < 600.dp && !style.tv
            val edge = if (compact) 16.dp else 24.dp
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                if (compact) item(key = "top") {
                    Column {
                        Box(Modifier.fillMaxWidth().height(screenW * 0.7f + topInset)) {
                            AsyncImage(detail.backdropUrl ?: card.backdropUrl ?: card.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to style.bg)))
                            Pill(null, actions.back, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = topInset + 8.dp), Icons.AutoMirrored.Rounded.ArrowBack, glass = true, contentDescription = "Back")
                        }
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(card.title, color = style.text, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
                            Facts(card, detail)
                            val verb = if (resuming) "Resume" else "Play"
                            Pill(if (card.kind == MediaKind.TV) "$verb S${state.season} · E${target.episode ?: 1}" else verb, { actions.play(target) }, Modifier.fillMaxWidth(), Icons.Rounded.PlayArrow, solid = true)
                            val listed = state.listed(card.kind, card.id)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("My List", { actions.setListed(RiftTitle(card.id, card.kind.api, card.title, year = card.year.toIntOrNull(), posterUrl = card.posterUrl), !listed) },
                                    icon = if (listed) Icons.Rounded.Check else Icons.Rounded.Add, glass = true)
                                if (resume != null) Pill("Not watching", { actions.removeContinue(resume) }, icon = Icons.Rounded.Close, glass = true, contentDescription = "Remove from Continue Watching")
                            }
                            val overview = detail.overview.ifBlank { card.overview }
                            if (overview.isNotBlank()) Text(overview, color = style.text.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                } else item(key = "top") {
                    Box(Modifier.fillMaxWidth().height(top)) {
                        AsyncImage(detail.backdropUrl ?: card.backdropUrl ?: card.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to style.bg.copy(alpha = 0.92f), 0.55f to style.bg.copy(alpha = 0.4f), 0.85f to Color.Transparent)))
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to style.bg)))
                        Pill(null, actions.back, Modifier.align(Alignment.TopStart).padding(16.dp), Icons.AutoMirrored.Rounded.ArrowBack, glass = true, contentDescription = "Back", focus = "detail-back")
                        Column(Modifier.align(Alignment.BottomStart).padding(24.dp).fillMaxWidth(0.58f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(card.title, color = style.text, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Facts(card, detail)
                            val overview = detail.overview.ifBlank { card.overview }
                            if (overview.isNotBlank()) Text(overview, color = style.text.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 19.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val verb = if (resuming) "Resume" else "Play"
                                Pill(if (card.kind == MediaKind.TV) "$verb S${state.season} · E${target.episode ?: 1}" else verb, { actions.play(target) }, Modifier.focusRequester(playFocus), Icons.Rounded.PlayArrow, solid = true, focus = "detail-play")
                                val listed = state.listed(card.kind, card.id)
                                Pill("My List", { actions.setListed(RiftTitle(card.id, card.kind.api, card.title, year = card.year.toIntOrNull(), posterUrl = card.posterUrl), !listed) },
                                    icon = if (listed) Icons.Rounded.Check else Icons.Rounded.Add, glass = true, focus = "detail-list")
                                if (resume != null) Pill("Remove from Continue Watching", { actions.removeContinue(resume) }, glass = true, focus = "detail-remove")
                            }
                        }
                    }
                }
                if (card.kind == MediaKind.TV) {
                    item(key = "seasons") {
                        Column(Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                            Text("Episodes", Modifier.padding(horizontal = edge), color = style.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            LazyRow(Modifier.padding(top = 8.dp), contentPadding = PaddingValues(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(detail.seasons, key = { it.number }) { s ->
                                    Pill(s.name.ifBlank { "Season ${s.number}" }, { actions.selectSeason(s.number) }, solid = s.number == state.season, glass = true, focus = "season-${s.number}")
                                }
                            }
                        }
                    }
                    if (state.episodesError != null) item(key = "error") {
                        Row(Modifier.padding(edge), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(state.episodesError.orEmpty(), color = style.muted, fontSize = 13.sp)
                            Pill("Try again", actions.retry, solid = true)
                        }
                    } else if (state.episodesLoading && state.episodes.isEmpty()) item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = style.accentLight) }
                    } else items(state.episodes, key = { "${it.season}-${it.number}" }) { ep ->
                        Episode(ep, compact) { actions.play(WatchTarget(card.kind, card.id, card.title, ep.season, ep.number, ep.name, card.posterUrl, card.year)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Facts(card: MediaCard, detail: MediaDetail) {
    val style = LocalWatchStyle.current
    val facts = listOfNotNull(
        card.year.takeIf { it.isNotBlank() }, detail.runtimeMin?.let { "$it min" },
        detail.seasons.size.takeIf { it > 0 }?.let { "$it season${if (it > 1) "s" else ""}" },
        detail.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (card.rating > 0) Text("${(card.rating * 10).toInt()}% match", color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(facts.joinToString("  •  "), color = style.text.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Episode(ep: EpisodeInfo, compact: Boolean, onClick: () -> Unit) {
    val style = LocalWatchStyle.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (compact) 8.dp else 18.dp, vertical = 3.dp).clip(shape)
            .then(if (focused) Modifier.background(Color.White.copy(alpha = 0.1f)).border(2.dp, Color.White, shape) else Modifier)
            .then(focusKey("episode-${ep.season}-${ep.number}"))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(if (compact) 120.dp else 150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(style.surface), contentAlignment = Alignment.Center) {
            if (ep.stillUrl != null) AsyncImage(ep.stillUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${ep.number}. ${ep.name}", color = style.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ep.overview.isNotBlank()) Text(ep.overview, color = style.muted, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(ep.airDate.takeIf { it.isNotBlank() }, ep.runtime?.let { "$it min" }).joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, color = style.muted, fontSize = 10.sp)
        }
    }
}
