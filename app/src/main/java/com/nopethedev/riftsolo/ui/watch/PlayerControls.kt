package com.nopethedev.riftsolo.ui.watch

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.ui.components.GeneratedArt
import com.nopethedev.riftsolo.ui.components.Spinner
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.tvClickableFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The side sheet that's open over the video. */
enum class PlayerPanel { EPISODES, TRACKS, SPEED }

/** One audio or subtitle choice in the tracks sheet. */
data class TrackChoice(val id: String, val label: String, val selected: Boolean)

data class PlayerUi(
    val title: String,
    val isPlaying: Boolean = false,
    /** Finding a stream or buffering: a spinner takes the play button's place. */
    val busy: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedMs: Long = 0,
    val controls: Boolean = true,
    val locked: Boolean = false,
    val speed: Float = 1f,
    val zoomed: Boolean = false,
    val brightness: Float = 0.5f,
    val hasNext: Boolean = false,
    val episodes: List<EpisodeInfo> = emptyList(),
    val episodeIndex: Int = 0,
    val audio: List<TrackChoice> = emptyList(),
    val subtitles: List<TrackChoice> = emptyList(),
    val panel: PlayerPanel? = null,
    /** Set while remote or button skips are adding up: where they started. [positionMs] is where they're heading. */
    val seekingFrom: Long? = null,
)

class PlayerUiActions(
    val close: () -> Unit = {},
    val toggle: () -> Unit = {},
    /** Skip by this many milliseconds, forwards or back. */
    val skip: (Long) -> Unit = {},
    val seek: (Long) -> Unit = {},
    /** Held while a finger is on the seek bar, so the controls don't fade away under it. */
    val scrubbing: (Boolean) -> Unit = {},
    /** The point under the finger on the seek bar, and null when it lifts. */
    val dragging: (Long?) -> Unit = {},
    /** The picture at a point in the video, if it has been fetched. */
    val frame: (Long) -> ImageBitmap? = { null },
    val showControls: (Boolean) -> Unit = {},
    val lock: (Boolean) -> Unit = {},
    val zoom: () -> Unit = {},
    val brightness: (Float) -> Unit = {},
    val next: () -> Unit = {},
    val panel: (PlayerPanel?) -> Unit = {},
    val speed: (Float) -> Unit = {},
    val episode: (Int) -> Unit = {},
    val audio: (String) -> Unit = {},
    /** An empty id turns subtitles off. */
    val subtitle: (String) -> Unit = {},
)

val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f)

fun Float.speedLabel(): String = (if (this == toInt().toFloat()) toInt().toString() else toString()) + "x"

