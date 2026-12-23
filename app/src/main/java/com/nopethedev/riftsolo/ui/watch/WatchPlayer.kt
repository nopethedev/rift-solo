package com.nopethedev.riftsolo.ui.watch

import android.net.Uri
import android.util.Log
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil3.compose.AsyncImage
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.PlayableStream
import com.nopethedev.riftsolo.core.vidrift.StreamDiagnostics
import com.nopethedev.riftsolo.core.vidrift.StreamFailure
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import com.nopethedev.riftsolo.core.vidrift.VidriftMeta
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import com.nopethedev.riftsolo.ui.components.GeneratedArt
import com.nopethedev.riftsolo.ui.components.Spinner
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.tvClickableFocus
import com.nopethedev.riftsolo.ui.tv.tvFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val WATCH_TAG = "WatchPlayer"

private fun Long.clock(): String {
    val s = (this / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * Full-screen VidRift player: Media3 ExoPlayer (HLS + progressive), poster/title, seek, play/pause, next episode,
 * subtitle toggle and remote keys (center = play/pause, left/right or rewind/forward = seek, media next/previous =
 * episodes). Back closes the player.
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

    val player = remember { ExoPlayer.Builder(context).build() }
    var stream by remember { mutableStateOf<PlayableStream?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var subtitlesOn by remember { mutableStateOf(true) }
    var textTracks by remember { mutableStateOf(0) }
    var showSubs by remember { mutableStateOf(false) }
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
        val pos = player.currentPosition
        val dur = player.duration
        if (dur > 0 && pos >= 5_000) onProgress(t, pos, dur)
    }

    fun subtitlesAvailable() = textTracks > 0 || !stream?.subtitles.isNullOrEmpty()

    fun trackParameters(s: PlayableStream?): TrackSelectionParameters =
        player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage("en")
            .setPreferredTextLanguage(VidriftMeta.preferredSubtitleLanguage(s?.subtitles.orEmpty()) ?: "en")
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesOn)
            .build()

    fun applySubtitleSelection() {
        player.trackSelectionParameters = trackParameters(stream)
    }

    fun seekBy(deltaMs: Long) {
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val pos = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        player.seekTo(pos)
        positionMs = pos
        controls = true
    }

    fun goNext() {
        if (index < targets.lastIndex) { report(); loaded = null; index += 1; controls = true } else player.seekTo(0)
    }

    fun goPrev() {
        if (index > 0) { report(); loaded = null; index -= 1; controls = true } else player.seekTo(0)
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
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing; buffering = false
                if (!playing && player.playbackState != Player.STATE_BUFFERING) report() // paused or finished
            }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { loading = false; durationMs = player.duration.coerceAtLeast(0); applySubtitleSelection() }
                if (state == Player.STATE_ENDED) { if (index < targets.lastIndex) goNext() else { player.pause(); controls = true } }
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                var n = 0
                tracks.groups.forEach { g -> if (g.type == C.TRACK_TYPE_TEXT) n += g.length }
                textTracks = n
                if (subtitlesOn) applySubtitleSelection()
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
        textTracks = 0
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
        textTracks = 0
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
            player.trackSelectionParameters = trackParameters(s)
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
                positionMs = player.currentPosition.coerceAtLeast(0)
                if (player.duration > 0) durationMs = player.duration
            }
            delay(400)
        }
    }

    LaunchedEffect(player) {
        while (isActive) {
            delay(15_000)
            if (player.isPlaying) report()
        }
    }

    LaunchedEffect(controls, isPlaying) {
        if (controls && isPlaying) {
            delay(5000)
            controls = false
        }
    }

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { rootFocus.requestFocus() }
    }

    BackHandler { onBack() }

    Box(
        modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.MediaPlayPause -> {
                        controls = true
                        if (player.isPlaying) player.pause() else player.play()
                        true
                    }
                    Key.MediaPlay -> { controls = true; player.play(); true }
                    Key.MediaPause -> { controls = true; player.pause(); true }
                    Key.DirectionLeft, Key.MediaRewind -> { seekBy(-10_000); true }
                    Key.DirectionRight, Key.MediaFastForward -> { seekBy(10_000); true }
                    Key.MediaNext -> { goNext(); true }
                    Key.MediaPrevious -> { goPrev(); true }
                    else -> false
                }
            },
    ) {
        // Video surface (surface is drawn behind the Compose overlay).
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { v ->
                    v.setBackgroundColor(android.graphics.Color.BLACK)
                    player.setVideoSurfaceView(v)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (loading || (buffering && stream != null)) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Spinner(Modifier.size(if (tv) 56.dp else 42.dp), Color.White, 3.dp)
                Spacer(Modifier.height(14.dp))
                Text(if (stream == null) "Finding a stream…" else "Buffering…", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(target.episodeTitle ?: target.title, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
            }
        }

        if (error != null) {
            Column(Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Couldn't play this title", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).tvClickableFocus(CircleShape) { onBack() }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("Back", color = Color.White) }
                    Button({ retry += 1 }, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Try again", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Paused info card: cover + title (reads from across the room on a TV).
        if (!loading && error == null && stream != null && !isPlaying && !buffering) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(if (tv) 190.dp else 120.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))) {
                        GeneratedArt("paused-${target.tmdbId}", Modifier.fillMaxSize())
                        if (target.posterUrl != null) AsyncImage(target.posterUrl, target.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Spacer(Modifier.width(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(target.episodeTitle ?: target.title, style = if (tv) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (target.episodeTitle != null) Text(target.title, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.75f))
                        Spacer(Modifier.height(10.dp))
                        Text("Paused · press OK to play", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }

        // Top bar
        if ((controls || !isPlaying) && error == null) {
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent))).padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.clip(CircleShape).tvClickableFocus(CircleShape) { onBack() }.padding(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(target.episodeTitle ?: target.title, color = Color.White, style = if (tv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (target.episodeTitle != null) Text("${target.title} · S${target.season} E${target.episode}", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }

        // Bottom controls
        if ((controls || !isPlaying) && error == null) {
            Column(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))).padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                val dur = durationMs.coerceAtLeast(1)
                val frac = (positionMs.toFloat() / dur).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(positionMs.clock(), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.22f))) {
                        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(Rift.AccentLight))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(if (durationMs > 0) durationMs.clock() else "--:--", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (targets.size > 1) PlayerButton(if (tv) Icons.Rounded.SkipPrevious else Icons.Rounded.SkipPrevious, "Previous episode", enabled = true, size = if (tv) 56.dp else 48.dp) { goPrev() }
                    PlayerButton(Icons.Rounded.FastRewind, "Back 10 seconds", size = if (tv) 56.dp else 48.dp) { seekBy(-10_000) }
                    Box(
                        Modifier.padding(horizontal = 10.dp).size(if (tv) 76.dp else 64.dp).clip(CircleShape).background(Color.White)
                            .tvClickableFocus(CircleShape) { if (player.isPlaying) player.pause() else player.play() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play", tint = Color(0xFF111111), modifier = Modifier.size(if (tv) 40.dp else 34.dp))
                    }
                    PlayerButton(Icons.Rounded.FastForward, "Forward 10 seconds", size = if (tv) 56.dp else 48.dp) { seekBy(10_000) }
                    if (targets.size > 1) PlayerButton(Icons.Rounded.SkipNext, "Next episode", enabled = hasNext, size = if (tv) 56.dp else 48.dp) { goNext() }
                    Spacer(Modifier.width(14.dp))
                    val subsAvail = subtitlesAvailable()
                    if (subsAvail) {
                        Box(Modifier.padding(6.dp).clip(RoundedCornerShape(10.dp)).background(if (subtitlesOn) Rift.Accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f)).tvClickableFocus(RoundedCornerShape(10.dp)) {
                            subtitlesOn = !subtitlesOn
                            applySubtitleSelection()
                        }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ClosedCaption, "Subtitles", tint = Color.White, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (subtitlesOn) "On" else "Off", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (tv) {
                    Spacer(Modifier.height(6.dp))
                    Text("OK play/pause · ← → seek · Media keys next/previous · Back exits", Modifier.fillMaxWidth(), color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun PlayerButton(icon: ImageVector, label: String, enabled: Boolean = true, size: androidx.compose.ui.unit.Dp = 48.dp, onClick: () -> Unit) {
    val tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f)
    Box(
        Modifier.padding(6.dp).size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
            .tvFocus(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.55f)) }
}
