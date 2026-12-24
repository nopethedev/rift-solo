package com.nopethedev.riftsolo.core.watch

import com.nopethedev.riftsolo.core.vidrift.MediaKind
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** How far into a title someone got, and when. */
@Serializable
data class Watched(val tmdbId: Int, val kind: String, val fraction: Double = 0.0, val completed: Boolean = false, val at: Long = 0)

/**
 * Rift's recommendation model (the website's `lib/taste.ts`): fold genres into a few tastes, score them from what was
 * watched (finished counts most, recent more than old) and saved to My List, and recommend from the best ones.
 */
object Recommend {
    /** [movie] / [tv] are the catalogue's genre names; null where it has none for that kind. */
    data class Genre(val key: String, val label: String, val names: List<String>, val movie: String?, val tv: String?)

    val GENRES = listOf(
        Genre("action", "Action & Adventure", listOf("Action", "Adventure", "Action & Adventure"), "Action", "Action & Adventure"),
        Genre("comedy", "Comedy", listOf("Comedy"), "Comedy", "Comedy"),
        Genre("drama", "Drama", listOf("Drama"), "Drama", "Drama"),
        Genre("scifi", "Sci-Fi & Fantasy", listOf("Science Fiction", "Fantasy", "Sci-Fi & Fantasy"), "Science Fiction", "Sci-Fi & Fantasy"),
        Genre("horror", "Horror", listOf("Horror"), "Horror", null),
        Genre("thriller", "Thriller", listOf("Thriller"), "Thriller", null),
        Genre("crime", "Crime", listOf("Crime"), "Crime", "Crime"),
        Genre("mystery", "Mystery", listOf("Mystery"), "Mystery", "Mystery"),
        Genre("animation", "Animation & Anime", listOf("Animation"), "Animation", "Animation"),
        Genre("documentary", "Documentary", listOf("Documentary"), "Documentary", "Documentary"),
        Genre("romance", "Romance", listOf("Romance"), "Romance", null),
        Genre("family", "Family", listOf("Family", "Kids"), "Family", "Family"),
        Genre("war", "War & History", listOf("War", "History", "War & Politics"), "War", "War & Politics"),
        Genre("reality", "Reality & Talk", listOf("Reality", "Talk"), null, "Reality"),
    )

    /** One title's worth of evidence. */
    data class Signal(val genres: List<String>, val weight: Double)

    private const val HALF_LIFE_DAYS = 90.0
    private const val DAY = 86_400_000.0
    const val SAVED_WEIGHT = 2.0

    /** Null when it was only an accidental start. */
    fun watchedWeight(w: Watched, now: Long): Double? {
        if (!w.completed && w.fraction < 0.1) return null
        val age = if (w.at > 0) max(0.0, (now - w.at) / DAY) else 0.0
        return (if (w.completed) 1.5 else 0.4 + w.fraction) * 0.5.pow(age / HALF_LIFE_DAYS)
    }

    /** Tastes by affinity, best first. A title's weight is spread over its tastes so many-genre titles don't dominate. */
    fun rank(signals: List<Signal>): List<Genre> {
        val scores = HashMap<String, Double>()
        for (s in signals) {
            val tastes = s.genres.mapNotNull { name -> GENRES.firstOrNull { g -> g.names.any { it.equals(name, ignoreCase = true) } } }.distinct().take(3)
            for (t in tastes) scores.merge(t.key, s.weight / sqrt(tastes.size.toDouble()), Double::plus)
        }
        return GENRES.filter { it.key in scores }.sortedByDescending { scores.getValue(it.key) }
    }

    /** Takes from the lists in turn, [weights] at a time, without repeats. */
    fun <T> blend(lists: List<List<T>>, weights: List<Int>, limit: Int, key: (T) -> Any): List<T> {
        val out = ArrayList<T>()
        val used = HashSet<Any>()
        val at = IntArray(lists.size)
        while (out.size < limit && lists.indices.any { at[it] < lists[it].size }) {
            for (i in lists.indices) repeat(weights[i]) {
                while (at[i] < lists[i].size && key(lists[i][at[i]]) in used) at[i]++
                if (at[i] < lists[i].size && out.size < limit) { val x = lists[i][at[i]++]; used += key(x); out += x }
            }
        }
        return out
    }

    fun genreName(g: Genre, kind: MediaKind) = if (kind == MediaKind.MOVIE) g.movie else g.tv
}
