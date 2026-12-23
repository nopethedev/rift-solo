package com.nopethedev.riftsolo.ui.watch

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.PlayableStream
import com.nopethedev.riftsolo.core.vidrift.StreamDiagnostics
import com.nopethedev.riftsolo.core.vidrift.StreamFailure
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import com.nopethedev.riftsolo.core.vidrift.VidriftMeta
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.tvClickableFocus
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val WATCH_TAG = "WatchPlayer"

/**
 * Full-screen VidRift player: Media3 ExoPlayer (HLS + progressive) under [PlayerControls]. Phones turn to landscape
 * and hide the system bars; TVs get [TvPlayerControls]. Remote keys: center = play/pause, left/right or rewind/forward
 * = seek, up = the buttons, down = audio and subtitles, media next/previous = episodes. Back closes a sheet first, then
 * the player.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun WatchPlayerScreen(
    initial: WatchTarget,
    showTitle: String,
    episodes: List<EpisodeInfo> = emptyList(),
    resolve: suspend (WatchTarget) -> List<PlayableStream>,
    resolveFallback: suspend (WatchTarget) -> List<PlayableStream> = { emptyList() },
    /** Where to start, asked once the streams are found. */
    resumeAt: (WatchTarget) -> Long = { 0 },
    onProgress: (WatchTarget, positionMs: Long, durationMs: Long) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tv = LocalIsTv.current
    val targets = remember(initial, episodes) {
        if (initial.kind == MediaKind.TV && episodes.isNotEmpty()) {
            episodes.map { WatchTarget(initial.kind, initial.tmdbId, showTitle, it.season, it.number, it.name, initial.posterUrl, initial.year) }
        } else listOf(initial)
    }
    val startIndex = remember(initial, targets) {
        targets.indexOfFirst { it.season == initial.season && it.episode == initial.episode }.takeIf { it >= 0 } ?: 0
    }
    var index by remember(initial) { mutableIntStateOf(startIndex) }
    val target = targets.getOrNull(index) ?: initial
    val hasNext = index < targets.lastIndex
    val hasPrev = index > 0

    val player = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(DefaultLoadControl.Builder().setBackBuffer(30_000, true).build())
            .build()
    }
    var stream by remember { mutableStateOf<PlayableStream?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    val prefs = remember { context.getSharedPreferences("player", Context.MODE_PRIVATE) }
    var subtitlesOn by remember { mutableStateOf(prefs.getBoolean("subtitles", true)) }
    /** The subtitle language picked in the sheet, kept for the next episode. */
    var subtitleLanguage by remember { mutableStateOf<String?>(null) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var cues by remember { mutableStateOf("") }
    var videoAspect by remember { mutableFloatStateOf(16f / 9f) }
    var playWanted by remember { mutableStateOf(true) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var zoomed by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<PlayerPanel?>(null) }
    var scrubbing by remember { mutableStateOf(false) }
    /** Counts up on every press, which restarts the wait before the controls fade. */
    var touched by remember { mutableIntStateOf(0) }
    /** Where a run of skips is heading. The bar moves at once; the film follows when the presses stop. */
    var seekTarget by remember { mutableStateOf<Long?>(null) }
    var seekedFrom by remember { mutableLongStateOf(0L) }
    /** The point being dragged to on a phone, so its picture is fetched first. */
    var dragTarget by remember { mutableStateOf<Long?>(null) }
    val frames = remember(initial, index) { PreviewFrames() }
    val topFocus = remember { FocusRequester() }
    val chipsFocus = remember { FocusRequester() }
    var zone by remember { mutableStateOf(TvZone.TRANSPORT) }
    /** The TV row the remote is about to move to, once the controls are up. */
    var goTo by remember { mutableStateOf<TvZone?>(null) }
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    var brightness by remember { mutableFloatStateOf(activity?.currentBrightness() ?: 0.5f) }
    var candidates by remember { mutableStateOf<List<PlayableStream>>(emptyList()) }
    var candidateIndex by remember { mutableIntStateOf(0) }
    var playIndex by remember { mutableIntStateOf(-1) }
    var fallbackDone by remember { mutableStateOf(false) }
    var waitingForFallback by remember { mutableStateOf(false) }
    var failures by remember { mutableStateOf<List<StreamFailure>>(emptyList()) }
    val rootFocus = remember { FocusRequester() }
    var startMs by remember { mutableLongStateOf(0L) }
    /** The movie or episode the player actually has loaded, so a position is never saved against the wrong one. */
    var loaded by remember { mutableStateOf<WatchTarget?>(null) }

    fun report() {
        val t = loaded ?: return
        val pos = seekTarget ?: player.currentPosition
        val dur = player.duration
        if (dur > 0 && pos >= 5_000) onProgress(t, pos, dur)
    }

    fun trackParameters(s: PlayableStream?): TrackSelectionParameters =
        player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage("en")
            .setPreferredTextLanguage(subtitleLanguage ?: VidriftMeta.preferredSubtitleLanguage(s?.subtitles.orEmpty()) ?: "en")
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesOn)
            .build()

    fun applySubtitleSelection() {
        player.trackSelectionParameters = trackParameters(stream)
    }

    fun seekBy(deltaMs: Long) {
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val from = seekTarget ?: player.currentPosition.also { seekedFrom = it }
        val pos = (from + deltaMs).coerceIn(0L, dur)
        seekTarget = pos
        positionMs = pos
        touched++
    }

    fun commitSeek() {
        seekTarget?.let { player.seekTo(it); positionMs = it }
        seekTarget = null
    }

    fun seekNow(positionTo: Long) {
        seekTarget = null
        dragTarget = null
        player.seekTo(positionTo)
        positionMs = positionTo
        touched++
    }

    fun goNext() {
        if (index < targets.lastIndex) { report(); seekTarget = null; loaded = null; index += 1; controls = true } else seekNow(0)
    }

    fun toggle() {
        when {
            player.playbackState == Player.STATE_ENDED -> { player.seekTo(0); player.play() } // watch it again
            player.playWhenReady -> player.pause()
            else -> player.play()
        }
        touched++
    }

    fun chooseTrack(type: Int, id: String) {
        val (g, t) = id.split(':').map { it.toInt() }
        val group = tracks.groups.getOrNull(g) ?: return
        if (type == C.TRACK_TYPE_TEXT) {
            subtitlesOn = true
            subtitleLanguage = group.getTrackFormat(t).language
            prefs.edit().putBoolean("subtitles", true).apply()
        }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, t))
            .build()
    }

    fun goPrev() {
        if (index > 0) { report(); seekTarget = null; loaded = null; index -= 1; controls = true } else seekNow(0)
    }

    fun nextIndexAfterFailure(): Int? {
        val currentUrl = stream?.url
        var i = candidateIndex + 1
        while (i < candidates.size) {
            if (candidates[i].url != currentUrl) return i
            i++
        }
        return null
    }

    fun streamFailure(e: PlaybackException, s: PlayableStream?): StreamFailure {
        var url = s?.url ?: "unknown"
        var status: Int? = null
        var cause: Throwable? = e
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                status = cause.responseCode
                url = cause.dataSpec.uri.toString()
                break
            }
            cause = cause.cause
        }
        val reason = buildString {
            append(e.errorCodeName)
            val msg = (cause ?: e.cause)?.message
            if (!msg.isNullOrBlank() && msg != e.errorCodeName) append(" · ").append(msg)
        }
        return StreamFailure(url = url, host = StreamDiagnostics.hostOf(url), httpStatus = status, reason = reason)
    }

    fun showPlayerError(list: List<StreamFailure>, note: String? = null) {
        loading = false
        if (list.isEmpty()) {
            error = note ?: "Couldn't load this stream."
            return
        }
        val head = if (list.size == 1) "The stream failed." else "Tried ${list.size} streams; all failed."
        val details = list.joinToString("\n\n") { it.describe() }
        error = head + "\n\n" + details + (if (!note.isNullOrBlank()) "\n\n$note" else "")
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playWanted = playWhenReady
                if (!playWhenReady) controls = true
            }
            override fun onCues(cueGroup: CueGroup) {
                cues = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            }
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) videoAspect = size.width * size.pixelWidthHeightRatio / size.height
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing; buffering = false
                if (!playing && player.playbackState != Player.STATE_BUFFERING) report() // paused or finished
            }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { loading = false; durationMs = player.duration.coerceAtLeast(0); applySubtitleSelection() }
                if (state == Player.STATE_ENDED) { if (index < targets.lastIndex) goNext() else { player.pause(); controls = true } }
            }
            override fun onTracksChanged(changed: Tracks) {
                tracks = changed
            }
            override fun onPlayerError(e: PlaybackException) {
                if (player.currentPosition > 0) startMs = player.currentPosition // the next stream carries on from here
                val failed = streamFailure(e, stream)
                failures = failures + failed
                Log.w(WATCH_TAG, "Stream failed: " + failed.describe().replace("\n", " · "))
                val next = nextIndexAfterFailure()
                when {
                    next != null -> { loading = true; error = null; playIndex = next }
                    !fallbackDone -> { waitingForFallback = true; loading = true }
                    else -> showPlayerError(failures)
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    DisposableEffect(player) { onDispose { report(); player.release() } } // the position is saved on the way out

    LaunchedEffect(target, retry) {
        loading = true
        error = null
        stream = null
        candidates = emptyList()
        candidateIndex = 0
        playIndex = -1
        fallbackDone = false
        waitingForFallback = false
        failures = emptyList()
        tracks = Tracks.EMPTY
        cues = ""
        loaded = null
        startMs = 0
        runCatching { player.stop() }
        try {
            val primary = withContext(Dispatchers.IO) { resolve(target) }.filter { it.url.isNotBlank() }.distinctBy { it.url }
            if (primary.isEmpty()) throw IllegalStateException("No playable stream was found for this title.")
            candidates = primary
            startMs = resumeAt(target)
            playIndex = 0
            // Resolve the mirror and PrimeSrc hosts in the background while the first stream plays.
            val extra = withContext(Dispatchers.IO) { runCatching { resolveFallback(target) }.getOrNull().orEmpty() }
            val known = candidates.map { it.url }.toSet()
            val added = extra.filter { it.url !in known }.distinctBy { it.url }
            if (added.isNotEmpty()) candidates = candidates + added
            fallbackDone = true
            if (waitingForFallback) {
                waitingForFallback = false
                val next = nextIndexAfterFailure()
                if (next != null) { loading = true; playIndex = next } else showPlayerError(failures)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            fallbackDone = true
            showPlayerError(failures, e.message ?: "Couldn't load this stream.")
        }
    }

    LaunchedEffect(target, retry, playIndex) {
        if (playIndex < 0) return@LaunchedEffect
        val s = candidates.getOrNull(playIndex) ?: return@LaunchedEffect
        candidateIndex = playIndex
        stream = s
        loading = true
        error = null
        tracks = Tracks.EMPTY
        cues = ""
        try {
            player.stop()
            val preferred = VidriftMeta.preferredSubtitleLanguage(s.subtitles)
            val subs = s.subtitles.map { sub ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                    .setMimeType(sub.mimeType)
                    .setLanguage(sub.language)
                    .setLabel(sub.label)
                    .setSelectionFlags(if (preferred != null && sub.language.equals(preferred, ignoreCase = true)) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            }
            val item = MediaItem.Builder()
                .setUri(s.url)
                .setMimeType(if (s.kind == "hls") "application/x-mpegURL" else "video/mp4")
                .setSubtitleConfigurations(subs)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(target.episodeTitle ?: target.title)
                        .setArtist(target.title)
                        .setArtworkUri(target.posterUrl?.let(Uri::parse))
                        .build()
                )
                .build()
            val ds = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(s.headers)
                .setUserAgent(s.headers["User-Agent"] ?: VidriftClient.BROWSER_UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
            val source = DefaultMediaSourceFactory(ds).createMediaSource(item)
            player.setMediaSource(source, startMs)
            loaded = target
            // Track picks belong to the stream they were made on.
            player.trackSelectionParameters = trackParameters(s).buildUpon().clearOverrides().build()
            player.prepare()
            player.playWhenReady = true
            positionMs = startMs
            durationMs = 0
            controls = true
        } catch (e: Exception) {
            val failed = StreamFailure(s.url, StreamDiagnostics.hostOf(s.url), null, e.message ?: "Could not start playback")
            failures = failures + failed
            Log.w(WATCH_TAG, "Stream failed to start: " + failed.describe().replace("\n", " · "))
            val next = nextIndexAfterFailure()
            when {
                next != null -> { loading = true; playIndex = next }
                !fallbackDone -> { waitingForFallback = true; loading = true }
                else -> showPlayerError(failures)
            }
        }
    }

    LaunchedEffect(player) {
        while (isActive) {
            if (player.mediaItemCount > 0) {
                if (seekTarget == null) positionMs = player.currentPosition.coerceAtLeast(0)
                bufferedMs = player.bufferedPosition.coerceAtLeast(0)
                if (player.duration > 0) durationMs = player.duration
            }
            delay(250)
        }
    }

    LaunchedEffect(player) {
        while (isActive) {
            delay(15_000)
            if (player.isPlaying) report()
        }
    }

    LaunchedEffect(seekTarget) {
        if (seekTarget != null) {
            delay(if (tv) 700 else 350)
            commitSeek()
        }
    }

    LaunchedEffect(controls, playWanted, isPlaying, scrubbing, panel, touched, seekTarget) {
        if (controls && isPlaying && !scrubbing && panel == null && seekTarget == null) {
            delay(4500)
            controls = false
        }
    }

    // The remote's home is the screen itself; come back to it when the controls or a sheet go away.
    LaunchedEffect(controls, panel) {
        if (panel == null && (!controls || zone == TvZone.TRANSPORT)) {
            zone = TvZone.TRANSPORT
            delay(120)
            runCatching { rootFocus.requestFocus() }
        }
    }
    LaunchedEffect(goTo) {
        val to = goTo ?: return@LaunchedEffect
        delay(80)
        runCatching { (if (to == TvZone.TOP) topFocus else chipsFocus).requestFocus() }
        goTo = null
    }
    LaunchedEffect(error) { if (error != null) { locked = false; panel = null } }

    // Phones watch sideways and full screen; both are put back on the way out.
    DisposableEffect(activity) {
        val orientation = activity?.requestedOrientation
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        if (!tv) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (!tv && orientation != null) activity.requestedOrientation = orientation
            activity?.setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        }
    }
    val awake = playWanted && error == null
    DisposableEffect(awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    BackHandler {
        when {
            seekTarget != null -> { seekTarget = null; positionMs = player.currentPosition } // never mind
            panel != null -> panel = null
            locked -> { locked = false; controls = true; touched++ }
            else -> onBack()
        }
    }

    Box(
        modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                touched++
                // Holding an arrow covers ground faster and faster.
                val held = e.nativeKeyEvent.repeatCount
                val step = if (held > 24) 60_000L else if (held > 8) 30_000L else 10_000L
                when (e.key) {
                    Key.MediaPlayPause -> { controls = true; toggle(); true }
                    Key.MediaPlay -> { controls = true; player.play(); true }
                    Key.MediaPause -> { controls = true; player.pause(); true }
                    Key.MediaRewind -> { controls = true; seekBy(-step); true }
                    Key.MediaFastForward -> { controls = true; seekBy(step); true }
                    Key.MediaNext -> { goNext(); true }
                    Key.MediaPrevious -> { goPrev(); true }
                    else -> when {
                        // In a sheet, on the error screen or in a row of buttons the arrows move between them.
                        panel != null || error != null -> false
                        controls && zone != TvZone.TRANSPORT -> {
                            val back = if (zone == TvZone.TOP) Key.DirectionDown else Key.DirectionUp
                            val beyond = if (zone == TvZone.TOP) Key.DirectionUp else Key.DirectionDown
                            if (e.key == back) { zone = TvZone.TRANSPORT; runCatching { rootFocus.requestFocus() } }
                            e.key == back || e.key == beyond
                        }
                        e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar -> { controls = true; if (seekTarget != null) commitSeek() else toggle(); true }
                        e.key == Key.DirectionLeft -> { controls = true; seekBy(-step); true }
                        e.key == Key.DirectionRight -> { controls = true; seekBy(step); true }
                        e.key == Key.DirectionDown -> { controls = true; goTo = TvZone.CHIPS; true }
                        e.key == Key.DirectionUp -> { controls = true; goTo = TvZone.TOP; true }
                        else -> false
                    }
                }
            },
    ) {
        // Pictures for the seek bar, drawn by a second player that the video covers.
        Box(Modifier.align(Alignment.Center)) {
            key(frames) {
                SeekPreviewLoader(
                    frames, stream.takeIf { loaded != null }, durationMs,
                    wanted = { dragTarget ?: seekTarget },
                    positionMs = { positionMs },
                    spare = { !buffering && !loading && (!playWanted || bufferedMs - positionMs > 15_000 || bufferedMs >= durationMs - 1000) },
                )
            }
        }

        // Video surface (surface is drawn behind the Compose overlay), in the picture's own shape.
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val fitWidth = minOf(maxWidth, maxHeight * videoAspect)
            val fitHeight = fitWidth / videoAspect
            val scale by animateFloatAsState(if (zoomed) maxOf(maxWidth / fitWidth, maxHeight / fitHeight) else 1f, tween(300), label = "zoom")
            AndroidView(
                factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it) } },
                modifier = Modifier.requiredSize(fitWidth * scale, fitHeight * scale),
            )
        }

        // Subtitles sit just above the controls while they're up.
        if (cues.isNotEmpty() && error == null) {
            val lift by animateDpAsState(if (controls && !locked) (if (tv) 150.dp else 108.dp) else 24.dp, tween(250), label = "subtitles")
            Text(
                cues,
                Modifier.align(Alignment.BottomCenter).padding(start = 40.dp, end = 40.dp, bottom = lift)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Color.White, fontSize = if (tv) 24.sp else 17.sp, lineHeight = if (tv) 30.sp else 22.sp, textAlign = TextAlign.Center,
            )
        }

        val episodeLine = if (target.episodeTitle != null) "S${target.season}:E${target.episode} \u201C${target.episodeTitle}\u201D" else target.title
        if (error == null) {
            val ui = PlayerUi(
                    title = episodeLine,
                    isPlaying = playWanted,
                    busy = when { stream == null -> "Finding a stream\u2026"; loading || buffering -> ""; else -> null },
                    positionMs = positionMs, durationMs = durationMs, bufferedMs = bufferedMs,
                    controls = controls, locked = locked, speed = speed, zoomed = zoomed, brightness = brightness,
                    hasNext = hasNext,
                    episodes = if (initial.kind == MediaKind.TV) episodes else emptyList(),
                    episodeIndex = index,
                    audio = tracks.choices(C.TRACK_TYPE_AUDIO),
                    subtitles = tracks.choices(C.TRACK_TYPE_TEXT),
                    panel = panel,
                    seekingFrom = if (seekTarget != null) seekedFrom else null,
            )
            val uiActions = PlayerUiActions(
                close = onBack,
                toggle = { toggle() },
                skip = { seekBy(it) },
                seek = { seekNow(it) },
                dragging = { dragTarget = it },
                frame = { frames.at(it) },
                scrubbing = { scrubbing = it },
                showControls = { controls = it; touched++ },
                lock = { locked = it; controls = true; touched++ },
                zoom = { zoomed = !zoomed; touched++ },
                brightness = { brightness = it; activity?.setBrightness(it.coerceAtLeast(0.01f)) },
                next = { goNext() },
                panel = { panel = it; touched++ },
                speed = { speed = it; player.setPlaybackSpeed(it); panel = null },
                episode = { if (it != index) { report(); seekTarget = null; loaded = null; index = it; controls = true }; panel = null },
                audio = { chooseTrack(C.TRACK_TYPE_AUDIO, it) },
                subtitle = { id ->
                    if (id.isEmpty()) { subtitlesOn = false; cues = ""; prefs.edit().putBoolean("subtitles", false).apply(); applySubtitleSelection() } else chooseTrack(C.TRACK_TYPE_TEXT, id)
                },
            )
            if (tv) {
                TvPlayerControls(
                    ui, uiActions, zone,
                    showTitle = target.title,
                    episodeLine = target.episodeTitle?.let { "S${target.season}: E${target.episode} \u201C$it\u201D" },
                    topFocus = topFocus, chipsFocus = chipsFocus, onZone = { zone = it },
                )
            } else {
                PlayerControls(ui, uiActions)
            }
        } else {
            val retryFocus = remember { FocusRequester() }
            if (tv) LaunchedEffect(Unit) { delay(200); runCatching { retryFocus.requestFocus() } }
            Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Couldn't play this title", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).tvClickableFocus(CircleShape) { onBack() }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("Back", color = Color.White) }
                    Button({ retry += 1 }, Modifier.focusRequester(retryFocus), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Try again", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** The sheet's list of audio or subtitle tracks. Audio that only differs in bitrate is listed once. */
@androidx.annotation.OptIn(UnstableApi::class)
private fun Tracks.choices(type: Int): List<TrackChoice> {
    val all = mutableListOf<TrackChoice>()
    groups.forEachIndexed { g, group ->
        if (group.type != type) return@forEachIndexed
        for (t in 0 until group.length) {
            if (!group.isTrackSupported(t)) continue
            val f = group.getTrackFormat(t)
            val language = f.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).getDisplayName(Locale.ENGLISH) }
            val label = f.label?.takeIf { it.isNotBlank() } ?: language?.takeIf { it.isNotBlank() } ?: if (type == C.TRACK_TYPE_AUDIO) "Original" else "Subtitles"
            all += TrackChoice("$g:$t", label, group.isTrackSelected(t))
        }
    }
    if (type == C.TRACK_TYPE_AUDIO) return all.groupBy { it.label }.map { (_, same) -> same.firstOrNull { it.selected } ?: same.first() }
    val seen = mutableMapOf<String, Int>()
    return all.map { c ->
        val n = (seen[c.label] ?: 0) + 1
        seen[c.label] = n
        if (n == 1) c else c.copy(label = "${c.label} $n")
    }
}

private fun Context.findActivity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

private fun Activity.setBrightness(value: Float) {
    window.attributes = window.attributes.apply { screenBrightness = value }
}

/** What the slider starts at: the window's own setting, or the phone's. */
private fun Activity.currentBrightness(): Float =
    window.attributes.screenBrightness.takeIf { it >= 0 }
        ?: (Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f)
