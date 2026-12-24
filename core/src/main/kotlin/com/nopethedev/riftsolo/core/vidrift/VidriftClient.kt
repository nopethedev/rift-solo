package com.nopethedev.riftsolo.core.vidrift

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * VidRift client: browses the TMDB catalogue through a public TMDB addon API (`tmdb.elfhosted.com`), and resolves
 * playable HLS/MP4 streams the same way Rift's webdl does: VidRift embed first (`embedMeta`, with the
 * `embed.vidrift.in` mirror when `.net` is blocked), then PrimeSrc's API + the host adapters as fallback.
 *
 * vidrift.net has no public TMDB catalogue proxy: `/api/tmdb?path=…` answers HTTP 400 with `{"seasons":[]}` for every
 * path. It is a TV-seasons endpoint, not a catalogue. The catalogue therefore comes from the TMDB addon API instead.
 * No Cloudflare challenge is solved here: a 403 becomes one clear message.
 */
class VidriftClient(
    private val http: OkHttpClient = defaultHttp(),
    val catalogueBase: String = DEFAULT_CATALOGUE_BASE,
    val embedBase: String = "https://embed.vidrift.net",
    val embedMirrorBase: String = "https://embed.vidrift.in",
    val primesrcBase: String = "https://primesrc.me/api/v1",
    val userAgent: String = BROWSER_UA,
) {
    data class HttpResult(val code: Int, val body: String, val contentType: String)

    private fun one(url: String, headers: Map<String, String> = emptyMap(), acceptJson: Boolean = false): HttpResult {
        val builder = Request.Builder().url(url).header("User-Agent", userAgent)
        if (acceptJson) builder.header("Accept", "application/json")
        headers.forEach { (k, v) -> if (v.isNotEmpty()) builder.header(k, v) }
        return try {
            http.newCall(builder.build()).execute().use { r ->
                HttpResult(r.code, r.body.string(), r.header("content-type").orEmpty())
            }
        } catch (e: Exception) {
            val host = runCatching { java.net.URI(url).host }.getOrNull() ?: url
            throw VidriftException("Could not reach $host ($url): ${e.message ?: "network error"}")
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---------------- catalogue (TMDB addon API) ----------------

    /** Catalogue row URL, e.g. `…/catalog/movie/tmdb.trending.json`. */
    fun catalogueUrl(type: String, catalog: String): String =
        "${catalogueBase.trimEnd('/')}/catalog/$type/$catalog.json"

    /** Search URL, e.g. `…/catalog/movie/tmdb.search/search=breaking%20bad.json`. */
    fun searchUrl(type: String, query: String): String =
        "${catalogueBase.trimEnd('/')}/catalog/$type/tmdb.search/search=${enc(query)}.json"

    /** Title details URL, e.g. `…/meta/movie/tmdb:27205.json`. */
    fun metaUrl(kind: MediaKind, id: Int): String =
        "${catalogueBase.trimEnd('/')}/meta/${if (kind == MediaKind.MOVIE) "movie" else "series"}/tmdb:$id.json"

    private fun catalogueRaw(url: String): String {
        val res = one(
            url,
            mapOf("Accept" to "application/json", "Referer" to "${catalogueBase.trimEnd('/')}/"),
            acceptJson = true,
        )
        if (res.code !in 200..299) throw VidriftException("Catalogue request failed: HTTP ${res.code} at $url")
        return res.body
    }

    /** Home rows: trending, popular and new movies and shows. */
    suspend fun home(): List<MediaRow> = withContext(Dispatchers.IO) {
        data class RowDef(val id: String, val title: String, val type: String, val catalog: String)
        val defs = listOf(
            RowDef("trending", "Trending this week", "movie", "tmdb.trending"),
            RowDef("movies_popular", "Popular movies", "movie", "tmdb.top"),
            RowDef("movies_new", "New movies", "movie", "tmdb.latest"),
            RowDef("tv_popular", "Popular shows", "series", "tmdb.top"),
            RowDef("tv_new", "New shows", "series", "tmdb.latest"),
        )
        // First call fails fast when the catalogue is unreachable.
        val firstBody = catalogueRaw(catalogueUrl(defs.first().type, defs.first().catalog))
        val first = VidriftMeta.parseStremioCards(firstBody)
        if (first.isEmpty()) throw VidriftException("The catalogue sent an unexpected answer.")
        val rest = coroutineScope {
            defs.drop(1).map { d ->
                async {
                    runCatching {
                        val body = catalogueRaw(catalogueUrl(d.type, d.catalog))
                        val cards = VidriftMeta.parseStremioCards(body)
                        MediaRow(d.id, d.title, items = cards).takeIf { cards.isNotEmpty() }
                    }.getOrNull()
                }
            }.awaitAll()
        }
        buildList {
            add(MediaRow("trending", "Trending this week", items = first))
            rest.filterNotNull().forEach { add(it) }
        }
    }

    /** One page of a catalogue narrowed to a genre; empty when the catalogue can't answer. */
    suspend fun byGenre(kind: MediaKind, genre: String, page: Int = 1): List<MediaCard> = withContext(Dispatchers.IO) {
        val type = if (kind == MediaKind.MOVIE) "movie" else "series"
        val skip = if (page > 1) "&skip=${(page - 1) * 20}" else ""
        runCatching { VidriftMeta.parseStremioCards(catalogueRaw("${catalogueBase.trimEnd('/')}/catalog/$type/tmdb.top/genre=${enc(genre)}$skip.json")) }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): List<MediaCard> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val attempts = coroutineScope {
            listOf("movie", "series").map { type ->
                async { runCatching { VidriftMeta.parseStremioCards(catalogueRaw(searchUrl(type, q))) } }
            }.awaitAll()
        }
        val merged = attempts.mapNotNull { it.getOrNull() }.flatten().distinctBy { it.kind to it.id }
        if (merged.isEmpty()) attempts.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        merged
    }

    suspend fun detail(kind: MediaKind, id: Int): MediaDetail = withContext(Dispatchers.IO) {
        val payload = catalogueRaw(metaUrl(kind, id))
        VidriftMeta.parseStremioDetail(payload, kind) ?: throw VidriftException("Could not read the title details.")
    }

    suspend fun season(tvId: Int, seasonNumber: Int): List<EpisodeInfo> = withContext(Dispatchers.IO) {
        val payload = catalogueRaw(metaUrl(MediaKind.TV, tvId))
        val episodes = VidriftMeta.parseStremioEpisodes(payload, seasonNumber)
        if (episodes.isNotEmpty()) return@withContext episodes
        // Fallback: VidRift's own episode list on the mirror (verified live: /api/episodes/1396/1).
        val url = "${embedMirrorBase.trimEnd('/')}/api/episodes/$tvId/$seasonNumber"
        val res = one(url, mapOf("Accept" to "application/json", "Referer" to "${embedMirrorBase.trimEnd('/')}/"), acceptJson = true)
        if (res.code !in 200..299) throw VidriftException("Could not read this season: HTTP ${res.code} at $url")
        VidriftMeta.parseVidriftEpisodes(res.body, seasonNumber)
    }

    // ---------------- playback ----------------

    fun embedUrl(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null, base: String = embedBase): String {
        val b = base.trimEnd('/')
        return if (kind == MediaKind.MOVIE) "$b/embed/movie/$id"
        else "$b/embed/tv/$id/${season ?: 1}/${episode ?: 1}"
    }

    /** Resolve playable streams in order: VidRift embed (primary, then mirror), then PrimeSrc + host adapters. */
    suspend fun resolveStreams(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null): List<PlayableStream> =
        withContext(Dispatchers.IO) {
            var embedError: Exception? = null
            val embed = try {
                resolveEmbedStreams(kind, id, season, episode)
            } catch (e: Exception) {
                embedError = e
                emptyList()
            }
            if (embed.isNotEmpty()) return@withContext embed
            val fallback = try {
                resolvePrimeSrcStreams(kind, id, season, episode)
            } catch (e: Exception) {
                throw if (embedError == null) e
                else VidriftException("${embedError.message} PrimeSrc fallback: ${e.message}")
            }
            if (fallback.isNotEmpty()) return@withContext fallback
            throw embedError ?: VidriftException("No playable stream was found for this title.")
        }

    /** First playable stream (kept for callers that only need one). */
    suspend fun resolveStream(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null): PlayableStream =
        resolveStreams(kind, id, season, episode).firstOrNull()
            ?: throw VidriftException("No playable stream was found for this title.")

    /**
     * VidRift embed streams: primary `embed.vidrift.net` first, then the `embed.vidrift.in` mirror. Returns every
     * stream the first working embed page names (BigBang primary + fallback, Orion, …), in page order.
     */
    suspend fun resolveEmbedStreams(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null): List<PlayableStream> =
        withContext(Dispatchers.IO) {
            val urls = listOf(
                embedUrl(kind, id, season, episode, embedBase),
                embedUrl(kind, id, season, episode, embedMirrorBase),
            ).distinct()
            var lastError: Exception? = null
            for (url in urls) {
                try {
                    val streams = fetchEmbed(url)
                    if (streams.isNotEmpty()) return@withContext streams
                    lastError = VidriftException("VidRift's player page had no stream for this title ($url).")
                } catch (e: Exception) {
                    lastError = if (e is VidriftException) e else VidriftException("Could not open $url: ${e.message}")
                }
            }
            throw lastError ?: VidriftException("No playable stream was found for this title.")
        }

    /**
     * Extra servers for the player to try after the primary ones fail: the mirror embed and PrimeSrc host adapters.
     * Never throws; returns an empty list when nothing else resolves.
     */
    suspend fun resolveFallbackStreams(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null): List<PlayableStream> =
        withContext(Dispatchers.IO) {
            val out = LinkedHashMap<String, PlayableStream>()
            val mirror = embedUrl(kind, id, season, episode, embedMirrorBase)
            runCatching { fetchEmbed(mirror) }.getOrNull().orEmpty().forEach { out.putIfAbsent(it.url, it) }
            runCatching { resolvePrimeSrcStreams(kind, id, season, episode) }.getOrNull().orEmpty().forEach { out.putIfAbsent(it.url, it) }
            out.values.toList()
        }

    private fun fetchEmbed(url: String): List<PlayableStream> {
        // Each embed host wants its own origin as Referer; a foreign Referer gets a 403 challenge.
        val referer = runCatching { java.net.URI(url).let { "${it.scheme}://${it.authority}/" } }.getOrNull() ?: "$embedBase/"
        val res = one(url, mapOf("Referer" to referer, "Accept" to "text/html,application/xhtml+xml"))
        if (VidriftMeta.isChallenge(res.code, res.body) || res.code == 403) {
            throw VidriftException("VidRift embed returned HTTP ${res.code} (blocked) at $url", cloudflare = true)
        }
        if (res.code !in 200..299) throw VidriftException("VidRift embed returned HTTP ${res.code} at $url")
        val streams = VidriftMeta.resolveEmbedAll(res.body, url, userAgent)
        if (streams.isEmpty() && VidriftMeta.isChallenge(res.code, res.body)) {
            throw VidriftException("VidRift embed returned a challenge page at $url", cloudflare = true)
        }
        return streams
    }

    /** Rift's fallback: PrimeSrc looks up host pages, then a host adapter reads the stream from that page. */
    private fun resolvePrimeSrcStreams(kind: MediaKind, id: Int, season: Int?, episode: Int?): List<PlayableStream> {
        val query = if (kind == MediaKind.TV) "tmdb=$id&season=${season ?: 1}&episode=${episode ?: 1}&type=tv" else "tmdb=$id&type=movie"
        val listUrl = "${primesrcBase.trimEnd('/')}/s?$query"
        val listRes = one(listUrl, mapOf("Accept" to "application/json", "Referer" to "https://primesrc.me/"), acceptJson = true)
        if (configChallenge(listRes)) {
            throw VidriftException("PrimeSrc is blocked by Cloudflare (HTTP ${listRes.code}) at $listUrl", cloudflare = true)
        }
        if (listRes.code !in 200..299) throw VidriftException("PrimeSrc returned HTTP ${listRes.code} at $listUrl")
        val servers = VidriftMeta.parseSourceServers(
            VidriftMeta.parseElement(listRes.body) ?: throw VidriftException("PrimeSrc sent an unexpected answer."),
        )
        val out = LinkedHashMap<String, PlayableStream>()
        var attempts = 0
        var last: String? = null
        for (server in servers) {
            if (out.size >= 4 || attempts >= 8) break
            attempts++
            try {
                var linkUrl = "${primesrcBase.trimEnd('/')}/l?key=${enc(server.key)}"
                if (!server.token.isNullOrBlank()) linkUrl += "&token=${enc(server.token)}"
                val linkRes = one(linkUrl, mapOf("Accept" to "application/json", "Referer" to "https://primesrc.me/"), acceptJson = true)
                if (configChallenge(linkRes)) { last = "link call blocked by Cloudflare (HTTP ${linkRes.code}) at $linkUrl"; continue }
                if (linkRes.code !in 200..299) { last = "link call returned HTTP ${linkRes.code} at $linkUrl"; continue }
                val link = VidriftMeta.parseLinkPayload(VidriftMeta.parseElement(linkRes.body) ?: continue).link ?: continue
                val adapter = VidriftHosts.adapterFor(link, server.name) ?: continue
                val pageUrl = VidriftHosts.pageUrlFor(link, adapter)
                val pageRes = one(pageUrl, mapOf("Referer" to "https://primesrc.me/", "Accept" to "text/html,application/xhtml+xml"))
                if (configChallenge(pageRes)) { last = "the ${server.name} page was blocked by Cloudflare (HTTP ${pageRes.code}) at $pageUrl"; continue }
                if (pageRes.code !in 200..299) { last = "the ${server.name} page returned HTTP ${pageRes.code} at $pageUrl"; continue }
                val html = pageRes.body
                val candidates = VidriftHosts.fromPage(adapter, link, html, pageUrl)
                if (candidates.isEmpty()) {
                    // DoodStream family: finish the pass_md5 handshake when the page only carries the handshake.
                    val pass = VidriftHosts.extractDoodPass(html, pageUrl)
                    if (pass != null && adapter in setOf("dood", "vinovo", "vidara", "streamplay")) {
                        val prefixRes = one(pass.url, mapOf("Referer" to pageUrl, "Accept" to "*/*"))
                        if (prefixRes.code in 200..299 && prefixRes.body.isNotBlank() && !prefixRes.body.trim().startsWith("<")) {
                            val suffix = (1..10).map { "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".random() }.joinToString("")
                            val mp4 = VidriftHosts.buildDoodUrl(prefixRes.body, pass.token, suffix, System.currentTimeMillis() + 3_600_000)
                            out.putIfAbsent(
                                mp4,
                                PlayableStream(url = mp4, kind = "mp4", headers = headersFor(pageUrl), source = "PrimeSrc · ${server.name}", embedUrl = pageUrl),
                            )
                            continue
                        }
                    }
                    last = "${server.name} page had no playable stream at $pageUrl"
                    continue
                }
                for ((kindName, streamUrl) in candidates) {
                    if (out.size >= 4) break
                    out.putIfAbsent(
                        streamUrl,
                        PlayableStream(
                            url = streamUrl,
                            kind = kindName,
                            headers = headersFor(pageUrl),
                            source = "PrimeSrc · ${server.name}",
                            embedUrl = pageUrl,
                        ),
                    )
                }
            } catch (e: Exception) {
                last = "${server.name}: ${e.message}"
            }
        }
        if (out.isEmpty() && servers.isNotEmpty() && last != null) throw VidriftException("PrimeSrc: $last")
        return out.values.toList()
    }

    private fun configChallenge(res: HttpResult) = VidriftMeta.isChallenge(res.code, res.body) || res.code == 403

    private fun headersFor(pageUrl: String): Map<String, String> {
        val origin = runCatching { java.net.URI(pageUrl).let { "${it.scheme}://${it.authority}" } }.getOrNull()
        return buildMap {
            put("Referer", pageUrl)
            put("User-Agent", userAgent)
            if (!origin.isNullOrBlank()) put("Origin", origin)
        }
    }

    companion object {
        const val DEFAULT_CATALOGUE_BASE = "https://tmdb.elfhosted.com"
        const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
