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

    private fun subtitleMime(url: String): String {
        // Check the path, not the full URL: subtitle links often carry ?token=… or #fragment.
        val path = runCatching { java.net.URI(url).path }.getOrNull() ?: url.substringBefore('?').substringBefore('#')
        return if (path.endsWith(".srt", ignoreCase = true)) "application/x-subrip" else "text/vtt"
    }

    fun embedSubtitles(meta: JsonObject, pageUrl: String): List<SubtitleTrack> {
        val out = LinkedHashMap<String, SubtitleTrack>()
        (meta.field("bigbangSubtitles") as? JsonArray)?.forEach { row ->
            val o = row as? JsonObject ?: return@forEach
            val url = o.field("url").str()?.let { absolute(it, pageUrl) } ?: return@forEach
            val lang = o.field("lang").str() ?: "und"
            val label = o.field("label").str() ?: lang
            out.putIfAbsent(url, SubtitleTrack(lang, label, url, subtitleMime(url)))
        }
        return out.values.toList()
    }

    /** English when the embed offers it, otherwise the first track. TV embeds list Arabic first, so never just take index 0. */
    fun preferredSubtitleLanguage(subtitles: List<SubtitleTrack>): String? =
        subtitles.firstOrNull { it.language.startsWith("en", ignoreCase = true) }?.language
            ?: subtitles.firstOrNull()?.language

    private fun quotedEmbedStreams(html: String, pageUrl: String): List<Pair<String, String>> {
        val out = LinkedHashSet<Pair<String, String>>()
        for (field in URL_FIELDS) {
            val raw = Regex("[\"']${Regex.escape(field)}[\"']\\s*:\\s*[\"']([^\"']+)[\"']").find(html)?.groupValues?.get(1) ?: continue
            val url = absolute(raw.replace("\\/", "/"), pageUrl) ?: continue
            val kind = mediaKind(url) ?: continue
            out += kind to url
        }
        return out.sortedBy { if (it.first == "hls") 0 else 1 }
    }

    /** Every playable stream in the embed HTML, in page order (HLS first). Empty when the page has no player. */
    fun resolveEmbedAll(html: String, pageUrl: String, ua: String): List<PlayableStream> {
        val meta = extractEmbedMeta(html)
        val streams = if (meta != null) embedStreams(meta, pageUrl) else quotedEmbedStreams(html, pageUrl)
        if (streams.isEmpty()) return emptyList()
        val subtitles = if (meta != null) embedSubtitles(meta, pageUrl) else emptyList()
        val origin = runCatching { java.net.URI(pageUrl).let { "${it.scheme}://${it.authority}" } }.getOrNull()
        val headers = linkedMapOf("Referer" to pageUrl, "User-Agent" to ua)
        if (!origin.isNullOrBlank()) headers["Origin"] = origin
        return streams.distinctBy { it.second }.map { (kind, url) ->
            PlayableStream(
                url = url,
                kind = kind,
                headers = headers.toMap(),
                subtitles = subtitles,
                source = "VidRift",
                embedUrl = pageUrl,
                meta = meta,
            )
        }
    }

    /** Pick the first playable stream from embed HTML, or null when the page carries no player. */
    fun resolveEmbed(html: String, pageUrl: String, ua: String): PlayableStream? =
        resolveEmbedAll(html, pageUrl, ua).firstOrNull()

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

    // ---- TMDB catalogue payloads from the public TMDB addon (tmdb.elfhosted.com) ----

    private fun JsonObject.stringList(name: String): List<String> =
        (field(name) as? JsonArray)?.mapNotNull { it.str() }.orEmpty()

    private fun parseStremioCard(o: JsonObject): MediaCard? {
        val rawId = o.field("id").str() ?: return null
        val id = rawId.substringAfterLast(':').toIntOrNull()?.takeIf { it > 0 } ?: return null
        val type = o.field("type").str()?.lowercase()
        val kind = when (type) {
            "series", "tv" -> MediaKind.TV
            "movie" -> MediaKind.MOVIE
            else -> if (o.field("videos") != null) MediaKind.TV else MediaKind.MOVIE
        }
        val title = o.field("name").str() ?: return null
        val yearText = o.field("year").str() ?: o.field("releaseInfo").str() ?: o.field("released").str() ?: ""
        val year = Regex("(?:19|20)\\d{2}").find(yearText)?.value ?: ""
        val poster = o.field("poster").str()?.takeIf { it.startsWith("http") }
        val backdrop = o.field("background").str()?.takeIf { it.startsWith("http") }
        val rating = o.field("imdbRating").str()?.toDoubleOrNull() ?: o.field("vote_average").num() ?: 0.0
        val overview = o.field("description").str() ?: o.field("overview").str() ?: ""
        return MediaCard(id = id, kind = kind, title = title, year = year, posterUrl = poster, backdropUrl = backdrop, rating = rating, overview = overview)
    }

    private fun parseStremioRuntime(el: JsonElement?): Int? {
        if (el == null) return null
        val primitive = el as? JsonPrimitive
        if (primitive != null) {
            primitive.intOrNull?.takeIf { it > 0 }?.let { return it }
            primitive.doubleOrNull?.let { return it.toInt().takeIf { m -> m > 0 } }
        }
        val raw = el.str() ?: return null
        val hours = Regex("(\\d+)\\s*h", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = Regex("(\\d+)\\s*m", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val total = hours * 60 + mins
        if (total > 0) return total
        return Regex("\\d+").find(raw)?.value?.toIntOrNull()?.takeIf { it > 0 }
    }

    /** Cards from a TMDB addon catalogue payload: `{"metas":[{"id":"tmdb:27205", …}]}`. */
    fun parseStremioCards(payload: String): List<MediaCard> {
        val root = parseObject(payload) ?: return emptyList()
        val metas = root.field("metas") as? JsonArray ?: return emptyList()
        return metas.mapNotNull { (it as? JsonObject)?.let(::parseStremioCard) }
    }

    /** Title detail from `{"meta":{…}}`, including the TV season list built from its `videos` entries. */
    fun parseStremioDetail(payload: String, kind: MediaKind): MediaDetail? {
        val meta = parseObject(payload)?.field("meta") as? JsonObject ?: return null
        val card = parseStremioCard(meta) ?: return null
        val seasons = (meta.field("videos") as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?.filter { (it.field("season").int() ?: 0) > 0 }
            ?.groupBy { it.field("season").int() ?: 0 }
            ?.toSortedMap()
            ?.map { (number, rows) ->
                val first = rows.minByOrNull { it.field("episode").int() ?: it.field("number").int() ?: 0 }
                val date = (first?.field("firstAired").str() ?: first?.field("released").str() ?: "").take(10)
                SeasonInfo(number = number, name = "Season $number", episodeCount = rows.size, year = date.take(4))
            }.orEmpty()
        val genres = meta.stringList("genre").ifEmpty { meta.stringList("genres") }
        // The catalogue's own logo, else Metahub's, which is free and needs no key.
        val logo = meta.field("logo").str()?.takeIf { it.startsWith("http") }?.replace("/t/p/original/", "/t/p/w500/") // drawn small
            ?: meta.field("imdb_id").str()?.takeIf { it.matches(Regex("tt\\d+")) }?.let { "https://images.metahub.space/logo/medium/$it/img" }
        return MediaDetail(
            card = card.copy(kind = kind),
            logoUrl = logo,
            overview = card.overview,
            genres = genres,
            runtimeMin = parseStremioRuntime(meta.field("runtime")),
            seasons = seasons,
            backdropUrl = card.backdropUrl,
        )
    }

    /** Episodes for one season from the `videos` array of a TMDB addon meta payload. */
    fun parseStremioEpisodes(payload: String, season: Int): List<EpisodeInfo> {
        val meta = parseObject(payload)?.field("meta") as? JsonObject ?: return emptyList()
        val videos = meta.field("videos") as? JsonArray ?: return emptyList()
        return videos.mapNotNull { row ->
            val o = row as? JsonObject ?: return@mapNotNull null
            if ((o.field("season").int() ?: 0) != season) return@mapNotNull null
            val number = o.field("episode").int() ?: o.field("number").int() ?: return@mapNotNull null
            EpisodeInfo(
                season = season,
                number = number,
                name = o.field("name").str() ?: "Episode $number",
                overview = o.field("overview").str() ?: o.field("description").str() ?: "",
                stillUrl = o.field("thumbnail").str(),
                airDate = (o.field("firstAired").str() ?: o.field("released").str() ?: "").take(10),
                runtime = parseStremioRuntime(o.field("runtime")),
            )
        }.sortedBy { it.number }
    }

    fun posterUrl(path: String, size: String = "w500") = "https://image.tmdb.org/t/p/$size${if (path.startsWith("/") || path.isEmpty()) path else "/$path"}"
    fun backdropUrl(path: String) = posterUrl(path, "w1280")
    fun stillUrl(path: String) = posterUrl(path, "w300")

    /** Episodes from VidRift embed's own list: `{"season":1,"episodes":[{"episode":1,"name":…,"still":…}]}`. */
    fun parseVidriftEpisodes(payload: String, season: Int): List<EpisodeInfo> {
        val root = parseObject(payload) ?: return emptyList()
        val eps = root.field("episodes") as? JsonArray ?: return emptyList()
        return eps.mapNotNull { row ->
            val o = row as? JsonObject ?: return@mapNotNull null
            val number = o.field("episode").int() ?: return@mapNotNull null
            EpisodeInfo(
                season = season,
                number = number,
                name = o.field("name").str() ?: "Episode $number",
                overview = o.field("overview").str() ?: "",
                stillUrl = o.field("still").str(),
                runtime = o.field("runtime").int()?.takeIf { it > 0 },
            )
        }.sortedBy { it.number }
    }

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