internal fun Long.clock(): String {
    val s = (this / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * Everything drawn over the video on a phone: a dimmed layer with the title, the big skip and play buttons, the seek bar
 * and the row of options, plus the double-tap skip, the screen lock and the side sheets. It holds no player, only
 * [PlayerUi]. The TV has its own layout, [TvPlayerControls].
 */
@Composable
fun PlayerControls(ui: PlayerUi, actions: PlayerUiActions, modifier: Modifier = Modifier) {
    val state by rememberUpdatedState(ui)
    val on by rememberUpdatedState(actions)
    var scrub by remember { mutableStateOf<Float?>(null) }
    var backTaps by remember { mutableStateOf(0) }
    var forwardTaps by remember { mutableStateOf(0) }
    /** The double tap ripple: -1 left, 1 right, 0 none, with the seconds added up while the taps keep coming. */
    var rippleSide by remember { mutableStateOf(0) }
    var rippleSeconds by remember { mutableStateOf(0) }
    var rippleTick by remember { mutableStateOf(0) }
    var unlockHint by remember { mutableStateOf(0) }
    var showUnlock by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(rippleTick) { if (rippleTick > 0) { delay(650); rippleSide = 0; rippleSeconds = 0 } }
    LaunchedEffect(ui.locked, unlockHint) {
        if (ui.locked) { showUnlock = true; delay(2500); showUnlock = false } else showUnlock = false
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val short = maxHeight < 480.dp
        val width = maxWidth

        // Taps on the picture: one shows or hides the controls, two on a side skip ten seconds (more taps keep adding).
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                var lastTap = 0L
                var lastSide = 0
                var single: kotlinx.coroutines.Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var up = down
                    var moved = false
                    while (up.pressed) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop * 2) moved = true
                        up = change
                    }
                    if (moved || up.pressed) return@awaitEachGesture
                    if (state.locked) { unlockHint++; return@awaitEachGesture }
                    val x = down.position.x / size.width
                    val side = if (x < 0.38f) -1 else if (x > 0.62f) 1 else 0
                    val again = up.uptimeMillis - lastTap < 300 || (rippleSide != 0 && side == rippleSide)
                    lastTap = up.uptimeMillis
                    if (side != 0 && again && side == lastSide) {
                        single?.cancel()
                        if (rippleSide != side) rippleSeconds = 0
                        rippleSide = side
                        rippleSeconds += 10
                        rippleTick++
                        on.skip(side * 10_000L)
                    } else {
                        single?.cancel()
                        single = scope.launch { delay(if (side == 0) 0L else 260L); on.showControls(!state.controls) }
                    }
                    lastSide = side
                }
            },
        )

        DoubleTapRipple(rippleSide, rippleSeconds, rippleTick)

        val show = ui.controls && !ui.locked
        val scrubbing = scrub != null
        AnimatedVisibility(show, enter = fadeIn(tween(220)), exit = fadeOut(tween(320))) {
            // A lighter wash while scrubbing, so the frame being looked for can be seen.
            val dim by animateFloatAsState(if (scrubbing) 0.25f else 0.55f, tween(200), label = "dim")
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        }

        val edge = 20.dp
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
            // Title and close.
            AnimatedVisibility(
                show, Modifier.align(Alignment.TopCenter),
                enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { -it } + fadeIn(tween(260)),
                exit = slideOutVertically(tween(220)) { -it } + fadeOut(tween(220)),
            ) {
                Box(Modifier.fillMaxWidth().padding(horizontal = edge - 8.dp, vertical = 10.dp)) {
                    PlayerIcon(Icons.Rounded.AspectRatio, if (ui.zoomed) "Fit to screen" else "Fill screen", Modifier.align(Alignment.CenterStart), if (ui.zoomed) Rift.AccentLight else Color.White) { actions.zoom() }
                    Text(
                        ui.title, Modifier.align(Alignment.Center).padding(horizontal = 56.dp), color = Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    PlayerIcon(Icons.Rounded.Close, "Close", Modifier.align(Alignment.CenterEnd), onClick = actions.close)
                }
            }

            // Brightness, up the left side.
            if (width >= 560.dp) {
                AnimatedVisibility(
                    show && !scrubbing, Modifier.align(Alignment.CenterStart).padding(start = edge - 8.dp),
                    enter = slideInHorizontally(tween(260)) { -it } + fadeIn(tween(260)),
                    exit = slideOutHorizontally(tween(220)) { -it } + fadeOut(tween(160)),
                ) {
                    BrightnessSlider(ui.brightness, if (short) 120.dp else 180.dp, actions.brightness, actions.scrubbing)
                }
            }

            // Back ten, play or pause, forward ten.
            AnimatedVisibility(
                show && !scrubbing, Modifier.align(Alignment.Center),
                enter = scaleIn(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.8f) + fadeIn(tween(200)),
                exit = scaleOut(tween(200), targetScale = 0.9f) + fadeOut(tween(160)),
            ) {
                val gap = (width * 0.14f).coerceIn(24.dp, 130.dp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                    SkipButton(back = true, spins = backTaps) { backTaps++; actions.skip(-10_000) }
                    Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                        if (ui.busy == null) PlayPause(ui.isPlaying, actions.toggle)
                    }
                    SkipButton(back = false, spins = forwardTaps) { forwardTaps++; actions.skip(10_000) }
                }
            }

            // Loading shows with or without the controls.
            AnimatedVisibility(ui.busy != null, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
                Box(contentAlignment = Alignment.Center) {
                    Spinner(Modifier.size(56.dp), Color.White, 3.dp)
                    Text(ui.busy.orEmpty(), Modifier.offset(y = 54.dp), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1)
                }
            }

            // Seek bar and options.
            AnimatedVisibility(
                show, Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(260)),
                exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(220)),
            ) {
                Column(Modifier.fillMaxWidth().padding(start = edge, end = edge, bottom = if (short) 6.dp else 14.dp)) {
                    val duration = ui.durationMs
                    val played = scrub ?: if (duration > 0) (ui.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SeekBar(
                            played, if (duration > 0) (ui.bufferedMs.toFloat() / duration).coerceIn(0f, 1f) else 0f, duration,
                            Modifier.weight(1f),
                            frame = scrub?.let { actions.frame((it * duration).toLong()) },
                            onScrub = { f -> if (scrub == null) actions.scrubbing(true); scrub = f; actions.dragging((f * duration).toLong()) },
                            onRelease = { f -> actions.seek((f * duration).toLong()); scrub = null; actions.scrubbing(false) },
                        )
                        Spacer(Modifier.width(14.dp))
                        // What's left, like a countdown.
                        Text(
                            if (duration > 0) (duration - (played * duration).toLong()).clock() else "--:--",
                            color = Color.White, fontSize = 13.sp,
                        )
                    }
                    // Faded, not removed, while scrubbing: the bar must not move under the finger.
                    val options by animateFloatAsState(if (scrubbing) 0f else 1f, tween(180), label = "options")
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (short) 0.dp else 6.dp).graphicsLayer { alpha = options },
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val compact = width < 560.dp
                        Option(Icons.Rounded.Speed, "Speed (${ui.speed.speedLabel()})", compact) { actions.panel(PlayerPanel.SPEED) }
                        Option(Icons.Rounded.LockOpen, "Lock", compact) { actions.lock(true) }
                        if (ui.episodes.size > 1) Option(Icons.Rounded.VideoLibrary, "Episodes", compact) { actions.panel(PlayerPanel.EPISODES) }
                        Option(Icons.Rounded.Subtitles, "Audio & Subtitles", compact) { actions.panel(PlayerPanel.TRACKS) }
                        if (ui.episodes.size > 1 && ui.hasNext) Option(Icons.Rounded.SkipNext, "Next Ep.", compact) { actions.next() }
                    }
                }
            }

            // Locked: nothing but the way out.
            AnimatedVisibility(
                ui.locked && showUnlock, Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
                enter = slideInVertically(spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                exit = fadeOut(tween(250)) + slideOutVertically(tween(250)) { it / 2 },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.clip(CircleShape).background(Color.White).clickable { actions.lock(false) }.padding(14.dp),
                    ) { Icon(Icons.Rounded.Lock, "Unlock", Modifier.size(24.dp), tint = Color.Black) }
                    Text("Tap to unlock", Modifier.padding(top = 8.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        PlayerSheet(ui, actions)
    }
}

/** The arrow spins the way it skips and a "10" flies out of it. */
@Composable
private fun SkipButton(back: Boolean, spins: Int, onClick: () -> Unit) {
    val turn = remember { Animatable(0f) }
    val fly = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(spins) }
    val sign = if (back) -1f else 1f
    LaunchedEffect(spins) {
        if (spins == seen) return@LaunchedEffect
        seen = spins
        launch { turn.snapTo(0f); turn.animateTo(sign * 55f, tween(110)); turn.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
        launch { fly.snapTo(0f); fly.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
    }
    val size = 52.dp
    Box(contentAlignment = Alignment.Center) {
        PressBox(if (back) "Back 10 seconds" else "Forward 10 seconds", size + 20.dp, onClick = onClick) {
            Icon(Icons.Rounded.Replay, null, Modifier.size(size).graphicsLayer { scaleX = if (back) 1f else -1f; rotationZ = turn.value }, tint = Color.White)
            Text("10", Modifier.padding(top = 5.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        if (fly.value < 1f) {
            val distance = with(LocalDensity.current) { 46.dp.toPx() }
            Text(
                if (back) "-10" else "+10",
                Modifier.offset { IntOffset((sign * distance * fly.value).roundToInt(), 0) }.graphicsLayer { alpha = 1f - fly.value },
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PlayPause(isPlaying: Boolean, onClick: () -> Unit) {
    PressBox(if (isPlaying) "Pause" else "Play", 88.dp, onClick = onClick) {
        AnimatedContent(
            isPlaying,
            transitionSpec = { (scaleIn(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), initialScale = 0.3f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(120), targetScale = 0.3f) + fadeOut(tween(100))) },
            label = "playPause",
        ) { playing ->
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(66.dp), tint = Color.White)
        }
    }
}

/** A round button that shrinks under the finger and springs back. */
@Composable
private fun PressBox(label: String, size: Dp, modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.82f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "press")
    val glow by animateFloatAsState(if (pressed) 0.16f else 0f, tween(150), label = "glow")
    Box(
        modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).background(Color.White.copy(alpha = glow))
            .clickable(source, indication = null, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun PlayerIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Color.White, onClick: () -> Unit) {
    PressBox(label, 44.dp, modifier, onClick) { Icon(icon, null, Modifier.size(26.dp), tint = tint) }
}

/** Icon and name under the seek bar; on a narrow (upright) screen the name sits below the icon. */
@Composable
private fun Option(icon: ImageVector, label: String, compact: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.5f), label = "option")
    val shape = RoundedCornerShape(10.dp)
    val box = modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape)
        .clickable(source, indication = null, onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp)
    if (compact) {
        Column(box.widthIn(max = 78.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(22.dp), tint = Color.White)
            Text(label, Modifier.padding(top = 4.dp), color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    } else {
        Row(box, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.width(7.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Thin line with a round thumb that grows while dragged, with the time it would land on floating above it. */
@Composable
private fun SeekBar(played: Float, buffered: Float, durationMs: Long, modifier: Modifier, frame: ImageBitmap?, onScrub: (Float) -> Unit, onRelease: (Float) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    val scrub by rememberUpdatedState(onScrub)
    val release by rememberUpdatedState(onRelease)
    val duration by rememberUpdatedState(durationMs)
    val thumb by animateDpAsState(if (dragging) 11.dp else 7.dp, spring(dampingRatio = 0.5f), label = "thumb")
    val track by animateDpAsState(if (dragging) 6.dp else 3.dp, label = "track")
    val accent = Rift.AccentLight
    BoxWithConstraints(
        modifier.height(32.dp).pointerInput(Unit) {
            val pad = 11.dp.toPx()
            fun at(x: Float) = ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f)
            awaitEachGesture {
                val down = awaitFirstDown()
                if (duration <= 0) return@awaitEachGesture
                down.consume()
                var last = at(down.position.x)
                dragging = true
                scrub(last)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    last = at(change.position.x)
                    scrub(last)
                }
                dragging = false
                release(last)
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 11.dp.toPx()
            val width = size.width - pad * 2
            val h = track.toPx()
            val top = center.y - h / 2
            val corner = CornerRadius(h / 2)
            drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(pad, top), Size(width, h), corner)
            if (buffered > 0f) drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(pad, top), Size(width * buffered, h), corner)
            drawRoundRect(accent, Offset(pad, top), Size(width * played, h), corner)
            drawCircle(accent, thumb.toPx(), Offset(pad + width * played, center.y))
        }
        val card = if (frame != null) 160.dp else 76.dp
        val x = (11.dp + (maxWidth - 22.dp) * played - card / 2).coerceIn(0.dp, (maxWidth - card).coerceAtLeast(0.dp))
        AnimatedVisibility(
            // Grows upwards out of the bar, past the bar's own height.
            dragging, Modifier.align(Alignment.BottomStart).wrapContentHeight(Alignment.Bottom, unbounded = true).offset(x = x, y = (-30).dp),
            enter = scaleIn(spring(dampingRatio = 0.6f), initialScale = 0.6f) + fadeIn(), exit = scaleOut(targetScale = 0.6f) + fadeOut(),
        ) {
            SeekCard((played * durationMs).toLong().clock(), frame, card)
        }
    }
}

/** The floating label over the seek bar: the picture there, when it's in, and the time. */
@Composable
internal fun SeekCard(label: String, frame: ImageBitmap?, width: Dp) {
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        if (frame != null) {
            Image(
                frame, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).border(2.dp, Color.White, RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.height(5.dp))
        }
        Text(
            label, Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 12.dp, vertical = 4.dp),
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}

@Composable
private fun BrightnessSlider(value: Float, length: Dp, onChange: (Float) -> Unit, onHold: (Boolean) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val hold by rememberUpdatedState(onHold)
    var held by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(value) }
    val width by animateDpAsState(if (held) 9.dp else 5.dp, spring(dampingRatio = 0.6f), label = "brightness")
    val shown = if (held) drag else value
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.WbSunny, "Brightness", Modifier.size(20.dp), tint = Color.White)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.size(44.dp, length).pointerInput(Unit) {
                fun at(y: Float) = (1f - y / size.height).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = true
                    hold(true)
                    drag = at(down.position.y)
                    change(drag)
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        if (!c.pressed) break
                        drag = at(c.position.y)
                        change(drag)
                    }
                    held = false
                    hold(false)
                }
            },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.width(width).fillMaxHeight().clip(CircleShape).background(Color.White.copy(alpha = 0.3f)), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(shown).background(Color.White))
            }
        }
    }
}

