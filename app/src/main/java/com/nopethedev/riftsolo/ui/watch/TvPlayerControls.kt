package com.nopethedev.riftsolo.ui.watch

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.ui.components.Spinner
import com.nopethedev.riftsolo.ui.theme.Rift

/** Where the remote is on the TV player. [TRANSPORT] is the screen itself: play/pause and seeking. */
enum class TvZone { TOP, TRANSPORT, CHIPS }

/** A quick audio and subtitle choice under the TV seek bar. */
private data class LanguageChip(val key: String, val label: String, val selected: Boolean, val pick: () -> Unit)

/**
 * The TV player, laid out like Netflix's: buttons top left that name themselves when the remote is on them, the title
 * top right, a round play button beside the seek bar, and quick audio and subtitle choices underneath.
 *
 * The screen itself is the middle row. [topFocus] and [chipsFocus] are where "up" and "down" land; [onZone] reports
 * which row the remote is in ([zone]).
 */
@Composable
fun TvPlayerControls(
    ui: PlayerUi,
    actions: PlayerUiActions,
    zone: TvZone,
    modifier: Modifier = Modifier,
    showTitle: String = "",
    episodeLine: String? = null,
    topFocus: FocusRequester = remember { FocusRequester() },
    chipsFocus: FocusRequester = remember { FocusRequester() },
    onZone: (TvZone) -> Unit = {},
) {
    val edge = 52.dp
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(ui.controls, enter = fadeIn(tween(220)), exit = fadeOut(tween(320))) {
            // Darkest where the writing is.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.8f), 0.35f to Color.Black.copy(alpha = 0.3f), 0.6f to Color.Black.copy(alpha = 0.3f), 1f to Color.Black.copy(alpha = 0.9f))))
        }

        AnimatedVisibility(
            ui.controls, Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { -it / 2 } + fadeIn(tween(300)),
            exit = slideOutVertically(tween(220)) { -it / 2 } + fadeOut(tween(220)),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = edge - 12.dp, end = edge, top = 34.dp), verticalAlignment = Alignment.Top) {
                Row(
                    Modifier.onFocusChanged { if (it.hasFocus) onZone(TvZone.TOP) else if (zone == TvZone.TOP) onZone(TvZone.TRANSPORT) },
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TopButton("Back", Modifier.focusRequester(topFocus), onClick = actions.close) { Glyph(Icons.AutoMirrored.Rounded.ArrowBack, it) }
                    TopButton("Start over", onClick = { actions.seek(0) }) {
                        Box(contentAlignment = Alignment.Center) {
                            Glyph(Icons.Rounded.Replay, it)
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.padding(top = 3.dp).size(13.dp), tint = it)
                        }
                    }
                    if (ui.episodes.size > 1 && ui.hasNext) TopButton("Next episode", onClick = actions.next) { Glyph(Icons.Rounded.SkipNext, it) }
                    if (ui.episodes.size > 1) TopButton("Episodes", onClick = { actions.panel(PlayerPanel.EPISODES) }) { Glyph(Icons.Rounded.VideoLibrary, it) }
                    TopButton("Speed ${ui.speed.speedLabel()}", onClick = { actions.panel(PlayerPanel.SPEED) }) { Glyph(Icons.Rounded.Speed, it) }
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.widthIn(max = 380.dp), horizontalAlignment = Alignment.End) {
                    Text(showTitle.ifBlank { ui.title }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (episodeLine != null) Text(episodeLine, color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        AnimatedVisibility(ui.busy != null, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            Box(contentAlignment = Alignment.Center) {
                Spinner(Modifier.size(68.dp), Color.White, 3.dp)
                Text(ui.busy.orEmpty(), Modifier.offset(y = 62.dp), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, maxLines = 1)
            }
        }

        AnimatedVisibility(
            ui.controls, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(300)),
            exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(220)),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = edge, end = edge, bottom = 30.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayButton(ui.isPlaying, zone == TvZone.TRANSPORT)
                    Spacer(Modifier.width(18.dp))
                    Timeline(ui, actions, zone == TvZone.TRANSPORT, Modifier.weight(1f))
                }
                Row(
                    Modifier.padding(start = 66.dp, top = 8.dp).horizontalScroll(rememberScrollState())
                        .onFocusChanged { if (it.hasFocus) onZone(TvZone.CHIPS) else if (zone == TvZone.CHIPS) onZone(TvZone.TRANSPORT) },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val chips = languageChips(ui, actions)
                    val start = chips.firstOrNull { it.selected } ?: chips.first()
                    chips.forEach { chip ->
                        key(chip.key) { Chip(chip, if (chip.key == start.key) Modifier.focusRequester(chipsFocus) else Modifier) }
                    }
                }
            }
        }

        PlayerSheet(ui, actions)
    }
}

/** Up to two audio languages, each with and without subtitles, then "Other…" for the full sheet. */
private fun languageChips(ui: PlayerUi, actions: PlayerUiActions): List<LanguageChip> {
    val audio = ui.audio.ifEmpty { listOf(TrackChoice("", "Original", true)) }
    val playing = audio.firstOrNull { it.selected } ?: audio.first()
    val shown = audio.take(2).let { if (playing in it) it else listOf(it.first(), playing) }
    val subtitle = ui.subtitles.firstOrNull { it.selected }
        ?: ui.subtitles.firstOrNull { it.label.startsWith("English") }
        ?: ui.subtitles.firstOrNull()
    val on = ui.subtitles.any { it.selected }
    fun choose(a: TrackChoice, subtitleId: String) {
        if (a.id.isNotEmpty() && !a.selected) actions.audio(a.id)
        actions.subtitle(subtitleId)
    }
    return shown.flatMap { a ->
        listOfNotNull(
            LanguageChip(a.id, a.label, a == playing && !on) { choose(a, "") },
            subtitle?.let { s -> LanguageChip("${a.id}+subtitles", "${a.label} with Subtitles", a == playing && on) { choose(a, s.id) } },
        )
    } + LanguageChip("other", "Other…", false) { actions.panel(PlayerPanel.TRACKS) }
}

