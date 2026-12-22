package com.nopethedev.riftsolo.core.vidrift

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Pure parsing of the VidRift embed page and TMDB payloads (no network here). */
object VidriftMeta {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseObject(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    fun parseElement(text: String): JsonElement? = runCatching { json.parseToJsonElement(text) }.getOrNull()

    /**
     * Read the inline `var embedMeta = {...};` JSON from the embed HTML. Balanced braces with string awareness, so a
     * brace inside a title or a URL does not cut the object short.
     */
    fun extractEmbedMeta(html: String): JsonObject? {
        if (html.isEmpty()) return null
        val m = Regex("(?:window\\.)?embedMeta\\s*=\\s*").find(html) ?: return null
        val open = html.indexOf('{', m.range.last)
        if (open < 0) return null
        var depth = 0
        var quote = '\u0000'
        var escaped = false
        val limit = minOf(html.length, open + 512 * 1024)
        var i = open
        while (i < limit) {
            val ch = html[i]
            if (quote != '\u0000') {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == quote) quote = '\u0000'
                i++
                continue
            }
            if (ch == '"' || ch == '\'') { quote = ch; i++; continue }
            if (ch == '{') depth++
            else if (ch == '}') {
                depth--
                if (depth == 0) {
                    val body = html.substring(open, i + 1)
                    return parseObject(body) ?: parseObject(body.replace('\'', '"'))
                }
            }
            i++
        }
        return null
    }

    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    private fun JsonElement?.int(): Int? = (this as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
    private fun JsonElement?.num(): Double? = (this as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
    private fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.field(name: String): JsonElement? = this[name]

    private fun absolute(raw: String, baseUrl: String): String? {
        val v = raw.trim().replace("\\/", "/")
        if (v.isEmpty()) return null
        if (v.startsWith("http://") || v.startsWith("https://")) return v
        return runCatching { java.net.URI(baseUrl).resolve(v).toString() }.getOrNull()?.takeIf { it.startsWith("http") }
    }

    private fun mediaKind(url: String): String? = when {
        Regex("\\.m3u8(?:$|[?#])", RegexOption.IGNORE_CASE).containsMatchIn(url) || url.contains(".m3u8", true) -> "hls"
        Regex("\\.mp4(?:$|[?#])", RegexOption.IGNORE_CASE).containsMatchIn(url) || url.contains(".mp4", true) -> "mp4"
        else -> null
    }

    private val URL_FIELDS = listOf("bigbangUrl", "bigbangFallback", "selfhostUrl", "evionUrl", "vexonUrl")

    /** Direct streams named in embedMeta: preferred HLS first, in the same order as Rift's VidRift host adapter. */
    fun embedStreams(meta: JsonObject, pageUrl: String): List<Pair<String, String>> {
        val out = LinkedHashSet<Pair<String, String>>()
        fun add(raw: String?) {
            val url = raw?.let { absolute(it, pageUrl) } ?: return
            val kind = mediaKind(url) ?: return
            out += kind to url
        }
        for (field in URL_FIELDS) add(meta.field(field).str())
        (meta.field("orionStreams") as? JsonArray)?.forEach { row ->
            val o = row as? JsonObject ?: return@forEach
            add(o.field("url").str())
            add(o.field("proxyUrl").str())
        }
        // HLS before direct MP4, keeping the page's order inside each kind.
        return out.sortedBy { if (it.first == "hls") 0 else 1 }
    }

    fun embedSubtitles(meta: JsonObject, pageUrl: String): List<SubtitleTrack> {
        val out = LinkedHashMap<String, SubtitleTrack>()
        (meta.field("bigbangSubtitles") as? JsonArray)?.forEach { row ->
            val o = row as? JsonObject ?: return@forEach
            val url = o.field("url").str()?.let { absolute(it, pageUrl) } ?: return@forEach
            val lang = o.field("lang").str() ?: "und"
            val label = o.field("label").str() ?: lang
            val mime = when {
                url.endsWith(".srt", true) -> "application/x-subrip"
                else -> "text/vtt"
            }
            out.putIfAbsent(url, SubtitleTrack(lang, label, url, mime))
        }
        return out.values.toList()
    }

    /** Pick the playable stream from embed HTML, or null when the page carries no player. */
    fun resolveEmbed(html: String, pageUrl: String, ua: String): PlayableStream? {
        val meta = extractEmbedMeta(html) ?: return null
        val stream = embedStreams(meta, pageUrl).firstOrNull() ?: return null
        val origin = runCatching { java.net.URI(pageUrl).let { "${it.scheme}://${it.authority}" } }.getOrNull()
        val headers = linkedMapOf("Referer" to pageUrl, "User-Agent" to ua)
        if (!origin.isNullOrBlank()) headers["Origin"] = origin
        return PlayableStream(
            url = stream.second,
            kind = stream.first,
            headers = headers,
            subtitles = embedSubtitles(meta, pageUrl),
            source = "VidRift",
            embedUrl = pageUrl,
            meta = meta,
        )
    }

    // ---- TMDB payloads from vidrift.net's /api/tmdb proxy ----

    fun parseCards(root: JsonElement): List<MediaCard> {
        val results = (root as? JsonObject)?.field("results") as? JsonArray ?: return emptyList()
        return results.mapNotNull { parseCard(it as? JsonObject ?: return@mapNotNull null) }
    }

    fun parseCard(o: JsonObject): MediaCard? {
        val id = o.field("id").int()?.takeIf { it > 0 } ?: return null
        val mediaType = o.field("media_type").str()?.lowercase()
            ?: if (o.field("first_air_date") != null || o.field("name") != null) "tv" else "movie"
        val kind = when (mediaType) {
            "movie" -> MediaKind.MOVIE
            "tv" -> MediaKind.TV
            else -> return null // people / collections in multi-search
        }
        val title = o.field("title").str() ?: o.field("name").str() ?: return null
        val date = o.field("release_date").str() ?: o.field("first_air_date").str() ?: ""
        val poster = o.field("poster_path").str()?.let { posterUrl(it) }
        val backdrop = o.field("backdrop_path").str()?.let { backdropUrl(it) }
        return MediaCard(
            id = id,
            kind = kind,
            title = title,
            year = date.take(4),
            posterUrl = poster,
            backdropUrl = backdrop,
            rating = o.field("vote_average").num() ?: 0.0,
            overview = o.field("overview").str() ?: "",
        )
    }

    fun parseDetail(o: JsonObject, kind: MediaKind): MediaDetail {
        val card = parseCard(JsonObject(o + ("media_type" to JsonPrimitive(kind.api)))) ?: MediaCard(
            id = o.field("id").int() ?: 0, kind = kind,
            title = o.field("title").str() ?: o.field("name").str() ?: "",
        )
        val genres = (o.field("genres") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.field("name").str() }.orEmpty()
        val runtime = o.field("runtime").int()
            ?: (o.field("episode_run_time") as? JsonArray)?.firstOrNull()?.int()
        val seasons = (o.field("seasons") as? JsonArray)?.mapNotNull { row ->
            val s = row as? JsonObject ?: return@mapNotNull null
            val number = s.field("season_number").int() ?: return@mapNotNull null
            if (number < 1) return@mapNotNull null
            SeasonInfo(
                number = number,
                name = s.field("name").str() ?: "Season $number",
                episodeCount = s.field("episode_count").int() ?: 0,
                year = (s.field("air_date").str() ?: "").take(4),
                posterUrl = s.field("poster_path").str()?.let { posterUrl(it) },
            )
        }?.sortedBy { it.number }.orEmpty()
        return MediaDetail(
            card = card,
            overview = o.field("overview").str() ?: "",
            genres = genres,
            runtimeMin = runtime?.takeIf { it > 0 },
            seasons = seasons,
            backdropUrl = card.backdropUrl,
        )
    }

    fun parseEpisodes(root: JsonElement, season: Int): List<EpisodeInfo> {
        val o = root as? JsonObject ?: return emptyList()
        val eps = o.field("episodes") as? JsonArray ?: return emptyList()
        return eps.mapNotNull { row ->
            val e = row as? JsonObject ?: return@mapNotNull null
            val number = e.field("episode_number").int() ?: return@mapNotNull null
            EpisodeInfo(
                season = season,
                number = number,
                name = e.field("name").str() ?: "Episode $number",
                overview = e.field("overview").str() ?: "",
                stillUrl = e.field("still_path").str()?.let { stillUrl(it) },
                airDate = e.field("air_date").str() ?: "",
                runtime = e.field("runtime").int()?.takeIf { it > 0 },
            )
        }.sortedBy { it.number }
    }

    fun posterUrl(path: String, size: String = "w500") = "https://image.tmdb.org/t/p/$size${if (path.startsWith("/") || path.isEmpty()) path else "/$path"}"
    fun backdropUrl(path: String) = posterUrl(path, "w1280")
    fun stillUrl(path: String) = posterUrl(path, "w300")

    // ---- PrimeSrc JSON responses ----

    data class SourceServer(val name: String, val key: String, val token: String? = null)

    fun parseSourceServers(root: JsonElement): List<SourceServer> {
        val list: List<JsonElement> = when (root) {
            is JsonArray -> root
            is JsonObject -> (root.field("servers") as? JsonArray)?.toList() ?: listOf(root)
            else -> emptyList()
        }
        return list.mapNotNull { row ->
            val o = row as? JsonObject ?: return@mapNotNull null
            val inner = (o.field("data") as? JsonObject) ?: o
            val name = inner.field("name").str() ?: return@mapNotNull null
            val key = inner.field("key").str() ?: return@mapNotNull null
            SourceServer(name, key, inner.field("token").str())
        }
    }

    data class LinkPayload(val link: String?, val host: String?)

    fun parseLinkPayload(root: JsonElement): LinkPayload {
        val rows: List<JsonElement> = when (root) {
            is JsonArray -> root
            is JsonObject -> listOf(root)
            else -> emptyList()
        }
        for (row in rows) {
            val o = row as? JsonObject ?: continue
            val inner = (o.field("data") as? JsonObject) ?: o
            val link = inner.field("link").str() ?: continue
            return LinkPayload(link, inner.field("host").str())
        }
        return LinkPayload(null, null)
    }

    /** Looks like a Cloudflare / DDoS-Guard challenge page instead of the data we asked for. */
    fun isChallenge(status: Int, body: String): Boolean {
        val head = body.take(8000)
        if (head.contains("cf-mitigated", true) && head.contains("challenge", true)) return true
        if (Regex("<title>\\s*(?:just a moment|attention required|ddos-guard|access denied)", RegexOption.IGNORE_CASE).containsMatchIn(head)) return true
        if (status == 403 && (head.contains("<html", true) || head.contains("<!doctype html", true))) return true
        return false
    }
}