/** Half circle that washes out from the tapped side, with the seconds skipped so far. */
@Composable
private fun DoubleTapRipple(side: Int, seconds: Int, tick: Int) {
    var lastSide by remember { mutableStateOf(1) }
    var lastSeconds by remember { mutableStateOf(10) }
    if (side != 0) { lastSide = side; lastSeconds = seconds }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(tick) { if (tick > 0) { grow.snapTo(0.6f); grow.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) } }
    AnimatedVisibility(side != 0, enter = fadeIn(tween(80)), exit = fadeOut(tween(300))) {
        val left = lastSide < 0
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.width * 0.34f * grow.value
                val centre = Offset(if (left) 0f else size.width, size.height / 2)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.10f)), centre, radius.coerceAtLeast(1f)), radius, centre)
            }
            Column(
                Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).fillMaxWidth(0.3f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (left) "◀◀" else "▶▶", color = Color.White, fontSize = 20.sp)
                Text("$lastSeconds seconds", Modifier.padding(top = 6.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Episodes, audio and subtitles, or speed: a sheet from the right. Tapping beside it closes it. */
@Composable
internal fun PlayerSheet(ui: PlayerUi, actions: PlayerUiActions) {
    var last by remember { mutableStateOf(PlayerPanel.SPEED) }
    ui.panel?.let { last = it }
    AnimatedVisibility(ui.panel != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { actions.panel(null) },
        )
    }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            ui.panel != null, Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220)),
        ) {
            val wide = last != PlayerPanel.SPEED
            Column(
                Modifier.fillMaxHeight().widthIn(max = if (wide) 440.dp else 260.dp).fillMaxWidth(if (wide) 0.82f else 0.6f)
                    .background(Color(0xF2141414))
                    .clickable(remember { MutableInteractionSource() }, indication = null) {} // taps inside stay inside
                    .windowInsetsPadding(WindowInsets.displayCutout).padding(start = 18.dp, end = 10.dp, top = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (last) { PlayerPanel.EPISODES -> "Episodes"; PlayerPanel.TRACKS -> "Audio & Subtitles"; PlayerPanel.SPEED -> "Speed" },
                        Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    )
                    PlayerIcon(Icons.Rounded.Close, "Close menu") { actions.panel(null) }
                }
                // The remote starts on the current choice.
                val first = remember { FocusRequester() }
                if (LocalIsTv.current) LaunchedEffect(last) { delay(250); runCatching { first.requestFocus() } }
                when (last) {
                    PlayerPanel.EPISODES -> Episodes(ui, first) { actions.episode(it) }
                    PlayerPanel.SPEED -> Column(Modifier.verticalScroll(rememberScrollState())) {
                        SPEEDS.forEach { s ->
                            Choice(if (s == 1f) "Normal" else s.speedLabel(), s == ui.speed, if (s == ui.speed) Modifier.focusRequester(first) else Modifier) { actions.speed(s) }
                        }
                    }
                    PlayerPanel.TRACKS -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            Heading("Audio")
                            if (ui.audio.isEmpty()) Choice("Default", true, Modifier.focusRequester(first)) {}
                            ui.audio.forEachIndexed { i, t -> Choice(t.label, t.selected, if (i == 0) Modifier.focusRequester(first) else Modifier) { actions.audio(t.id) } }
                        }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            Heading("Subtitles")
                            Choice("Off", ui.subtitles.none { it.selected }) { actions.subtitle("") }
                            ui.subtitles.forEach { t -> Choice(t.label, t.selected) { actions.subtitle(t.id) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp), color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Choice(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().tvClickableFocus(RoundedCornerShape(8.dp), onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(26.dp)) { if (selected) Icon(Icons.Rounded.Check, "Selected", Modifier.size(18.dp), tint = Color.White) }
        Text(
            label, color = if (selected) Color.White else Color.White.copy(alpha = 0.65f), fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Episodes(ui: PlayerUi, first: FocusRequester, onPick: (Int) -> Unit) {
    val list = rememberLazyListState((ui.episodeIndex - 1).coerceAtLeast(0))
    LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(ui.episodes) { i, e ->
            val current = i == ui.episodeIndex
            Row(
                (if (current) Modifier.focusRequester(first) else Modifier).fillMaxWidth()
                    .tvClickableFocus(RoundedCornerShape(10.dp)) { onPick(i) }
                    .background(if (current) Color.White.copy(alpha = 0.10f) else Color.Transparent).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    GeneratedArt("episode-${e.season}-${e.number}", Modifier.fillMaxSize())
                    if (e.stillUrl != null) AsyncImage(e.stillUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp), tint = Color.White)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${e.number}. ${e.name}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val under = if (current) "Now playing" else e.runtime?.let { "$it min" }
                    if (under != null) Text(under, color = if (current) Rift.AccentLight else Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                }
            }
        }
    }
}