@Composable
private fun Glyph(icon: ImageVector, tint: Color) {
    Icon(icon, null, Modifier.size(28.dp), tint = tint)
}

/** A top-left button: fills white under the remote and shows its name below. */
@Composable
private fun TopButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.12f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "top")
    val fill by animateColorAsState(if (focused) Color.White else Color.Transparent, tween(160), label = "topFill")
    Column(Modifier.width(66.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.size(46.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).background(fill)
                .onFocusChanged { focused = it.isFocused }
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { icon(if (focused) Color.Black else Color.White) }
        // The name's room is always there, so nothing shifts when it appears.
        Box(Modifier.height(30.dp).padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
            androidx.compose.animation.AnimatedVisibility(focused, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut(tween(100))) {
                // Wider than its button, so long names aren't cut off.
                Text(label.uppercase(), Modifier.wrapContentWidth(unbounded = true), color = Color.White, fontSize = 11.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center, softWrap = false)
            }
        }
    }
}

/** Big and solid while the remote is on the screen (OK plays and pauses), faint while it's on another row. */
@Composable
private fun PlayButton(isPlaying: Boolean, focused: Boolean) {
    val scale by animateFloatAsState(if (focused) 1f else 0.82f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "play")
    val fill by animateColorAsState(if (focused) Color(0xFFE8F4F8) else Color.White.copy(alpha = 0.18f), tween(200), label = "playFill")
    Box(
        Modifier.size(48.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).background(fill)
            .semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            isPlaying,
            transitionSpec = { (scaleIn(spring(dampingRatio = 0.55f), initialScale = 0.3f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(120), targetScale = 0.3f) + fadeOut(tween(100))) },
            label = "playPause",
        ) { playing ->
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(30.dp), tint = if (focused) Color(0xFF111111) else Color.White)
        }
    }
}

/** Time so far and time left over the bar. While seeking, a card over the thumb shows the picture and how far. */
@Composable
private fun Timeline(ui: PlayerUi, actions: PlayerUiActions, focused: Boolean, modifier: Modifier) {
    val duration = ui.durationMs
    val seeking = ui.seekingFrom != null
    // Right on the remote's heels while seeking; gliding while the film plays.
    val played by animateFloatAsState(if (duration > 0) (ui.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f, tween(if (seeking) 60 else 250, easing = LinearEasing), label = "played")
    val buffered = if (duration > 0) (ui.bufferedMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val thumb by animateDpAsState(if (focused) 8.dp else 4.dp, spring(dampingRatio = 0.55f), label = "thumb")
    val track by animateDpAsState(if (focused) 5.dp else 3.dp, label = "track")
    val accent = Rift.AccentLight
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            Text(ui.positionMs.clock(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(if (duration > 0) (duration - ui.positionMs).clock() else "--:--", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.CenterStart) {
            Canvas(Modifier.fillMaxSize()) {
                val pad = 10.dp.toPx()
                val width = size.width - pad * 2
                val h = track.toPx()
                val top = center.y - h / 2
                val corner = CornerRadius(h / 2)
                drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(pad, top), Size(width, h), corner)
                if (buffered > 0f) drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(pad, top), Size(width * buffered, h), corner)
                drawRoundRect(accent, Offset(pad, top), Size(width * played, h), corner)
                drawCircle(accent, thumb.toPx(), Offset(pad + width * played, center.y))
            }
            val frame = if (seeking) actions.frame(ui.positionMs) else null
            val card = if (frame != null) 200.dp else 140.dp
            val x = (10.dp + (maxWidth - 20.dp) * played - card / 2).coerceIn(0.dp, (maxWidth - card).coerceAtLeast(0.dp))
            var jumped by remember { mutableLongStateOf(0L) }
            ui.seekingFrom?.let { jumped = (ui.positionMs - it) / 1000 } // kept while the card fades out
            androidx.compose.animation.AnimatedVisibility(
                seeking, Modifier.align(Alignment.BottomStart).wrapContentHeight(Alignment.Bottom, unbounded = true).offset(x = x, y = (-40).dp),
                enter = scaleIn(spring(dampingRatio = 0.6f), initialScale = 0.6f) + fadeIn(), exit = scaleOut(targetScale = 0.7f) + fadeOut(),
            ) {
                SeekCard("${ui.positionMs.clock()}   ${if (jumped >= 0) "+" else ""}${jumped}s", frame, card)
            }
        }
    }
}

@Composable
private fun Chip(chip: LanguageChip, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, spring(dampingRatio = 0.6f), label = "chip")
    val fill by animateColorAsState(if (focused) Color.White else Color.Transparent, tween(140), label = "chipFill")
    val ink = if (focused) Color.Black else if (chip.selected) Color.White else Color.White.copy(alpha = 0.65f)
    Row(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(6.dp)).background(fill)
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = chip.pick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chip.selected) Icon(Icons.Rounded.Check, "Selected", Modifier.padding(end = 6.dp).size(16.dp), tint = ink)
        Text(chip.label, color = ink, fontSize = 14.sp, fontWeight = if (chip.selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}
