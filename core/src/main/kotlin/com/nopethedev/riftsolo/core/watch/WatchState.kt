package com.nopethedev.riftsolo.core.watch

import com.nopethedev.riftsolo.core.sync.RiftFeed
import com.nopethedev.riftsolo.core.vidrift.EpisodeInfo
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.vidrift.MediaDetail
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.MediaRow

/** Everything the Watch screens show, on phone, TV and desktop. */
data class WatchUiState(
    val home: List<MediaRow> = emptyList(),
    /** Rows picked from what this profile watched and saved. */
    val picks: List<MediaRow> = emptyList(),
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
    /** Continue Watching, My List and (from your own Rift) its library. From the Rift when signed in to one, else this device. */
    val rift: RiftFeed? = null,
) {
    fun resumeFor(kind: MediaKind, id: Int) = rift?.continueWatching?.firstOrNull { it.tmdbId == id && it.kind == kind.api }
    fun listed(kind: MediaKind, id: Int) = rift?.myList?.any { it.tmdbId == id && it.kind == kind.api } == true
}
