package com.nopethedev.riftsolo.ui.watch

import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.vidrift.MediaCard

typealias WatchUiState = com.nopethedev.riftsolo.core.watch.WatchUiState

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
