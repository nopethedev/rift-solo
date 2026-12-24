package com.nopethedev.riftsolo.core.watch

import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.WatchTarget

/** Watch's sections, as in the website's top bar. */
enum class WatchSection(val label: String) { HOME("Home"), SHOWS("TV Shows"), MOVIES("Movies"), MY_LIST("My List"), SEARCH("Search") }

/** One poster in a row. [resume] is set for Continue Watching cards. */
data class ShelfItem(val card: MediaCard, val progress: Float? = null, val label: String? = null, val inLibrary: Boolean = false, val resume: RiftTitle? = null)
data class Shelf(val id: String, val title: String, val items: List<ShelfItem>)
/** A section's page: the rotating banner on top, rows underneath. */
data class Shelves(val hero: List<ShelfItem>, val rows: List<Shelf>)

private fun RiftTitle.kindOf() = if (kind == MediaKind.TV.api) MediaKind.TV else MediaKind.MOVIE

/** What a section shows. Catalogue cards fill in the backdrops that Continue Watching and My List don't carry. */
fun WatchUiState.shelves(section: WatchSection): Shelves {
    val only = when (section) { WatchSection.SHOWS -> MediaKind.TV; WatchSection.MOVIES -> MediaKind.MOVIE; else -> null }
    val known = (home + picks).flatMap { it.items }.associateBy { it.kind to it.id }
    val owned = rift?.library.orEmpty().map { it.kindOf() to it.tmdbId }.toSet()

    fun item(card: MediaCard) = ShelfItem(card, inLibrary = (card.kind to card.id) in owned)
    fun item(t: RiftTitle, continuing: Boolean = false): ShelfItem {
        val kind = t.kindOf()
        val base = known[kind to t.tmdbId] ?: MediaCard(t.tmdbId, kind, t.title, year = t.year?.toString().orEmpty())
        val card = base.copy(posterUrl = base.posterUrl ?: t.posterUrl)
        return ShelfItem(
            card,
            progress = if (continuing && t.durationSec > 0 && t.positionSec > 0) (t.positionSec / t.durationSec).toFloat().coerceIn(0.02f, 1f) else null,
            label = if (continuing && t.season != null && t.episode != null) "S${t.season}:E${t.episode}" else null,
            inLibrary = t.onServer || (kind to t.tmdbId) in owned,
            resume = t.takeIf { continuing },
        )
    }
    fun shelf(id: String, title: String, items: List<ShelfItem>) =
        Shelf(id, title, items.filter { only == null || it.card.kind == only }.distinctBy { it.card.kind to it.card.id })

    val mine = shelf("list", "My List", rift?.myList.orEmpty().map { item(it) })
    if (section == WatchSection.MY_LIST) return Shelves(emptyList(), listOf(mine).filter { it.items.isNotEmpty() })
    if (section == WatchSection.SEARCH) return Shelves(emptyList(), listOf(shelf("search", "Results", searchResults.map { item(it) })).filter { it.items.isNotEmpty() })

    val catalogue = home.map { row -> shelf(row.id, row.title, row.items.map { item(it) }) }
    val rows = listOf(
        shelf("continue", "Continue Watching", rift?.continueWatching.orEmpty().map { item(it, continuing = true) }),
        mine,
    ) + picks.map { row -> shelf(row.id, row.title, row.items.map { item(it) }) } + listOf(
        shelf("library", "Recently Added to Your Library", rift?.library.orEmpty().map { item(it) }),
    ) + catalogue
    // The banner: what's trending, or for shows and movies the first catalogue row of that kind.
    val hero = catalogue.firstOrNull { it.items.isNotEmpty() }?.items.orEmpty().take(6)
    return Shelves(hero, rows.filter { it.items.isNotEmpty() })
}

/** What Play starts for [card]: a show carries on at the episode being watched, or starts at the beginning. */
fun WatchUiState.playTarget(card: MediaCard): WatchTarget {
    if (card.kind == MediaKind.MOVIE) return WatchTarget(card.kind, card.id, card.title, posterUrl = card.posterUrl, year = card.year)
    val resume = resumeFor(card.kind, card.id)
    return WatchTarget(card.kind, card.id, card.title, resume?.season ?: 1, resume?.episode ?: 1, null, card.posterUrl, card.year)
}
