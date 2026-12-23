package com.nopethedev.riftsolo.core.sync

import com.nopethedev.riftsolo.core.PlayableStream
import com.nopethedev.riftsolo.core.Track
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A movie or show in your Rift's Watch rows. [season]/[episode] and the position are set for Continue Watching. */
@Serializable
data class RiftTitle(
    val tmdbId: Int, val kind: String, val title: String = "", val year: Int? = null, val posterUrl: String? = null,
    val season: Int? = null, val episode: Int? = null, val positionSec: Double = 0.0, val durationSec: Double = 0.0, val onServer: Boolean = false,
)

@Serializable
data class RiftFeed(val continueWatching: List<RiftTitle> = emptyList(), val myList: List<RiftTitle> = emptyList(), val library: List<RiftTitle> = emptyList())

@Serializable
data class RiftSubtitle(val label: String, val language: String = "und", val url: String)

@Serializable
data class RiftVideo(val url: String, val durationSec: Double = 0.0, val resumeSec: Double = 0.0, val subtitles: List<RiftSubtitle> = emptyList())

@Serializable
private data class RiftSong(val url: String, val durationSec: Double = 0.0)

/**
 * What a self-hosted Rift adds on top of syncing: Watch (Continue Watching, My List) shared with its website, and
 * playing movies, episodes and songs from its library. Everything here does nothing unless signed in to your own Rift.
 */
class RiftMedia(private val accounts: AccountStore, private val server: RiftServer) {
    private val token get() = accounts.account.value.takeIf { it.ownServer && it.ready }?.token
    val on get() = token != null

    /** After the server couldn't be reached, playing a song doesn't wait for it again for a while. */
    @Volatile private var unreachableUntil = 0L

    /** The library's copy of [t], or null (not there, not signed in, server away): the app then finds it itself. */
    suspend fun song(t: Track): PlayableStream? {
        val token = token ?: return null
        if (System.currentTimeMillis() < unreachableUntil) return null
        return try {
            val q = "title=${server.enc(t.title)}&artist=${server.enc(t.artist.removeSuffix(" - Topic"))}" + if (t.durationSec > 0) "&durationSec=${t.durationSec}" else ""
            val s = server.json.decodeFromJsonElement(RiftSong.serializer(), server.call("GET", "v1/play/music?$q", token = token, client = server.quick))
            PlayableStream(url = server.absolute(s.url), durationSec = s.durationSec.toInt())
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            if ((e as? ServerException)?.status == 0) unreachableUntil = System.currentTimeMillis() + 60_000
            null
        }
    }

    /** The library's file for a movie or episode, with full links; null when it isn't there. */
    suspend fun video(kind: String, tmdbId: Int, season: Int?, episode: Int?): RiftVideo? {
        val token = token ?: return null
        return try {
            val q = "kind=$kind&tmdbId=$tmdbId" + (if (season != null) "&season=$season" else "") + (if (episode != null) "&episode=$episode" else "")
            val v = server.json.decodeFromJsonElement(RiftVideo.serializer(), server.call("GET", "v1/play/video?$q", token = token))
            v.copy(url = server.absolute(v.url), subtitles = v.subtitles.map { it.copy(url = server.absolute(it.url)) })
        } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }

    suspend fun feed(): RiftFeed? {
        val token = token ?: return null
        return server.json.decodeFromJsonElement(RiftFeed.serializer(), server.call("GET", "v1/watch", token = token))
    }

    suspend fun progress(t: RiftTitle, episodeName: String?) {
        val token = token ?: return
        server.call("PUT", "v1/watch/progress", buildJsonObject {
            put("tmdbId", t.tmdbId); put("kind", t.kind); put("title", t.title.ifBlank { "Untitled" })
            if (t.season != null) put("season", t.season)
            if (t.episode != null) put("episode", t.episode)
            if (t.posterUrl != null) put("posterUrl", t.posterUrl)
            if (!episodeName.isNullOrBlank()) put("episodeName", episodeName.take(300))
            put("positionSec", t.positionSec); put("durationSec", t.durationSec)
        }, token)
    }

    /** "Remove from Continue Watching". */
    suspend fun remove(tmdbId: Int, kind: String) {
        val token = token ?: return
        server.call("DELETE", "v1/watch/progress", buildJsonObject { put("tmdbId", tmdbId); put("kind", kind) }, token)
    }

    suspend fun setListed(t: RiftTitle, listed: Boolean) {
        val token = token ?: return
        server.call("PUT", "v1/watch/list", buildJsonObject {
            put("tmdbId", t.tmdbId); put("kind", t.kind); put("title", t.title); if (t.posterUrl != null) put("posterUrl", t.posterUrl); put("on", listed)
        }, token)
    }
}
