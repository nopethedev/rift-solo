package com.nopethedev.riftsolo.desktop

import com.nopethedev.riftsolo.core.sync.RiftMedia
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.PlayableStream
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import com.nopethedev.riftsolo.core.watch.WatchController
import com.nopethedev.riftsolo.core.watch.WatchSection
import com.nopethedev.riftsolo.core.watch.WatchStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** What the player window is doing, for the panel shown over Watch meanwhile. */
data class NowWatching(val target: WatchTarget, val starting: Boolean = true, val error: String? = null) {
    val title get() = target.title + if (target.season != null) " · S${target.season} E${target.episode}" else ""
}

/** The desktop's Watch side: which section and title page are showing, and playing in the video player. */
class DesktopWatch(
    dataDir: File,
    private val scope: CoroutineScope,
    media: RiftMedia,
    vidrift: VidriftClient = VidriftClient(),
    private val video: VideoPlayer = VideoPlayer(dataDir),
) {
    val controller = WatchController(scope, vidrift, media, WatchStore(dataDir))
    val state = controller.state

    val section = MutableStateFlow(WatchSection.HOME)
    val detailOpen = MutableStateFlow(false)
    private val _playing = MutableStateFlow<NowWatching?>(null)
    val playing = _playing.asStateFlow()
    private var job: Job? = null

    fun load() = controller.loadHome()

    fun show(s: WatchSection) {
        closeDetail()
        section.value = s
    }

    /** Typing in the top bar's search opens the results; clearing it goes back home. */
    fun search(q: String) {
        controller.setQuery(q)
        if (q.isNotBlank()) show(WatchSection.SEARCH) else if (section.value == WatchSection.SEARCH) show(WatchSection.HOME)
    }

    fun open(card: MediaCard) { controller.openDetail(card); detailOpen.value = true }

    fun closeDetail() {
        if (!detailOpen.value) return
        detailOpen.value = false
        controller.resetDetail()
    }

    fun toggleList(card: MediaCard) {
        controller.setListed(RiftTitle(card.id, card.kind.api, card.title, year = card.year.toIntOrNull(), posterUrl = card.posterUrl), !state.value.listed(card.kind, card.id))
    }

    /** Plays in the video window: your server's copy or the first source that works, then on to the next episode. */
    fun play(first: WatchTarget) {
        job?.cancel()
        video.stop()
        job = scope.launch {
            var target = first
            while (true) {
                _playing.value = NowWatching(target)
                if (!video.available) { _playing.value = NowWatching(target, starting = false, error = VideoPlayer.INSTALL_HINT); return@launch }
                val ended = try {
                    playOne(target)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _playing.value = NowWatching(target, starting = false, error = e.message ?: "Couldn't play this")
                    return@launch
                }
                if (!ended || target.kind != MediaKind.TV) break
                target = controller.nextEpisode(target) ?: break
            }
            _playing.value = null
        }
    }

    /** True when it played to the end. Tries the next source when one won't play. */
    private suspend fun playOne(target: WatchTarget): Boolean {
        var streams: List<PlayableStream> = try { controller.resolve(target) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        var i = 0
        var usedFallback = false
        var saved = 0L
        while (true) {
            if (i >= streams.size) {
                check(!usedFallback) { "No source for this title would play. Try again later." }
                usedFallback = true
                streams = controller.resolveFallback(target)
                i = 0
                continue
            }
            val result = video.play(streams[i], NowWatching(target).title, controller.resumeMs(target)) { status ->
                _playing.value = NowWatching(target, starting = false)
                // Every 10 seconds or so is plenty for Continue Watching.
                if (status.durationMs > 0 && kotlin.math.abs(status.positionMs - saved) >= 10_000) {
                    saved = status.positionMs
                    controller.progress(target, status.positionMs, status.durationMs)
                }
            }
            val status = when (result) {
                is VideoPlayer.Result.Ended -> result.status.copy(positionMs = result.status.durationMs)
                is VideoPlayer.Result.Closed -> result.status
                VideoPlayer.Result.Failed -> { i++; continue }
            }
            if (status.durationMs > 0 && status.positionMs > 0) controller.progress(target, status.positionMs, status.durationMs)
            return result is VideoPlayer.Result.Ended
        }
    }

    fun stop() {
        job?.cancel()
        video.stop()
        _playing.value = null
    }
}
