package com.nopethedev.riftsolo.desktop

import com.nopethedev.riftsolo.core.GENRES
import com.nopethedev.riftsolo.core.Playlist
import com.nopethedev.riftsolo.core.SourceProvider
import com.nopethedev.riftsolo.core.Track
import com.nopethedev.riftsolo.core.data.ArtistRef
import com.nopethedev.riftsolo.core.data.Cache
import com.nopethedev.riftsolo.core.data.LibraryStore
import com.nopethedev.riftsolo.core.data.Settings
import com.nopethedev.riftsolo.core.engine.EngineHub
import com.nopethedev.riftsolo.core.engine.LavalinkEngine
import com.nopethedev.riftsolo.core.engine.NewPipeEngine
import com.nopethedev.riftsolo.core.lyrics.Lyrics
import com.nopethedev.riftsolo.core.lyrics.LyricsService
import com.nopethedev.riftsolo.core.sync.AccountStore
import com.nopethedev.riftsolo.core.sync.RiftMedia
import com.nopethedev.riftsolo.core.sync.ServerProfile
import com.nopethedev.riftsolo.core.sync.RiftServer
import com.nopethedev.riftsolo.core.sync.ServerCache
import com.nopethedev.riftsolo.core.sync.SyncManager
import com.nopethedev.riftsolo.core.taste.Album
import com.nopethedev.riftsolo.core.taste.Artist
import com.nopethedev.riftsolo.core.taste.ArtistGraph
import com.nopethedev.riftsolo.core.taste.Discovery
import com.nopethedev.riftsolo.core.taste.Recommender
import com.nopethedev.riftsolo.core.taste.Taste
import com.nopethedev.riftsolo.core.taste.TasteProfile
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

@Serializable
data class HomeRow(val id: String, val title: String, val subtitle: String = "", val tracks: List<Track> = emptyList(), val loading: Boolean = false, val error: String? = null)

data class SearchState(val query: String = "", val loading: Boolean = false, val results: List<Track> = emptyList(), val error: String? = null)
data class ArtistPage(val artist: Artist, val loading: Boolean = true, val top: List<Track> = emptyList(), val albums: List<Album> = emptyList(), val related: List<Artist> = emptyList())
data class AlbumPage(val album: Album, val loading: Boolean = true, val tracks: List<Track> = emptyList(), val error: String? = null)
data class LyricsState(val open: Boolean = false, val loading: Boolean = false, val lyrics: Lyrics? = null)
data class AuthState(val open: Boolean = false, val signUp: Boolean = true, val busy: Boolean = false, val error: String? = null)

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Liked : Screen
    data object Recent : Screen
    data object Profile : Screen
    data object Settings : Screen
    data class PlaylistS(val id: String) : Screen
    data class ArtistS(val name: String) : Screen
    data class AlbumS(val album: Album) : Screen
}

