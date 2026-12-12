package com.nopethedev.riftsolo.core.player

import com.nopethedev.riftsolo.core.Track
import com.nopethedev.riftsolo.core.data.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** The queue, song and position when the app was last used, so it opens on the last song (paused). */
@Serializable
data class PlaybackSession(val queue: List<Track> = emptyList(), val index: Int = -1, val positionMs: Long = 0)

class PlaybackSessionStore(dir: File) {
    private val file = File(dir, "playback-session.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): PlaybackSession = runCatching { json.decodeFromString(PlaybackSession.serializer(), file.readText()) }.getOrDefault(PlaybackSession())

    fun save(p: PlayerState) {
        // Keep the queue around the current song, so the file stays small.
        val from = (p.index - 100).coerceAtLeast(0)
        val q = if (p.index < 0) emptyList() else p.queue.subList(from, (p.index + 200).coerceAtMost(p.queue.size))
        val s = PlaybackSession(q, if (p.index >= 0) p.index - from else -1, p.positionMs)
        synchronized(this) { runCatching { AtomicFile.write(file, json.encodeToString(PlaybackSession.serializer(), s)) } }
    }
}
