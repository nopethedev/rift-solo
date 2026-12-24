package com.nopethedev.riftsolo.core.watch

import com.nopethedev.riftsolo.core.data.AtomicFile
import com.nopethedev.riftsolo.core.sync.RiftFeed
import com.nopethedev.riftsolo.core.sync.RiftTitle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Continue Watching and My List kept on this device, for when there's no Rift of your own to keep them. */
class WatchStore(dir: File, private val clock: () -> Long = System::currentTimeMillis, fileName: String = "watch.json") {
    @Serializable
    private data class Data(val watching: List<RiftTitle> = emptyList(), val myList: List<RiftTitle> = emptyList(), val history: List<Watched> = emptyList())

    private val file = File(dir, fileName)
    private val json = Json { ignoreUnknownKeys = true }
    private var data = runCatching { json.decodeFromString<Data>(file.readText()) }.getOrDefault(Data())

    private fun save(next: Data) {
        data = next
        runCatching { AtomicFile.write(file, json.encodeToString(Data.serializer(), next)) }
    }

    private fun RiftTitle.same(tmdbId: Int, kind: String) = this.tmdbId == tmdbId && this.kind == kind

    @Synchronized
    fun feed() = RiftFeed(continueWatching = data.watching, myList = data.myList)

    /** [t] was watched to here. Nearly finished means finished: it leaves the row. Newest first, one entry per title. */
    @Synchronized
    fun progress(t: RiftTitle) {
        val done = t.durationSec > 0 && (t.positionSec / t.durationSec > 0.92 || t.durationSec - t.positionSec < 90)
        val rest = data.watching.filterNot { it.same(t.tmdbId, t.kind) }
        // Kept after it leaves the row, for recommendations.
        val fraction = if (done) 1.0 else if (t.durationSec > 0) (t.positionSec / t.durationSec).coerceIn(0.0, 1.0) else 0.0
        val seen = Watched(t.tmdbId, t.kind, fraction, done, clock())
        val history = (listOf(seen) + data.history.filterNot { it.tmdbId == t.tmdbId && it.kind == t.kind }).take(80)
        save(data.copy(watching = if (done) rest else (listOf(t) + rest).take(40), history = history))
    }

    /** What was watched, newest first. Includes what has since left Continue Watching. */
    @Synchronized
    fun history(): List<Watched> = data.history

    @Synchronized
    fun remove(tmdbId: Int, kind: String) = save(data.copy(watching = data.watching.filterNot { it.same(tmdbId, kind) }))

    @Synchronized
    fun setListed(t: RiftTitle, listed: Boolean) {
        val rest = data.myList.filterNot { it.same(t.tmdbId, t.kind) }
        save(data.copy(myList = if (listed) listOf(t) + rest else rest))
    }
}
