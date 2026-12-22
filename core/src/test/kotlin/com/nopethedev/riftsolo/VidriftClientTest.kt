package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Collections

/** Runs VidriftClient against a local HTTP server: request paths/headers, mirror fallback and PrimeSrc + host adapters. */
class VidriftClientTest {
    private lateinit var server: HttpServer
    private var port = 0
    private val paths = Collections.synchronizedList(mutableListOf<String>())
    private val requestHeaders = Collections.synchronizedList(mutableListOf<Map<String, String>>())

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        port = server.address.port
        server.createContext("/") { ex -> handle(ex) }
        server.start()
    }

    @After fun stop() { server.stop(0) }

    private fun handle(ex: HttpExchange) {
        val rawPath = ex.requestURI.rawPath
        val rawQuery = ex.requestURI.rawQuery.orEmpty()
        paths.add(if (rawQuery.isEmpty()) rawPath else "$rawPath?$rawQuery")
        val hs = ex.requestHeaders.entries.associate { (k, v) -> k.lowercase() to v.joinToString(",") }
        requestHeaders.add(hs)
        fun send(code: Int, body: String, type: String = "application/json") {
            val bytes = body.toByteArray()
            ex.responseHeaders.add("Content-Type", type)
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        when {
            rawPath.startsWith("/catalog/movie/tmdb.trending.json") ->
                send(200, """{"metas":[{"id":"tmdb:27205","type":"movie","name":"Inception","year":"2010","poster":"https://img/a.jpg","imdbRating":"8.4","description":"Dreams."}]}""")
            rawPath.startsWith("/catalog/movie/tmdb.top.json") ||
                rawPath.startsWith("/catalog/movie/tmdb.latest.json") ||
                rawPath.startsWith("/catalog/series/tmdb.top.json") ||
                rawPath.startsWith("/catalog/series/tmdb.latest.json") ->
                send(200, """{"metas":[{"id":"tmdb:1396","type":"series","name":"Breaking Bad","releaseInfo":"2008–2013"}]}""")
            rawPath.startsWith("/catalog/movie/tmdb.search/") ->
                send(200, """{"metas":[{"id":"tmdb:27205","type":"movie","name":"Inception"}]}""")
            rawPath.startsWith("/catalog/series/tmdb.search/") ->
                send(200, """{"metas":[{"id":"tmdb:1396","type":"series","name":"Breaking Bad"}]}""")
            rawPath == "/meta/movie/tmdb:27205.json" ->
                send(200, """{"meta":{"id":"tmdb:27205","type":"movie","name":"Inception","runtime":"2h28min","description":"Dreams."}}""")
            rawPath == "/meta/series/tmdb:1396.json" ->
                send(200, """{"meta":{"id":"tmdb:1396","type":"series","name":"Breaking Bad","runtime":"56min","videos":[{"season":1,"episode":1,"number":1,"name":"Pilot","overview":"One."},{"season":1,"episode":2,"number":2,"name":"Cat","overview":"Two."}]}}""")
            rawPath == "/primary/embed/movie/27205" -> send(403, "<html><head><title>Just a moment...</title></head><body>Verify you are human</body></html>", "text/html")
            rawPath == "/mirror/embed/movie/27205" -> send(
                200,
                """<html><body><script>var embedMeta = {"bigbangUrl":"https://cdn.example/mirror/master.m3u8","bigbangFallback":"https://cdn.example/mirror/backup.m3u8","bigbangSubtitles":[{"lang":"en","label":"English","url":"https://sub.example/en.vtt"}]};</script></body></html>""",
                "text/html",
            )
            rawPath.startsWith("/blocked1/embed/") || rawPath.startsWith("/blocked2/embed/") ->
                send(403, "<html><head><title>Just a moment...</title></head><body>Verify you are human</body></html>", "text/html")
            rawPath == "/ps/api/v1/s" -> send(200, """{"servers":[{"name":"Vidmoly","key":"k1"}]}""")
            rawPath == "/ps/api/v1/l" -> send(200, """[{"link":"http://127.0.0.1:$port/host/abc123","host":"vidmoly.to"}]""")
            rawPath == "/embed-abc123.html" -> send(
                200,
                """<html><body><script>jwplayer("v").setup({sources:[{file:"https://cdn.example/ps/master.m3u8"}]});</script></body></html>""",
                "text/html",
            )
            else -> send(404, """{"error":"not found","path":"$rawPath"}""")
        }
    }

    private fun client(): VidriftClient = VidriftClient(
        catalogueBase = "http://127.0.0.1:$port",
        embedBase = "http://127.0.0.1:$port/primary",
        embedMirrorBase = "http://127.0.0.1:$port/mirror",
        primesrcBase = "http://127.0.0.1:$port/ps/api/v1",
        userAgent = "TestUA/1.0",
    )

    @Test fun `catalogue requests use the right paths, headers and search encoding`() = runBlocking {
        val c = client()
        val rows = c.home()
        assertEquals(5, rows.size)
        assertEquals(27205, rows[0].items[0].id)
        val catalogPaths = paths.filter { it.startsWith("/catalog/") }
        assertTrue(catalogPaths.contains("/catalog/movie/tmdb.trending.json"))
        assertTrue(catalogPaths.contains("/catalog/movie/tmdb.top.json"))
        assertTrue(catalogPaths.contains("/catalog/movie/tmdb.latest.json"))
        assertTrue(catalogPaths.contains("/catalog/series/tmdb.top.json"))
        assertTrue(catalogPaths.contains("/catalog/series/tmdb.latest.json"))
        val firstHeaders = requestHeaders[paths.indexOf("/catalog/movie/tmdb.trending.json")]
        assertEquals("TestUA/1.0", firstHeaders["user-agent"])
        assertEquals("application/json", firstHeaders["accept"])
        assertEquals("http://127.0.0.1:$port/", firstHeaders["referer"])

        val found = c.search("breaking bad")
        assertEquals(listOf(27205, 1396), found.map { it.id })
        assertTrue(paths.contains("/catalog/movie/tmdb.search/search=breaking%20bad.json"))
        assertTrue(paths.contains("/catalog/series/tmdb.search/search=breaking%20bad.json"))
        assertFalse(paths.any { it.contains("%2520") })

        val movie = c.detail(MediaKind.MOVIE, 27205)
        assertEquals(148, movie.runtimeMin)
        val eps = c.season(1396, 1)
        assertEquals(listOf(1, 2), eps.map { it.number })
        assertTrue(paths.contains("/meta/movie/tmdb:27205.json"))
    }

    @Test fun `embed mirror is used when the primary embed is blocked and returns every server`() = runBlocking {
        val streams = client().resolveStreams(MediaKind.MOVIE, 27205)
        assertEquals(
            listOf("https://cdn.example/mirror/master.m3u8", "https://cdn.example/mirror/backup.m3u8"),
            streams.map { it.url },
        )
        val first = streams[0]
        assertEquals("http://127.0.0.1:$port/mirror/embed/movie/27205", first.headers["Referer"])
        assertEquals("http://127.0.0.1:$port", first.headers["Origin"])
        assertEquals("TestUA/1.0", first.headers["User-Agent"])
        assertEquals(1, first.subtitles.size)
        assertEquals("https://sub.example/en.vtt", first.subtitles[0].url)
        assertTrue(paths.contains("/primary/embed/movie/27205"))
        assertTrue(paths.contains("/mirror/embed/movie/27205"))
    }

    @Test fun `PrimeSrc and host adapters are the fallback when both embeds are blocked`() = runBlocking {
        val c = VidriftClient(
            catalogueBase = "http://127.0.0.1:$port",
            embedBase = "http://127.0.0.1:$port/blocked1",
            embedMirrorBase = "http://127.0.0.1:$port/blocked2",
            primesrcBase = "http://127.0.0.1:$port/ps/api/v1",
            userAgent = "TestUA/1.0",
        )
        val streams = c.resolveStreams(MediaKind.TV, 1396, 1, 1)
        assertEquals(1, streams.size)
        val s = streams[0]
        assertEquals("https://cdn.example/ps/master.m3u8", s.url)
        assertEquals("hls", s.kind)
        assertEquals("PrimeSrc · Vidmoly", s.source)
        assertEquals("http://127.0.0.1:$port/embed-abc123.html", s.headers["Referer"])
        assertEquals("http://127.0.0.1:$port", s.headers["Origin"])
        assertEquals("TestUA/1.0", s.headers["User-Agent"])
        assertTrue(paths.contains("/ps/api/v1/s?tmdb=1396&season=1&episode=1&type=tv"))
        assertTrue(paths.contains("/ps/api/v1/l?key=k1"))
        assertTrue(paths.contains("/embed-abc123.html"))

        val extra = client().resolveFallbackStreams(MediaKind.MOVIE, 27205)
        val urls = extra.map { it.url }
        assertTrue(urls.contains("https://cdn.example/mirror/master.m3u8"))
        assertTrue(urls.contains("https://cdn.example/ps/master.m3u8"))
    }
}
