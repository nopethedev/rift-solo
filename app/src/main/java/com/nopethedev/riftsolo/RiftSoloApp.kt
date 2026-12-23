package com.nopethedev.riftsolo

import android.app.Application
import com.nopethedev.riftsolo.core.SourceProvider
import com.nopethedev.riftsolo.core.data.LibraryStore
import com.nopethedev.riftsolo.core.data.SettingsStore
import com.nopethedev.riftsolo.core.engine.Components
import com.nopethedev.riftsolo.core.engine.EngineHub
import com.nopethedev.riftsolo.core.engine.LavalinkEngine
import com.nopethedev.riftsolo.core.engine.NewPipeEngine
import com.nopethedev.riftsolo.core.player.PlayerController
import com.nopethedev.riftsolo.core.player.PlaybackSessionStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.nopethedev.riftsolo.core.data.Cache
import com.nopethedev.riftsolo.core.lyrics.LyricsService
import com.nopethedev.riftsolo.core.sync.AccountStore
import com.nopethedev.riftsolo.core.sync.RiftMedia
import com.nopethedev.riftsolo.core.sync.RiftServer
import com.nopethedev.riftsolo.core.sync.ServerCache
import com.nopethedev.riftsolo.core.sync.SyncManager
import com.nopethedev.riftsolo.core.taste.ArtistGraph
import com.nopethedev.riftsolo.core.taste.Recommender
import com.nopethedev.riftsolo.core.taste.Taste
import com.nopethedev.riftsolo.core.taste.TasteProfile
import com.nopethedev.riftsolo.core.vidrift.VidriftClient

/** Hand-wired dependencies; small enough not to need a DI framework. */
class RiftSoloApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings by lazy { SettingsStore(this) }
    val library by lazy { LibraryStore(filesDir, scope) }
    val phone by lazy { NewPipeEngine({ settings.current().providers.mapNotNull(SourceProvider::of) }) }
    val accounts by lazy { AccountStore(filesDir) }
    val server by lazy { RiftServer({ accounts.account.value.serverUrl }) }
    val cache by lazy { Cache(filesDir).also { c -> c.remote = ServerCache(server, accounts); scope.launch { c.prune() } } }
    val sync by lazy { SyncManager(accounts, library, server, device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()) }
    val lyrics by lazy { LyricsService(lavalink, cache) }
    val artists by lazy { ArtistGraph(engines, cache) }
    val lavalink by lazy { LavalinkEngine({ settings.current().enabledNodes }, cache) }
    val media by lazy { RiftMedia(accounts, server) }
    val watchProfiles by lazy { com.nopethedev.riftsolo.core.watch.WatchProfiles(filesDir) }
    val engines by lazy { EngineHub({ settings.current().engineConfig }, phone, lavalink, cache, own = { media.song(it) }) }
    val components by lazy { Components(phone, lavalink) }
    val recommender by lazy { Recommender(engines) }
    /** Rebuilt from the library on demand: cheap (a few thousand entries at most). */
    suspend fun taste(): TasteProfile = Taste.build(library.library.value, settings.current().genres)
    val playbackSession by lazy { PlaybackSessionStore(filesDir) }
    /** Watch section: VidRift catalogue (via vidrift.net) and stream resolver. Music players are separate. */
    val vidrift by lazy { VidriftClient() }
    /** Android / Android TV auto updater: checks GitHub releases in the background at launch. */
    val updater by lazy { com.nopethedev.riftsolo.updater.UpdateManager(this) }
    val player by lazy {
        PlayerController(this, engines, library, scope).apply {
            autoplay = { last, queue -> recommender.next(last, queue, taste()) }
            // Open on the last song, paused; then keep what's playing saved (every few seconds while it plays).
            val last = playbackSession.load()
            restore(last.queue, last.index, last.positionMs)
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            scope.launch(Dispatchers.IO) {
                state.drop(1).distinctUntilChanged { a, b -> a.queue == b.queue && a.index == b.index && a.isPlaying == b.isPlaying && a.positionMs / 5000 == b.positionMs / 5000 }
                    .sample(1500).collect { if (it.current != null) playbackSession.save(it) }
            }
        }
    }
    /** Called when the app goes to the background, so the exact position is kept. */
    fun saveSession() { player.state.value.takeIf { it.current != null }?.let { s -> scope.launch(Dispatchers.IO) { playbackSession.save(s) } } }
}