/** Everything the desktop app runs on (the phone's RiftSoloApp + AppViewModel in one). */
class DesktopState(dataDir: File = AppDirs.data, vidrift: VidriftClient = VidriftClient()) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    val settingsStore = DesktopSettingsStore(dataDir)
    val settings = settingsStore.settings
    val library = LibraryStore(dataDir, scope)
    val accounts = AccountStore(dataDir)
    val server = RiftServer({ accounts.account.value.serverUrl })
    val cache = Cache(dataDir).also { c -> c.remote = ServerCache(server, accounts); scope.launch(Dispatchers.IO) { c.prune() } }
    val phone = NewPipeEngine({ settings.value.providers.mapNotNull(SourceProvider::of) })
    val lavalink = LavalinkEngine({ settings.value.enabledNodes }, cache)
    val media = RiftMedia(accounts, server)
    val engines = EngineHub({ settings.value.engineConfig }, phone, lavalink, cache, own = { media.song(it) })
    val recommender = Recommender(engines)
    val artists = ArtistGraph(engines, cache)
    val lyricsService = LyricsService(lavalink, cache)
    val sync = SyncManager(accounts, library, server, device = "Rift Solo desktop (${System.getProperty("os.name")})")
    val player = DesktopPlayer(engines, library, scope, initialVolume = settingsStore.volume)
    val discord = DiscordPresence(scope) { System.getenv("RIFT_DISCORD_APP_ID")?.takeIf { it.isNotBlank() } ?: BuildInfo.discordAppId }

    // Last queue and window (see saveSession).
    val sessionStore = SessionStore(dataDir)
    val session = sessionStore.load()
    val watch = DesktopWatch(dataDir, scope, media, vidrift)
    /** Watch and Music are two interfaces, switched from the top bar. Remembered between runs. */
    val watching = MutableStateFlow(session.watching)
    /** Set by the window so it's saved with the queue. */
    @Volatile var windowInfo: Session = session

    private val _taste = MutableStateFlow(TasteProfile())
    val taste = _taste.asStateFlow()
    val screen = MutableStateFlow<Screen>(Screen.Home)
    private val history = ArrayList<Screen>()
    val home = MutableStateFlow<List<HomeRow>>(emptyList())
    val discovery = MutableStateFlow(Discovery())
    val search = MutableStateFlow(SearchState())
    val artistPages = MutableStateFlow<Map<String, ArtistPage>>(emptyMap())
    val albumPages = MutableStateFlow<Map<Long, AlbumPage>>(emptyMap())
    val lyrics = MutableStateFlow(LyricsState())
    val auth = MutableStateFlow(AuthState())
    val consent = MutableStateFlow(false)
    private var pendingPlay: Triple<List<Track>, Int, String>? = null

    init {
        player.autoplay = { last, queue -> recommender.next(last, queue, taste()) }
        scope.launch {
            combine(library.library, settings) { l, s -> l to s.genres }.collect { (l, g) -> _taste.value = withContext(Dispatchers.Default) { Taste.build(l, g) } }
        }
        // Sync when the app opens, then shortly after the library changes.
        scope.launch { sync.sync() }
        @OptIn(FlowPreview::class)
        scope.launch { library.library.drop(1).debounce(20_000).collect { if (accounts.account.value.signedIn) sync.sync() } }
        // Signing in or out changes whose Continue Watching and My List Watch shows.
        scope.launch { accounts.account.map { it.token to it.profileName }.distinctUntilChanged().drop(1).collect { watch.controller.accountChanged() } }
        // Discord presence follows the player.
        scope.launch {
            combine(player.state.map { Triple(it.current, it.isPlaying, it.durationMs) }.distinctUntilChanged(), settings.map { it.discordPresence }.distinctUntilChanged()) { a, on -> a to on }
                .collect { (p, on) -> if (on) discord.show(p.first, p.second, player.state.value.positionMs, p.third) else discord.clear() }
        }
        // Lyrics and the cover colour follow the song (the now playing panel previews the lyrics).
        scope.launch { player.state.map { it.current }.distinctUntilChanged().collect { t -> if (t != null) { loadLyrics(t); loadColor(t) } } }
        scope.launch { settings.map { it.lyricsSource }.distinctUntilChanged().drop(1).collect { player.state.value.current?.let(::loadLyrics) } }
        player.restore(session.queue, session.index, session.positionMs, session.context)
        loadHome()
    }

    suspend fun taste(): TasteProfile = Taste.build(library.library.value, settings.value.genres)

    // ---- navigation ----
    fun go(s: Screen) { if (screen.value != s) { history += screen.value; screen.value = s }; if (history.size > 50) history.removeAt(0) }
    fun back() { history.removeLastOrNull()?.let { screen.value = it } }
    val canGoBack get() = history.isNotEmpty()

    /** Switching to Watch pauses the music, so it doesn't play on out of sight. */
    fun showWatch(on: Boolean) {
        if (on && player.state.value.isPlaying) player.toggle()
        if (!on) watch.stop()
        watching.value = on
    }

    // ---- playback ----
    fun play(queue: List<Track>, index: Int, context: String = "") {
        if (settings.value.allowAllSongs) player.play(queue, index, context) else { pendingPlay = Triple(queue, index, context); consent.value = true }
    }
    fun answerConsent(allow: Boolean) {
        consent.value = false
        val p = pendingPlay; pendingPlay = null
        if (allow) { settingsStore.update { it.copy(allowAllSongs = true) }; p?.let { player.play(it.first, it.second, it.third) } }
    }
    fun playNext(t: Track) = if (settings.value.allowAllSongs) player.playNext(t) else play(listOf(t), 0)
    fun addToQueue(t: Track) = if (settings.value.allowAllSongs) player.addToQueue(t) else play(listOf(t), 0)
    fun startRadio(t: Track) = scope.launch {
        val more = runCatching { recommender.fromSeeds(listOf(t), _taste.value, 25, emptyList()) }.getOrDefault(emptyList())
        play(listOf(t) + more, 0, "${t.title} radio")
    }
    fun setVolume(v: Int) { player.setVolume(v); settingsStore.setVolume(v) }

    // ---- library ----
    fun like(t: Track) = library.toggleLike(t)
    fun follow(name: String, a: Artist? = null) = library.toggleFollow(ArtistRef(cleanArtist(name), a?.pictureUrl, a?.deezerId))
    fun exclude(t: Track) = library.toggleExcluded(t)
    fun createPlaylist(name: String, with: Track? = null): String { val id = library.createPlaylist(name); with?.let { library.addToPlaylist(id, it) }; return id }

    fun importSpotify(link: String, done: (String?) -> Unit) = scope.launch {
        try {
            val r = engines.importSpotify(link)
            val existing = library.library.value.playlists.firstOrNull { it.importedFrom == r.link }
            val id = existing?.id ?: java.util.UUID.randomUUID().toString()
            if (existing != null) library.deletePlaylist(existing.id)
            library.addPlaylist(Playlist(id, r.name, r.tracks.distinctBy { it.id }, existing?.createdAt ?: System.currentTimeMillis(), r.artworkUrl, r.link))
            done(null); go(Screen.PlaylistS(id))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { done(e.message ?: "Import failed") }
    }

    // ---- search: 1 s after typing stops, cached queries at once ----
    private var searchJob: Job? = null
    fun setQuery(q: String) {
        searchJob?.cancel()
        search.update { it.copy(query = q, loading = q.isNotBlank(), error = null, results = if (q.isBlank()) emptyList() else it.results) }
        if (q.isBlank()) return
        searchJob = scope.launch {
            engines.cachedSearch(q)?.let { r -> search.update { it.copy(results = r, loading = false) }; return@launch }
            delay(1000)
            runSearch(q)
        }
    }
    fun submitSearch() { val q = search.value.query; if (q.isBlank()) return; searchJob?.cancel(); searchJob = scope.launch { runSearch(q) } }
    private suspend fun runSearch(q: String) {
        try { val r = engines.search(q, 25); if (search.value.query == q) search.update { it.copy(results = r, loading = false) } }
        catch (e: CancellationException) { throw e } catch (e: Exception) { if (search.value.query == q) search.update { it.copy(loading = false, error = e.message ?: "Search failed", results = emptyList()) } }
    }

    // ---- home ----
    private var homeJob: Job? = null
    private var salt = (System.currentTimeMillis() / Cache.DAY).toInt()
    fun loadHome(refresh: Boolean = false) {
        homeJob?.cancel()
        homeJob = scope.launch {
            launch {
                val cachedD = cache.get("home", "discovery", Discovery.serializer(), 12 * Cache.HOUR)
                if (cachedD != null) discovery.value = cachedD.value
                if (cachedD == null || !cachedD.fresh || refresh) runCatching { artists.discover(library.library.value, taste()) }.getOrNull()?.takeIf { it.artists.isNotEmpty() }?.let {
                    discovery.value = it; cache.put("home", "discovery", Discovery.serializer(), it)
                }
            }
            val rowsS = ListSerializer(HomeRow.serializer())
            val cached = cache.get("home", "rows", rowsS, 6 * Cache.HOUR)
            if (cached != null) { home.value = cached.value; if (cached.fresh && !refresh) return@launch }
            if (refresh) salt++
            val s = settings.value
            val profile = taste()
            val name = s.name.ifBlank { "you" }
            val rows = ArrayList<HomeRow>()
            if (profile.seeds.isNotEmpty()) {
                rows += HomeRow("foryou", "Made for $name", "Picked from what you play", loading = true)
                profile.seeds.getOrNull(salt % minOf(5, profile.seeds.size))?.let { rows += HomeRow("like:${it.id}", "More like ${it.title}", it.artist, loading = true) }
            }
            val genres = profile.topGenres.map { it.first }.filter { g -> GENRES.any { it.id == g } }.ifEmpty { s.genres.toList() }.ifEmpty { GENRES.take(3).map { it.id } }
            genres.take(4).forEach { g -> GENRES.first { it.id == g }.let { rows += HomeRow(it.id, "${it.label} mix", "Made for $name", loading = true) } }
            val old = home.value.associateBy { it.id }
            home.value = rows.map { r -> old[r.id]?.takeIf { it.tracks.isNotEmpty() }?.let { r.copy(tracks = it.tracks) } ?: r }
            rows.forEachIndexed { i, row ->
                if (i > 0 && row.id !in old) delay(1200)
                val r = try {
                    Result.success(when {
                        row.id == "foryou" -> recommender.forYou(profile, 16, salt)
                        row.id.startsWith("like:") -> recommender.fromSeeds(listOfNotNull(profile.seeds.firstOrNull { "like:${it.id}" == row.id }), profile, 16, emptyList())
                        else -> recommender.rerank(engines.search(GENRES.first { it.id == row.id }.query, 25), profile, 14)
                    })
                } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
                home.update { l -> l.map { if (it.id == row.id) it.copy(tracks = r.getOrNull()?.ifEmpty { null } ?: it.tracks, loading = false, error = r.exceptionOrNull()?.message) else it } }
            }
            home.value.filter { it.tracks.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { cache.put("home", "rows", rowsS, it.map { r -> r.copy(loading = false, error = null) }) }
        }
    }

    // ---- recommendations at the end of a playlist ----
    val recs = MutableStateFlow<Map<String, List<Track>>>(emptyMap())
    fun loadRecs(key: String, tracks: List<Track>) = scope.launch {
        runCatching { recommender.forCollection(tracks, _taste.value, 12) }.getOrNull()?.let { r -> recs.update { it + (key to r) } }
    }

    // ---- artists / albums ----
    fun openArtist(name: String, known: Artist? = null) {
        val clean = cleanArtist(name)
        val key = Taste.artistKey(clean)
        go(Screen.ArtistS(clean))
        if (artistPages.value[key]?.loading == false) return
        artistPages.update { it + (key to ArtistPage(known ?: Artist(clean))) }
        scope.launch {
            val a = known?.takeIf { it.deezerId != null } ?: runCatching { artists.findArtist(clean) }.getOrNull() ?: known ?: Artist(clean)
            val top = runCatching { artists.topTracks(a) }.getOrDefault(emptyList()).ifEmpty { runCatching { engines.search(a.name, 12) }.getOrDefault(emptyList()) }
            val albums = runCatching { artists.albums(a) }.getOrDefault(emptyList())
            val related = runCatching { artists.related(a) }.getOrDefault(emptyList())
            artistPages.update { it + (key to ArtistPage(a, false, top, albums, related)) }
        }
    }

    fun openAlbum(album: Album) {
        go(Screen.AlbumS(album))
        if (albumPages.value[album.deezerId]?.tracks?.isNotEmpty() == true) return
        albumPages.update { it + (album.deezerId to AlbumPage(album)) }
        scope.launch {
            val r = runCatching { artists.albumTracks(album) }
            albumPages.update { it + (album.deezerId to AlbumPage(album, false, r.getOrDefault(emptyList()), r.exceptionOrNull()?.let { "Couldn't load this album" })) }
        }
    }

    // ---- now playing: side panel, full screen, cover colour ----
    val nowPlayingPanel = MutableStateFlow(settingsStore.nowPlayingPanel)
    fun toggleNowPlaying() { val on = !nowPlayingPanel.value; nowPlayingPanel.value = on; settingsStore.setNowPlayingPanel(on) }
    /** The big lyrics + song view, filling the app's window (which keeps its title bar). */
    val expanded = MutableStateFlow(false)
    /** The window itself in full screen (only from the expanded view). */
    val fullscreen = MutableStateFlow(false)
    fun toggleExpanded() { val on = !expanded.value; expanded.value = on; if (!on) fullscreen.value = false }
    fun toggleFullscreen() { val on = !fullscreen.value; fullscreen.value = on; if (on) expanded.value = true }
    /** Esc: out of full screen first, then out of the expanded view. */
    fun escape(): Boolean = when {
        watching.value && watch.playing.value != null -> { watch.stop(); true }
        watching.value && watch.detailOpen.value -> { watch.closeDetail(); true }
        fullscreen.value -> { fullscreen.value = false; true }
        expanded.value -> { expanded.value = false; true }
        else -> false
    }
    /** ARGB of the current cover's main colour (darkened), for the lyrics card and full screen backdrop. */
    val coverColor = MutableStateFlow<Int?>(null)
    private val coverColors = HashMap<String, Int?>()
    private var colorJob: Job? = null
    private fun loadColor(t: Track) {
        colorJob?.cancel()
        coverColors[t.id]?.let { coverColor.value = it; return }
        coverColor.value = null
        val url = t.artworkUrl ?: t.id
        colorJob = scope.launch {
            val c = withContext(Dispatchers.IO) { colorLoader(url) }
            coverColors[t.id] = c
            if (player.state.value.current?.id == t.id) coverColor.value = c
        }
    }

    // ---- lyrics ----
    private var lyricsJob: Job? = null
    /** Swappable for tests and screenshots. */
    internal var lyricsLoader: suspend (Track) -> Lyrics = { t -> lyricsService.get(t, source = LyricsService.Source.of(settings.value.lyricsSource)) }
    internal var colorLoader: (String) -> Int? = CoverColor::fromUrl
    fun toggleLyrics() {
        val open = !lyrics.value.open
        lyrics.update { it.copy(open = open) }
        if (open && lyrics.value.lyrics == null) player.state.value.current?.let(::loadLyrics)
    }
    private fun loadLyrics(t: Track) {
        lyricsJob?.cancel()
        lyrics.update { it.copy(loading = true, lyrics = null) }
        lyricsJob = scope.launch {
            val l = runCatching { lyricsLoader(t) }.getOrNull()
            if (player.state.value.current?.id == t.id) lyrics.update { it.copy(loading = false, lyrics = l) }
        }
    }

    // ---- account ----
    fun openAuth(signUp: Boolean) { auth.value = AuthState(open = true, signUp = signUp) }
    fun submitAuth(serverUrl: String, email: String, password: String, name: String, own: Boolean = false) {
        if (auth.value.busy) return
        auth.update { it.copy(busy = true, error = null) }
        scope.launch {
            try {
                sync.setServer(normalizeServer(serverUrl))
                if (auth.value.signUp && !own) sync.signUp(email, password, name.ifBlank { settings.value.name }) else sync.signIn(email, password)
                auth.value = AuthState()
                loadHome(refresh = true)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { auth.update { it.copy(busy = false, error = e.message ?: "Couldn't reach the server") } }
        }
    }

    /** Your own Rift: picking the profile this computer is (see [SyncManager.profiles]). */
    val profilePick = MutableStateFlow(AuthState())
    fun chooseProfile(p: ServerProfile, pin: String?) {
        if (profilePick.value.busy) return
        profilePick.value = AuthState(busy = true)
        scope.launch {
            try {
                sync.chooseProfile(p, pin)
                profilePick.value = AuthState()
                loadHome(refresh = true)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { profilePick.value = AuthState(error = e.message ?: "Couldn't reach the server") }
        }
    }

    /** Your own Rift's profiles, for the dialog that manages them; null until it's opened. */
    val managed = MutableStateFlow<RiftServer.Profiles?>(null)

    fun openProfiles() {
        profilePick.value = AuthState()
        managed.value = RiftServer.Profiles(emptyList(), null)
        changeProfiles {}
    }

    /** A change on the server, then the profiles as they are now. */
    fun changeProfiles(change: suspend () -> Unit) {
        if (profilePick.value.busy) return
        profilePick.value = AuthState(busy = true)
        scope.launch {
            try {
                change()
                val now = sync.serverProfiles()
                if (managed.value != null) managed.value = now
                profilePick.value = AuthState()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { profilePick.value = AuthState(error = e.message ?: "Couldn't reach the server") }
        }
    }

    fun updateSettings(block: (Settings) -> Settings) = settingsStore.update(block)

    // ---- session: last queue and window, kept between restarts ----

    fun saveSession() {
        val p = player.state.value
        // Keep the queue around the current song, so the file stays small.
        val from = (p.index - 100).coerceAtLeast(0)
        val q = p.queue.subList(from, (p.index + 200).coerceAtMost(p.queue.size).coerceAtLeast(from))
        sessionStore.save(windowInfo.copy(queue = q, index = if (p.index >= 0) p.index - from else -1, positionMs = p.positionMs, context = p.context, watching = watching.value))
    }

    private var shutDown = false
    fun shutdown() = synchronized(this) {
        if (shutDown) return
        shutDown = true
        runCatching { saveSession() }
        runCatching { watch.stop() }
        runCatching { discord.clear(); Thread.sleep(400); discord.close() }
        runCatching { player.shutdown() }
        // Saves that were still queued (the last listen, a like a second ago) are written before the app exits.
        library.flush()
    }

    companion object {
        fun cleanArtist(a: String) = a.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "").trim()
        fun normalizeServer(s: String): String = RiftServer.normalizeUrl(s)
    }
}

object BuildInfo {
    private val props by lazy { java.util.Properties().apply { BuildInfo::class.java.getResourceAsStream("/rift-solo.properties")?.use { load(it) } } }
    val version: String get() = props.getProperty("version", "dev")
    val discordAppId: String get() = props.getProperty("discordAppId", "").takeUnless { it.startsWith("\${") }.orEmpty()
}
