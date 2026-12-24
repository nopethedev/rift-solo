package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.watch.Recommend
import com.nopethedev.riftsolo.core.watch.WatchStore
import com.nopethedev.riftsolo.core.watch.Watched
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class RecommendTest {
    @Test fun ranksWhatWasWatchedMost() {
        val ranked = Recommend.rank(listOf(
            Recommend.Signal(listOf("Science Fiction", "Action"), 1.5),
            Recommend.Signal(listOf("Sci-Fi & Fantasy"), 1.5),
            Recommend.Signal(listOf("Comedy"), 0.5),
        ))
        assertEquals(listOf("scifi", "action", "comedy"), ranked.map { it.key })
    }

    @Test fun ignoresAccidentalStartsAndFadesOldOnes() {
        val now = 400L * 86_400_000
        assertNull(Recommend.watchedWeight(Watched(1, "movie", fraction = 0.05, at = now), now))
        val fresh = Recommend.watchedWeight(Watched(1, "movie", completed = true, at = now), now)!!
        val old = Recommend.watchedWeight(Watched(1, "movie", completed = true, at = now - 90L * 86_400_000), now)!!
        assertEquals(fresh / 2, old, 1e-9)
    }

    @Test fun blendsInTurnWithoutRepeats() {
        assertEquals(listOf(1, 2, 3, 4), Recommend.blend(listOf(listOf(1, 2, 4), listOf(2, 3)), listOf(2, 1), 10) { it }.sorted())
    }

    @Test fun finishedTitlesStayInHistory() {
        val dir = Files.createTempDirectory("history").toFile()
        WatchStore(dir).progress(RiftTitle(7, "movie", "Done", positionSec = 995.0, durationSec = 1000.0))
        val store = WatchStore(dir)
        assertTrue(store.feed().continueWatching.isEmpty())
        assertTrue(store.history().single().completed)
        dir.deleteRecursively()
    }
}
