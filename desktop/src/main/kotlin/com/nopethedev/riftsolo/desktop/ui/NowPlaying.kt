package com.nopethedev.riftsolo.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.desktop.DesktopState
import com.nopethedev.riftsolo.desktop.LyricsState

/** Cover colour of the current song, animated between songs; a dark violet until it's known. */
@Composable
fun coverColor(app: DesktopState): Color {
    val c by app.coverColor.collectAsState()
    val target = c?.let { Color(it) } ?: lerp(Rift.Deep, Rift.Bg, 0.25f)
    return animateColorAsState(target, tween(600)).value
}

/**
 * Synced lyrics that follow the song: the current line is white, sung lines dim, coming lines dimmer, and the list
 * keeps the current line about a third of the way down. Click a line to jump there. Plain lyrics just scroll.
 */
@Composable
fun LyricsLines(app: DesktopState, l: LyricsState, size: TextUnit, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val pos by app.player.state.collectAsState()
    val ly = l.lyrics
    when {
        l.loading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
        ly == null || !ly.found -> Box(modifier, contentAlignment = Alignment.Center) {
            Text("No lyrics for this song yet", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
        }
        else -> {
            val current = ly.lineAt(pos.positionMs)
            val list = rememberLazyListState()
            LaunchedEffect(current) {
                if (current >= 0) list.animateScrollToItem(current, -(list.layoutInfo.viewportSize.height / 3))
            }
            LazyColumn(modifier, state = list, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy((size.value * 0.55f).dp)) {
                itemsIndexed(ly.lines) { i, line ->
                    val color = when { !ly.synced || i == current -> Color.White; i < current -> Color.White.copy(alpha = 0.55f); else -> Color.Black.copy(alpha = 0.55f) }
                    Text(line.text.ifBlank { "♪" }, fontSize = size, lineHeight = size * 1.2f, fontWeight = FontWeight.ExtraBold,
                        color = animateColorAsState(color, tween(250)).value,
                        modifier = line.timeMs?.let { t -> Modifier.clip(RoundedCornerShape(6.dp)).clickable { app.player.seek(t) } } ?: Modifier)
                }
                item { Text("Lyrics from ${ly.source}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 24.dp)) }
            }
        }
    }
}

/** The main area in lyrics mode (the mic button): big lyrics on the cover colour, like Spotify. */
@Composable
fun LyricsMain(app: DesktopState) {
    val l by app.lyrics.collectAsState()
    Box(Modifier.fillMaxSize().background(coverColor(app))) {
        LyricsLines(app, l, 30.sp, Modifier.fillMaxSize(), PaddingValues(horizontal = 48.dp, vertical = 40.dp))
        IconButton(app::toggleExpanded, Modifier.align(Alignment.TopEnd).padding(12.dp)) { Icon(Icons.Rounded.OpenInFull, "Expand") }
    }
}

/** Right-hand "Now playing" panel: where it plays from, big cover, title, a lyrics preview card and what's next. */
@Composable
fun NowPlayingPanel(app: DesktopState, liked: Boolean, menu: TrackMenuBuilder, modifier: Modifier = Modifier) {
    val s by app.player.state.collectAsState()
    val l by app.lyrics.collectAsState()
    val t = s.current ?: return
    var menuOpen by remember { mutableStateOf(false) }
    val tint = coverColor(app)
    Column(modifier.background(Brush.verticalGradient(0f to tint.copy(alpha = 0.55f), 0.45f to Rift.Bg)).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.context.ifBlank { "Now playing" }, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton({ menuOpen = true }, Modifier.size(32.dp)) { Icon(Icons.Rounded.MoreHoriz, "More", tint = Rift.Muted) }
                TrackMenuDropdown(menuOpen, if (menuOpen) menu(t) else emptyList()) { menuOpen = false }
            }
            IconButton(app::toggleNowPlaying, Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "Hide", tint = Rift.Muted) }
        }
        Spacer(Modifier.height(14.dp))
        Artwork(t.artworkUrl, t.id, null, Modifier.fillMaxWidth().aspectRatio(1f), corner = 8.dp)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(DesktopState.cleanArtist(t.artist), color = Rift.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { app.openArtist(DesktopState.cleanArtist(t.artist)) })
            }
            IconButton({ app.like(t) }) {
                if (liked) Icon(Icons.Rounded.CheckCircle, "Liked", tint = Rift.Success, modifier = Modifier.size(28.dp))
                else Icon(Icons.Rounded.AddCircleOutline, "Add to Liked Songs", tint = Rift.Muted, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        LyricsPreview(app, l, tint)
        s.queue.getOrNull(s.index + 1)?.let { n ->
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Rift.Surface).padding(14.dp)) {
                Text("Next in queue", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { app.player.jumpTo(s.index + 1) }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(n.artworkUrl, n.id, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(n.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text(DesktopState.cleanArtist(n.artist), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                    }
                }
            }
        }
    }
}

/** "Lyrics preview": the line being sung and the next ones, on the cover colour. Click to open the lyrics. */
@Composable
private fun LyricsPreview(app: DesktopState, l: LyricsState, tint: Color) {
    val pos by app.player.state.collectAsState()
    val ly = l.lyrics
    if (!l.loading && (ly == null || !ly.found)) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(tint).clickable(onClick = app::toggleLyrics).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Lyrics preview", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            IconButton(app::toggleExpanded, Modifier.size(28.dp)) { Icon(Icons.Rounded.OpenInFull, "Expand", Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        if (ly == null) { Text("…", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold); return@Column }
        val cur = ly.lineAt(pos.positionMs)
        val from = if (ly.synced) cur.coerceAtLeast(0) else 0
        ly.lines.drop(from).filter { it.text.isNotBlank() }.take(4).forEachIndexed { i, line ->
            Text(line.text, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (!ly.synced || (i == 0 && cur >= 0)) Color.White else Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}

/** Expanded view (and full screen): real-time lyrics on the left, the song (cover, title, time, controls) on the right. Esc leaves. */
@Composable
fun FullscreenPlayer(app: DesktopState, liked: Boolean) {
    val s by app.player.state.collectAsState()
    val l by app.lyrics.collectAsState()
    val t = s.current
    val tint = coverColor(app)
    var dragging by remember { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(tint, Color(0xFF07070A))))) {
        if (t == null) {
            Text("Nothing playing", Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineMedium)
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > 1400.dp; val artMax = maxHeight * 0.55f
            val hasLyrics = l.loading || l.lyrics?.found == true
            Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 64.dp, bottom = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasLyrics) {
                    LyricsLines(app, l, if (wide) 42.sp else 34.sp, Modifier.weight(1.3f).fillMaxHeight(), PaddingValues(vertical = 80.dp, horizontal = 8.dp))
                    Spacer(Modifier.width(56.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center, horizontalAlignment = if (hasLyrics) Alignment.Start else Alignment.CenterHorizontally) {
                    Artwork(t.artworkUrl, t.id, null, Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(1f).heightIn(max = artMax), corner = 10.dp)
                    Spacer(Modifier.height(28.dp))
                    Column(Modifier.widthIn(max = 460.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(DesktopState.cleanArtist(t.artist), fontSize = 18.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton({ app.like(t) }) {
                                if (liked) Icon(Icons.Rounded.CheckCircle, "Liked", tint = Rift.Success, modifier = Modifier.size(32.dp))
                                else Icon(Icons.Rounded.AddCircleOutline, "Add to Liked Songs", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(32.dp))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        val dur = s.durationMs.coerceAtLeast(1)
                        ThinSlider(dragging ?: (s.positionMs.toFloat() / dur).coerceIn(0f, 1f), { dragging = it }, Modifier.fillMaxWidth(),
                            onDone = { dragging?.let { app.player.seek((it * dur).toLong()) }; dragging = null })
                        Row {
                            Text(((dragging?.let { (it * dur).toLong() }) ?: s.positionMs).clock(), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.weight(1f))
                            Text(if (s.durationMs > 0) "-" + (s.durationMs - s.positionMs).coerceAtLeast(0).clock() else "--:--", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(app.player::previous, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(36.dp)) }
                            Spacer(Modifier.width(20.dp))
                            FilledIconButton(app.player::toggle, Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color(0xFF111111))) {
                                if (s.loading) CircularProgressIndicator(Modifier.size(26.dp), color = Rift.AccentDark, strokeWidth = 3.dp)
                                else Icon(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", Modifier.size(38.dp))
                            }
                            Spacer(Modifier.width(20.dp))
                            IconButton({ app.player.next() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(36.dp)) }
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (s.context.isNotBlank()) "PLAYING FROM  ·  ${s.context}" else "RIFT SOLO", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val fs by app.fullscreen.collectAsState()
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)), verticalAlignment = Alignment.CenterVertically) {
                IconButton(app::toggleFullscreen) { Icon(if (fs) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (fs) "Exit full screen" else "Full screen", Modifier.size(26.dp)) }
                IconButton(app::toggleExpanded) { Icon(Icons.Rounded.CloseFullscreen, "Back to the app (Esc)", Modifier.size(22.dp)) }
            }
        }
    }
}
