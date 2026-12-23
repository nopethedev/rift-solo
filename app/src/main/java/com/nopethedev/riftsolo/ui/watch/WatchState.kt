package com.nopethedev.riftsolo.ui.watch

import com.nopethedev.riftsolo.core.sync.RiftFeed
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaDetail
import com.nopethedev.riftsolo.core.vidrift.MediaRow
import com.nopethedev.riftsolo.core.vidrift.MediaKind

data class WatchUiState(
    val home: List<MediaRow> = emptyList(),
    val homeLoading: Boolean = false,
    val homeError: String? = null,
    val query: String = "",
    val searchResults: List<MediaCard> = emptyList(),
    val searchLoading: Boolean = false,
    val searchError: String? = null,
    val searched: Boolean = false,
    val detail: MediaDetail? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val season: Int = 1,
    val episodes: List<EpisodeInfo> = emptyList(),
    val episodesLoading: Boolean = false,
    val episodesError: String? = null,
    /** Signed in to your own Rift: its Continue Watching, My List and library. */
    val rift: RiftFeed? = null,
) {
    fun resumeFor(kind: MediaKind, id: Int) = rift?.continueWatching?.firstOrNull { it.tmdbId == id && it.kind == kind.api }
    fun listed(kind: MediaKind, id: Int) = rift?.myList?.any { it.tmdbId == id && it.kind == kind.api } == true
}

class WatchActions(
    val openDetail: (MediaCard) -> Unit = {},
    val openSearch: () -> Unit = {},
    val back: () -> Unit = {},
    val refreshHome: () -> Unit = {},
    val query: (String) -> Unit = {},
    val submitSearch: () -> Unit = {},
    val play: (com.nopethedev.riftsolo.core.vidrift.WatchTarget) -> Unit = {},
    val selectSeason: (Int) -> Unit = {},
    val retryDetail: () -> Unit = {},
    val setListed: (RiftTitle, Boolean) -> Unit = { _, _ -> },
    val removeContinue: (RiftTitle) -> Unit = {},
)
