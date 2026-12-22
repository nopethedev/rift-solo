package com.nopethedev.riftsolo.core.vidrift

import kotlinx.serialization.json.JsonObject

/** Movie / TV support for the Watch section (VidRift). */
enum class MediaKind(val api: String) { MOVIE("movie"), TV("tv") }

data class MediaCard(
    val id: Int,
    val kind: MediaKind,
    val title: String,
    val year: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Double = 0.0,
    val overview: String = "",
)

data class MediaRow(val id: String, val title: String, val subtitle: String = "", val items: List<MediaCard>)

data class SeasonInfo(
    val number: Int,
    val name: String,
    val episodeCount: Int,
    val year: String = "",
    val posterUrl: String? = null,
)

data class EpisodeInfo(
    val season: Int,
    val number: Int,
    val name: String,
    val overview: String = "",
    val stillUrl: String? = null,
    val airDate: String = "",
    val runtime: Int? = null,
)

data class MediaDetail(
    val card: MediaCard,
    val overview: String = "",
    val genres: List<String> = emptyList(),
    val runtimeMin: Int? = null,
    val seasons: List<SeasonInfo> = emptyList(),
    val backdropUrl: String? = null,
)

data class SubtitleTrack(
    val language: String,
    val label: String,
    val url: String,
    val mimeType: String = "text/vtt",
)

data class PlayableStream(
    val url: String,
    val kind: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val source: String = "VidRift",
    val embedUrl: String = "",
    val meta: JsonObject? = null,
)

/** A failure that can be shown as-is in the UI. */
class VidriftException(message: String, val cloudflare: Boolean = false) : Exception(message) {
    companion object {
        const val CLOUDFLARE_TEXT =
            "vidrift.net is blocked by Cloudflare on this network (HTTP 403). " +
                "Open the app on your home network and turn off any VPN or proxy, then try again."
    }
}

/** Everything needed to start playback of a movie or one episode. */
data class WatchTarget(
    val kind: MediaKind,
    val tmdbId: Int,
    val title: String,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val posterUrl: String? = null,
    val year: String = "",
)
