package com.nopethedev.riftsolo.ui.watch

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
)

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
)
