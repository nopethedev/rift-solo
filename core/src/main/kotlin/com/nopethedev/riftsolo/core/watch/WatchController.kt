package com.nopethedev.riftsolo.core.watch

import com.nopethedev.riftsolo.core.sync.RiftMedia
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.sync.RiftVideo
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaDetail
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.MediaRow
import com.nopethedev.riftsolo.core.vidrift.PlayableStream
import com.nopethedev.riftsolo.core.vidrift.SubtitleTrack
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * The Watch section's logic, shared by the phone, TV and desktop apps: catalogue, search, title pages, streams, and
 * Continue Watching / My List (your own Rift's when signed in to it, otherwise this device's).
 *
 * [scope] drives the screens; [saveScope] outlives them, so the last position is still saved as a player closes.
 */
class WatchController(
    private val scope: CoroutineScope,
    private val vidrift: VidriftClient,
    private val media: RiftMedia,
    private var store: WatchStore,
    private val saveScope: CoroutineScope = scope,
) {
    private val _state = MutableStateFlow(WatchUiState())
    val state = _state.asStateFlow()

    private var homeJob: Job? = null
    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var seasonJob: Job? = null
    private var detailCard: MediaCard? = null
    /** Goes up when the profile or account changes, so a slow answer for the previous one is thrown away. */
    @Volatile private var owner = 0

    /** Re-reads Continue Watching and My List. A Rift that can't be reached leaves what's showing. */
    fun refreshFeed() = scope.launch {
        val mine = owner
        val feed = if (!media.on) store.feed() else try { media.feed() } catch (e: CancellationException) { throw e } catch (e: Exception) { return@launch }
        if (mine == owner) { _state.update { it.copy(rift = feed) }; recommend() }
    }

    private var picksJob: Job? = null
    /** What the picks on screen were made from; they're only rebuilt when that changes. */
    private var picksFrom: Any? = null

    /** "Top picks" and "Because you like" rows, from what was watched and what's in My List. */
    private fun recommend() {
        val feed = _state.value.rift ?: return
        // Your own Rift only tells what's unfinished; this device also remembers what was finished.
        val watched = if (!media.on) store.history() else feed.continueWatching.map {
            Watched(it.tmdbId, it.kind, if (it.durationSec > 0) it.positionSec / it.durationSec else 0.5)
        }
        val from = watched.map { Triple(it.kind, it.tmdbId, it.completed) }.toSet() to feed.myList.map { it.kind to it.tmdbId }.toSet()
        if (from == picksFrom) return
        picksFrom = from
        picksJob?.cancel()
        val mine = owner
        picksJob = scope.launch {
            val rows = picksFor(watched, feed.myList)
            if (mine != owner) return@launch
            if (rows == null) picksFrom = null else _state.update { it.copy(picks = rows) } // null: try again next time
        }
    }

    private suspend fun picksFor(watched: List<Watched>, saved: List<RiftTitle>): List<MediaRow>? = coroutineScope {
        val now = System.currentTimeMillis()
        fun kindOf(kind: String) = if (kind == MediaKind.TV.api) MediaKind.TV else MediaKind.MOVIE
        val wanted = watched.take(30).mapNotNull { w -> Recommend.watchedWeight(w, now)?.let { Triple(kindOf(w.kind), w.tmdbId, it) } } +
            saved.take(20).map { Triple(kindOf(it.kind), it.tmdbId, Recommend.SAVED_WEIGHT) }
        if (wanted.isEmpty()) return@coroutineScope emptyList()
        val signals = wanted.map { (kind, id, weight) -> async { peek(MediaCard(id, kind, ""))?.let { Recommend.Signal(it.genres, weight) } } }.awaitAll().filterNotNull()
        val top = Recommend.rank(signals).take(3)
        if (top.isEmpty()) return@coroutineScope null
        val seen = (watched.map { kindOf(it.kind) to it.tmdbId } + saved.map { kindOf(it.kind) to it.tmdbId }).toSet()

        suspend fun of(g: Recommend.Genre, page: Int, years: Int): List<MediaCard> {
            val lists = listOf(MediaKind.MOVIE, MediaKind.TV).map { kind ->
                async { Recommend.genreName(g, kind)?.let { vidrift.byGenre(kind, it, page) }.orEmpty() }
            }.awaitAll()
            val since = Calendar.getInstance().get(Calendar.YEAR) - years
            return Recommend.blend(lists, listOf(1, 1), 40) { it.kind to it.id }
                .filter { (it.kind to it.id) !in seen && (it.year.toIntOrNull() ?: since) >= since }
        }

        val rows = ArrayList<MediaRow>()
        val used = HashSet<Pair<MediaKind, Int>>()
        val mixed = Recommend.blend(top.map { of(it, 1, 10) }, top.indices.map { if (it == 0) 2 else 1 }, 24) { it.kind to it.id }
        if (mixed.size >= 6) { rows += MediaRow("picks", "Top picks for you", items = mixed); used += mixed.map { it.kind to it.id } }
        // Further down the same genre, best rated first.
        for (g in top.take(2)) {
            val best = of(g, 2, 20).filter { (it.kind to it.id) !in used }.sortedByDescending { it.rating }.take(20)
            if (best.size >= 6) { rows += MediaRow("like-${g.key}", "Because you like ${g.label}", items = best); used += best.map { it.kind to it.id } }
        }
        rows.takeIf { it.isNotEmpty() }
    }

    fun loadHome(force: Boolean = false) {
        refreshFeed()
        val cur = _state.value
        if (!force && (cur.homeLoading || cur.home.isNotEmpty())) return
        homeJob?.cancel()
        _state.update { it.copy(homeLoading = true, homeError = null) }
        homeJob = scope.launch {
            try {
                val rows = vidrift.home()
                _state.update { it.copy(home = rows, homeLoading = false, homeError = null) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(homeLoading = false, homeError = e.message ?: "Couldn't load Watch") }
            }
        }
    }

    fun setQuery(q: String) {
        searchJob?.cancel()
        _state.update { it.copy(query = q, searchError = if (q.isBlank()) null else it.searchError, searched = if (q.isBlank()) false else it.searched, searchResults = if (q.isBlank()) emptyList() else it.searchResults, searchLoading = q.isNotBlank()) }
        if (q.isBlank()) return
        searchJob = scope.launch {
            delay(650)
            search(q)
        }
    }

    fun submitSearch() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchJob = scope.launch { search(q) }
    }

    private suspend fun search(q: String) {
        _state.update { it.copy(searchLoading = true, searchError = null) }
        try {
            val results = vidrift.search(q)
            if (_state.value.query.trim() == q.trim()) _state.update { it.copy(searchResults = results, searchLoading = false, searchError = null, searched = true) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            if (_state.value.query.trim() == q.trim()) _state.update { it.copy(searchLoading = false, searchError = e.message ?: "Search failed", searchResults = emptyList(), searched = true) }
        }
    }

    fun openDetail(card: MediaCard) {
        detailCard = card
        detailJob?.cancel()
        seasonJob?.cancel()
        _state.update { it.copy(detail = null, detailLoading = true, detailError = null, episodes = emptyList(), episodesLoading = false, episodesError = null, season = 1) }
        detailJob = scope.launch {
            try {
                val d = vidrift.detail(card.kind, card.id)
                // A show opens on the season being watched.
                val resume = _state.value.resumeFor(card.kind, card.id)?.season
                val season = d.seasons.firstOrNull { it.number == resume }?.number ?: d.seasons.firstOrNull()?.number ?: 1
                _state.update { it.copy(detail = d, detailLoading = false, detailError = null, season = season) }
                if (card.kind == MediaKind.TV) loadSeason(card.id, season)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(detailLoading = false, detailError = e.message ?: "Couldn't open this title") }
            }
        }
    }

    fun retryDetail() {
        val card = _state.value.detail?.card ?: detailCard ?: return
        detailJob?.cancel()
        seasonJob?.cancel()
        _state.update { it.copy(detailError = null, episodesError = null) }
        if (_state.value.detail == null) _state.update { it.copy(detailLoading = true) }
        detailJob = scope.launch {
            try {
                val fresh = vidrift.detail(card.kind, card.id)
                val season = if (fresh.seasons.any { it.number == _state.value.season }) _state.value.season else fresh.seasons.firstOrNull()?.number ?: 1
                _state.update { it.copy(detail = fresh, detailLoading = false, detailError = null, season = season) }
                if (card.kind == MediaKind.TV) loadSeason(card.id, season)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(detailLoading = false, detailError = e.message ?: "Couldn't open this title") }
            }
        }
    }

    private fun loadSeason(tvId: Int, season: Int) {
        seasonJob?.cancel()
        _state.update { it.copy(season = season, episodes = emptyList(), episodesLoading = true, episodesError = null) }
        seasonJob = scope.launch {
            try {
                val eps = vidrift.season(tvId, season)
                _state.update { it.copy(episodes = eps, episodesLoading = false, episodesError = null) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(episodesLoading = false, episodesError = e.message ?: "Couldn't load this season") }
            }
        }
    }

    fun selectSeason(season: Int) {
        val d = _state.value.detail ?: return
        if (_state.value.season == season && _state.value.episodes.isNotEmpty()) return
        loadSeason(d.card.id, season)
    }

    fun resetDetail() {
        detailJob?.cancel()
        seasonJob?.cancel()
        _state.update { it.copy(detail = null, detailLoading = false, detailError = null, episodes = emptyList(), episodesLoading = false, episodesError = null) }
    }

    fun setListed(t: RiftTitle, listed: Boolean) = scope.launch {
        _state.update { s -> s.copy(rift = s.rift?.let { r -> r.copy(myList = r.myList.filterNot { it.tmdbId == t.tmdbId && it.kind == t.kind }.let { if (listed) listOf(t) + it else it }) }) }
        if (media.on) runCatching { media.setListed(t, listed) } else store.setListed(t, listed)
        refreshFeed()
    }

    fun removeContinue(t: RiftTitle) = scope.launch {
        _state.update { s -> s.copy(rift = s.rift?.let { r -> r.copy(continueWatching = r.continueWatching.filterNot { it.tmdbId == t.tmdbId && it.kind == t.kind }) }) }
        if (media.on) runCatching { media.remove(t.tmdbId, t.kind) } else store.remove(t.tmdbId, t.kind)
        refreshFeed()
    }

    private val peeked = ConcurrentHashMap<Pair<MediaKind, Int>, MediaDetail>()

    /** A title's backdrop, genres and overview for the banner and an opened card; null if the catalogue can't be reached. */
    suspend fun peek(card: MediaCard): MediaDetail? {
        val key = card.kind to card.id
        return peeked[key] ?: try { vidrift.detail(card.kind, card.id).also { peeked[key] = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }

    /** The episode after [target] in the same season, for playing on when one ends. */
    suspend fun nextEpisode(target: WatchTarget): WatchTarget? {
        val season = target.season ?: return null
        val number = target.episode ?: return null
        val next = try { vidrift.season(target.tmdbId, season).firstOrNull { it.number == number + 1 } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        return next?.let { target.copy(episode = it.number, episodeTitle = it.name) }
    }

    // ---------------- playback ----------------

    /** The library's file on your own Rift, per title, from the last [resolve]. */
    private val serverVideos = ConcurrentHashMap<WatchTarget, RiftVideo>()

    /** Your server's copy first when it has the title; VidRift otherwise (and as the fallback if that copy won't play). */
    suspend fun resolve(target: WatchTarget): List<PlayableStream> {
        val own = media.video(target.kind.api, target.tmdbId, target.season, target.episode)
        if (own == null) { serverVideos.remove(target); return vidrift.resolveStreams(target.kind, target.tmdbId, target.season, target.episode) }
        serverVideos[target] = own
        return listOf(PlayableStream(url = own.url, kind = "file", source = "rift", subtitles = own.subtitles.map { SubtitleTrack(it.language, it.label, it.url) }))
    }

    suspend fun resolveFallback(target: WatchTarget): List<PlayableStream> {
        val primary = if (serverVideos.containsKey(target)) runCatching { vidrift.resolveStreams(target.kind, target.tmdbId, target.season, target.episode) }.getOrDefault(emptyList()) else emptyList()
        return primary + runCatching { vidrift.resolveFallbackStreams(target.kind, target.tmdbId, target.season, target.episode) }.getOrElse { if (primary.isEmpty()) throw it else emptyList() }
    }

    /** Where to continue this movie or episode, in milliseconds. */
    fun resumeMs(target: WatchTarget): Long {
        val row = _state.value.resumeFor(target.kind, target.tmdbId)?.takeIf { target.kind == MediaKind.MOVIE || (it.season == target.season && it.episode == target.episode) }
        val sec = serverVideos[target]?.resumeSec?.takeIf { it > 0 } ?: row?.positionSec ?: 0.0
        return (sec * 1000).toLong()
    }

    /** Keeps Continue Watching up to date. */
    fun progress(target: WatchTarget, positionMs: Long, durationMs: Long) {
        serverVideos[target]?.let { serverVideos[target] = it.copy(resumeSec = positionMs / 1000.0) }
        val t = RiftTitle(target.tmdbId, target.kind.api, target.title, year = target.year.toIntOrNull(), posterUrl = target.posterUrl, season = target.season, episode = target.episode, positionSec = positionMs / 1000.0, durationSec = durationMs / 1000.0)
        val local = store // whoever was watching, even if the profile changes before this is saved
        saveScope.launch {
            if (media.on) runCatching { media.progress(t, target.episodeTitle) } else local.progress(t)
            refreshFeed()
        }
    }

    /** Another profile on this device: its own Continue Watching and My List. */
    fun useStore(next: WatchStore) {
        store = next
        accountChanged()
    }

    /** Signed out, or changed account or profile: forget what came from the old one. */
    fun accountChanged() {
        owner++
        serverVideos.clear()
        picksJob?.cancel()
        picksFrom = null
        _state.update { it.copy(rift = null, picks = emptyList()) }
        refreshFeed()
    }
}
