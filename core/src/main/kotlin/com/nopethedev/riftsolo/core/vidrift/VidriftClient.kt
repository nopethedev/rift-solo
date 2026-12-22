package com.nopethedev.riftsolo.core.vidrift

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * VidRift client: browses the same TMDB catalogue vidrift.net proxies (`https://vidrift.net/api/tmdb?path=…`) and
 * resolves playable HLS/MP4 streams the same way Rift's webdl does: VidRift embed first (`embedMeta`, with the
 * `embed.vidrift.in` mirror when `.net` is blocked), then PrimeSrc's API + the host adapters as fallback.
 * No Cloudflare challenge is solved here: a 403 becomes one clear message.
 */
class VidriftClient(
    private val http: OkHttpClient = defaultHttp(),
    val catalogueBase: String = "https://vidrift.net",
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
                HttpResult(r.code, r.body?.string().orEmpty(), r.header("content-type").orEmpty())
            }
        } catch (e: Exception) {
            throw VidriftException("Could not reach ${runCatching { java.net.URI(url).host }.getOrNull() ?: url}. Check your connection.")
        }
    }

    private fun tmdbRaw(path: String): String {
        val url = "${catalogueBase.trimEnd('/')}/api/tmdb?path=${enc(path)}"
        val res = one(url, mapOf("Referer" to "$catalogueBase/", "Accept" to "application/json"), acceptJson = true)
        if (VidriftMeta.isChallenge(res.code, res.body) || res.code == 403)
            throw VidriftException(VidriftException.CLOUDFLARE_TEXT, cloudflare = true)
        if (res.code !in 200..299) throw VidriftException("vidrift.net returned HTTP ${res.code}.")
        return res.body
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---------------- browsing ----------------

    /** Home rows: trending, popular/new movies and popular/new shows. */
    suspend fun home(): List<MediaRow> = withContext(Dispatchers.IO) {
        val defs = listOf(
            Triple("trending", "Trending this week", "trending/all/week?language=en-US"),
            Triple("movies_popular", "Popular movies", "movie/popular?language=en-US&page=1"),
            Triple("movies_new", "New movies", "movie/now_playing?language=en-US&page=1"),
            Triple("tv_popular", "Popular shows", "tv/popular?language=en-US&page=1"),
            Triple("tv_new", "New shows", "tv/on_the_air?language=en-US&page=1"),
        )
        // First call fails fast when Cloudflare blocks this network.
        val firstBody = tmdbRaw(defs.first().third)
        val first = VidriftMeta.parseCards(VidriftMeta.parseElement(firstBody) ?: return@withContext throw VidriftException("vidrift.net sent an unexpected answer."))
        val rest = coroutineScope {
            defs.drop(1).map { d ->
                async {
                    runCatching {
                        val body = tmdbRaw(d.third)
                        MediaRow(d.first, d.second, items = VidriftMeta.parseCards(VidriftMeta.parseElement(body) ?: return@runCatching null).takeIf { it.isNotEmpty() } ?: return@runCatching null)
                    }.getOrNull()
                }
            }.awaitAll()
        }
        buildList {
            add(MediaRow("trending", "Trending this week", items = first))
            rest.filterNotNull().forEach { if (it.items.isNotEmpty()) add(it) }
        }
    }

    suspend fun search(query: String): List<MediaCard> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val body = tmdbRaw("search/multi?query=${enc(q)}&include_adult=false&language=en-US&page=1")
        VidriftMeta.parseCards(VidriftMeta.parseElement(body) ?: throw VidriftException("Search returned an unexpected answer."))
    }

    suspend fun detail(kind: MediaKind, id: Int): MediaDetail = withContext(Dispatchers.IO) {
        val body = tmdbRaw("${kind.api}/$id?language=en-US")
        val obj = VidriftMeta.parseObject(body) ?: throw VidriftException("Could not read the title details.")
        VidriftMeta.parseDetail(obj, kind)
    }

    suspend fun season(tvId: Int, seasonNumber: Int): List<EpisodeInfo> = withContext(Dispatchers.IO) {
        val body = tmdbRaw("tv/$tvId/season/$seasonNumber?language=en-US")
        VidriftMeta.parseEpisodes(VidriftMeta.parseElement(body) ?: throw VidriftException("Could not read this season."), seasonNumber)
    }

    // ---------------- playback ----------------

    fun embedUrl(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null, base: String = embedBase): String {
        val b = base.trimEnd('/')
        return if (kind == MediaKind.MOVIE) "$b/embed/movie/$id"
        else "$b/embed/tv/$id/${season ?: 1}/${episode ?: 1}"
    }

    /** Resolve a playable stream: VidRift embed (primary, then mirror), then PrimeSrc + host adapters. */
    suspend fun resolveStream(kind: MediaKind, id: Int, season: Int? = null, episode: Int? = null): PlayableStream = withContext(Dispatchers.IO) {
        val primaryUrl = embedUrl(kind, id, season, episode, embedBase)
        var embedError: Exception? = null
        for (url in listOfNotNull(primaryUrl, embedUrl(kind, id, season, episode, embedMirrorBase).takeIf { it != primaryUrl })) {
            try {
                // Each embed host wants its own origin as Referer; a foreign Referer gets a 403 challenge.
                val referer = runCatching { java.net.URI(url).let { "${it.scheme}://${it.authority}/" } }.getOrNull() ?: "$embedBase/"
                val res = one(url, mapOf("Referer" to referer, "Accept" to "text/html,application/xhtml+xml"))
                if (VidriftMeta.isChallenge(res.code, res.body) || res.code == 403) {
                    embedError = VidriftException(VidriftException.CLOUDFLARE_TEXT, cloudflare = true)
                    continue
                }
                if (res.code !in 200..299) { embedError = VidriftException("VidRift returned HTTP ${res.code}."); continue }
                VidriftMeta.resolveEmbed(res.body, url, userAgent)?.let { return@withContext it }
                embedError = VidriftException("VidRift's player page had no stream for this title.")
            } catch (e: VidriftException) { embedError = e } catch (e: Exception) { embedError = VidriftException(e.message ?: "Could not open VidRift.") }
        }
        try {
            resolveViaPrimeSrc(kind, id, season, episode)?.let { return@withContext it }
        } catch (e: Exception) {
            if (embedError == null) embedError = e
            else embedError = VidriftException("${embedError.message} PrimeSrc fallback: ${e.message}")
        }
        throw embedError ?: VidriftException("No playable stream was found for this title.")
    }

    /** Rift's fallback: PrimeSrc looks up host pages, then a host adapter reads the stream from that page. */
    private fun resolveViaPrimeSrc(kind: MediaKind, id: Int, season: Int?, episode: Int?): PlayableStream? {
        val query = if (kind == MediaKind.TV) "tmdb=$id&season=${season ?: 1}&episode=${episode ?: 1}&type=tv" else "tmdb=$id&type=movie"
        val listUrl = "${primesrcBase.trimEnd('/')}/s?$query"
        val listRes = one(listUrl, mapOf("Accept" to "application/json", "Referer" to "https://primesrc.me/"), acceptJson = true)
        if (VidriftMeta.isChallenge(listRes.code, listRes.body) || listRes.code == 403)
            throw VidriftException("primesrc.me is blocked by Cloudflare (HTTP 403).", cloudflare = true)
        if (listRes.code !in 200..299) throw VidriftException("PrimeSrc returned HTTP ${listRes.code}.")
        val servers = VidriftMeta.parseSourceServers(VidriftMeta.parseElement(listRes.body) ?: throw VidriftException("PrimeSrc sent an unexpected answer."))
        var last: String? = null
        for (server in servers) {
            val adapter = VidriftHosts.adapterForName(server.name) ?: continue
            try {
                var linkUrl = "${primesrcBase.trimEnd('/')}/l?key=${enc(server.key)}"
                if (!server.token.isNullOrBlank()) linkUrl += "&token=${enc(server.token)}"
                val linkRes = one(linkUrl, mapOf("Accept" to "application/json", "Referer" to "https://primesrc.me/"), acceptJson = true)
                if (VidriftMeta.isChallenge(linkRes.code, linkRes.body) || linkRes.code == 403) {
                    last = "primesrc.me link call was blocked by Cloudflare (HTTP 403)"
                    continue
                }
                if (linkRes.code !in 200..299) { last = "PrimeSrc link returned HTTP ${linkRes.code}"; continue }
                val link = VidriftMeta.parseLinkPayload(VidriftMeta.parseElement(linkRes.body) ?: continue).link ?: continue
                val pageUrl = VidriftHosts.pageUrlFor(link, adapter)
                val pageRes = one(pageUrl, mapOf("Referer" to "https://primesrc.me/", "Accept" to "text/html,application/xhtml+xml"))
                if (configChallenge(pageRes)) { last = "the ${server.name} page was blocked by Cloudflare"; continue }
                if (pageRes.code !in 200..299) { last = "the ${server.name} page returned HTTP ${pageRes.code}"; continue }
                val html = pageRes.body
                val candidates = VidriftHosts.fromPage(adapter, link, html, pageUrl)
                if (candidates.isEmpty()) {
                    // DoodStream family: finish the pass_md5 handshake when the page only carries the handshake.
                    val pass = VidriftHosts.extractDoodPass(html, pageUrl)
                    if (pass != null && (adapter == "dood" || adapter == "vinovo" || adapter == "vidara" || adapter == "streamplay")) {
                        val prefixRes = one(pass.url, mapOf("Referer" to pageUrl, "Accept" to "*/*"))
                        if (prefixRes.code in 200..299 && prefixRes.body.isNotBlank() && !prefixRes.body.trim().startsWith("<")) {
                            val suffix = (1..10).map { "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".random() }.joinToString("")
                            val mp4 = VidriftHosts.buildDoodUrl(prefixRes.body, pass.token, suffix, System.currentTimeMillis() + 3_600_000)
                            return PlayableStream(
                                url = mp4, kind = "mp4",
                                headers = headersFor(pageUrl), source = "PrimeSrc · ${server.name}",
                            )
                        }
                    }
                    last = "${server.name} page had no playable stream"
                    continue
                }
                val pick = candidates.firstOrNull { it.first == "hls" } ?: candidates.first()
                return PlayableStream(
                    url = pick.second,
                    kind = pick.first,
                    headers = headersFor(pageUrl),
                    source = "PrimeSrc · ${server.name}",
                    embedUrl = pageUrl,
                )
            } catch (e: Exception) {
                last = e.message
            }
        }
        if (servers.isNotEmpty() && last != null) throw VidriftException("PrimeSrc: $last")
        return null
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
