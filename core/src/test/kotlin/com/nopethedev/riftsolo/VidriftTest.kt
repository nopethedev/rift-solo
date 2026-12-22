package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.StreamDiagnostics
import com.nopethedev.riftsolo.core.vidrift.StreamFailure
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import com.nopethedev.riftsolo.core.vidrift.VidriftHosts
import com.nopethedev.riftsolo.core.vidrift.VidriftMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VidriftTest {
    private val embedUrl = "https://embed.vidrift.net/embed/movie/438631"
    private val embedHtml = """
        <!doctype html><html><head><title>Player</title></head><body>
        <script>var embedMeta = {"type":"movie","tmdbId":"438631",
        "bigbangUrl":"https://hazel9.example/p/66f9add21b075f04/index.m3u8?cdn=e1",
        "bigbangFallback":"https://hazel9.example/p/66f9add21b075f04/index.m3u8?cdn=pl",
        "evionUrl":"", "vexonUrl":"",
        "orionStreams":[{"url":"/api/orion/abc/master.m3u8","proxyUrl":""}],
        "bigbangSubtitles":[{"code":"bb-en","lang":"en","label":"English","url":"https://fern3.example/subs/en.vtt"}]};</script>
        </body></html>
    """.trimIndent()

    @Test fun `reads embedMeta and picks the HLS stream with subtitles`() {
        val meta = VidriftMeta.extractEmbedMeta(embedHtml)
        assertNotNull(meta)
        val stream = VidriftMeta.resolveEmbed(embedHtml, embedUrl, "TestUA/1")
        assertNotNull(stream)
        stream!!
        assertEquals("hls", stream.kind)
        assertEquals("https://hazel9.example/p/66f9add21b075f04/index.m3u8?cdn=e1", stream.url)
        assertEquals(embedUrl, stream.headers["Referer"])
        assertEquals("TestUA/1", stream.headers["User-Agent"])
        assertEquals(1, stream.subtitles.size)
        assertEquals("English", stream.subtitles[0].label)
        assertEquals("https://fern3.example/subs/en.vtt", stream.subtitles[0].url)
        assertEquals("text/vtt", stream.subtitles[0].mimeType)
    }

    @Test fun `resolves relative Orion stream against the embed URL`() {
        val html = """<html><script>window.embedMeta = {"orionStreams":[{"url":"/api/orion/x/master.m3u8"}]};</script></html>"""
        val stream = VidriftMeta.resolveEmbed(html, "https://embed.vidrift.in/embed/tv/1396/1/1", "UA")
        assertNotNull(stream)
        assertEquals("https://embed.vidrift.in/api/orion/x/master.m3u8", stream!!.url)
        assertEquals("hls", stream.kind)
    }

    @Test fun `embed page with no player returns null`() {
        assertNull(VidriftMeta.resolveEmbed("<html><title>Just a moment...</title></html>", embedUrl, "UA"))
        assertNull(VidriftMeta.extractEmbedMeta("<html><body>nothing</body></html>"))
    }

    @Test fun `embed URL shapes match Rift`() {
        val c = VidriftClient()
        assertEquals("https://embed.vidrift.net/embed/movie/438631", c.embedUrl(MediaKind.MOVIE, 438631))
        assertEquals("https://embed.vidrift.net/embed/tv/1399/1/2", c.embedUrl(MediaKind.TV, 1399, 1, 2))
        assertEquals("https://embed.vidrift.in/embed/tv/1399/2/3", c.embedUrl(MediaKind.TV, 1399, 2, 3, "https://embed.vidrift.in/"))
    }

    @Test fun `cloudflare pages are detected`() {
        assertTrue(VidriftMeta.isChallenge(403, "<!DOCTYPE html><html><title>Just a moment...</title></html>"))
        assertTrue(VidriftMeta.isChallenge(503, "<html><head><title>Attention Required! | Cloudflare</title></head></html>"))
        assertTrue(VidriftMeta.isChallenge(200, "<!doctype html><title>Just a moment...</title>"))
        assertFalse(VidriftMeta.isChallenge(200, """{"results":[{"id":1}]}"""))
    }

    @Test fun `parses vidrift nt TMDB proxy payloads into cards and detail`() {
        val root = VidriftMeta.parseElement("""{"results":[
            {"id":27205,"media_type":"movie","title":"Inception","release_date":"2010-07-15","poster_path":"/abc.jpg","backdrop_path":"/bd.jpg","vote_average":8.4,"overview":"Dreams."},
            {"id":1396,"media_type":"tv","name":"Breaking Bad","first_air_date":"2008-01-20","poster_path":"/bb.jpg","vote_average":9.5,"overview":"Chemistry."},
            {"id":999,"media_type":"person","name":"Someone"}
        ]}""")!!
        val cards = VidriftMeta.parseCards(root)
        assertEquals(2, cards.size)
        assertEquals(27205, cards[0].id)
        assertEquals(MediaKind.MOVIE, cards[0].kind)
        assertEquals("Inception", cards[0].title)
        assertEquals("2010", cards[0].year)
        assertEquals("https://image.tmdb.org/t/p/w500/abc.jpg", cards[0].posterUrl)
        assertEquals(MediaKind.TV, cards[1].kind)
        assertEquals("Breaking Bad", cards[1].title)

        val detail = VidriftMeta.parseDetail(
            VidriftMeta.parseObject("""{"id":1396,"name":"Breaking Bad","overview":"Chemistry.","first_air_date":"2008-01-20",
                "poster_path":"/bb.jpg","vote_average":9.5,"episode_run_time":[47],"genres":[{"name":"Drama"}],
                "seasons":[{"season_number":0,"name":"Specials","episode_count":1},{"season_number":1,"name":"Season 1","episode_count":7,"air_date":"2008-01-20"}]}""")!!,
            MediaKind.TV,
        )
        assertEquals("Breaking Bad", detail.card.title)
        assertEquals(listOf("Drama"), detail.genres)
        assertEquals(47, detail.runtimeMin)
        assertEquals(1, detail.seasons.size)
        assertEquals(1, detail.seasons[0].number)
        assertEquals("Season 1", detail.seasons[0].name)
        assertEquals(7, detail.seasons[0].episodeCount)

        val eps = VidriftMeta.parseEpisodes(
            VidriftMeta.parseElement("""{"episodes":[{"episode_number":2,"name":"Cat's in the Bag...","overview":"Two.","still_path":"/s2.jpg","air_date":"2008-01-27","runtime":48},{"episode_number":1,"name":"Pilot","overview":"One.","still_path":"/s1.jpg","air_date":"2008-01-20","runtime":58}]}""")!!,
            1,
        )
        assertEquals(listOf(1, 2), eps.map { it.number })
        assertEquals("Pilot", eps[0].name)
        assertEquals("https://image.tmdb.org/t/p/w300/s1.jpg", eps[0].stillUrl)
    }

    @Test fun `parses PrimeSrc server and link payloads`() {
        val servers = VidriftMeta.parseSourceServers(
            VidriftMeta.parseElement("""{"servers":[{"name":"Voe","key":"_ot5l","quality":"1080"},{"name":"Filemoon","key":"abc","token":"t1"}]}""")!!,
        )
        assertEquals(2, servers.size)
        assertEquals("Voe", servers[0].name)
        assertEquals("_ot5l", servers[0].key)
        assertEquals("t1", servers[1].token)
        val linked = VidriftMeta.parseLinkPayload(
            VidriftMeta.parseElement("""[{"link":"https://lplaygo.com/e/o786oxjyk46z","host":"luluvdoo.com","host_id":68}]""")!!,
        )
        assertEquals("https://lplaygo.com/e/o786oxjyk46z", linked.link)
        assertEquals("luluvdoo.com", linked.host)
        assertEquals("luluvdo", VidriftHosts.adapterForName("Luluvdoo"))
        assertEquals("voe", VidriftHosts.adapterForName("Voe"))
        assertEquals("vidhide", VidriftHosts.adapterForName("Filemoon"))
        assertEquals("mixdrop", VidriftHosts.adapterForName("Mixdrop"))
        assertNull(VidriftHosts.adapterForName("UnknownHost"))
    }

    @Test fun `host parsers find streams in the page markup`() {
        val jw = """<html><script>jwplayer("v").setup({sources:[{file:"https://cdn.example/master.m3u8"}]});</script></html>"""
        assertEquals("hls" to "https://cdn.example/master.m3u8", VidriftHosts.jwSources(jw, "https://primevid.to/e/abc").first())

        val mix = """<html><script>MDCore.wurl="//cdn.example/video.mp4";</script></html>"""
        assertEquals("mp4" to "https://cdn.example/video.mp4", VidriftHosts.extractMixdropSources(mix, "https://mixdrop.co/e/x").first())

        val packed = """<html><script>eval(function(p,a,c,k,e,d){return p}('a="https://cdn.example/x.m3u8"',62,1,'x'.split('|')))</script></html>"""
        assertEquals("hls", VidriftHosts.jwSources(VidriftHosts.unpackPacked(packed), "https://vidmoly.to/embed-x.html").first().first)

        val tape = """<html><div id="robotlink"></div><script>document.getElementById('robotlink').innerHTML = '//tape.example/get_video?id=1' + ('xyz&token=abcdef').substring(3);</script></html>"""
        val link = VidriftHosts.extractStreamtapeLink(tape)
        assertEquals("//tape.example/get_video?id=1&token=abcdef", link)
    }

    @Test fun `catalogue URLs use the TMDB addon shape and encode the query once`() {
        val c = VidriftClient()
        assertEquals("https://tmdb.elfhosted.com/catalog/movie/tmdb.trending.json", c.catalogueUrl("movie", "tmdb.trending"))
        assertEquals("https://tmdb.elfhosted.com/catalog/series/tmdb.top.json", c.catalogueUrl("series", "tmdb.top"))
        assertEquals(
            "https://tmdb.elfhosted.com/catalog/series/tmdb.search/search=breaking%20bad.json",
            c.searchUrl("series", "breaking bad"),
        )
        assertEquals(
            "https://tmdb.elfhosted.com/catalog/movie/tmdb.search/search=a%26b%3Dc%2Bd.json",
            c.searchUrl("movie", "a&b=c+d"),
        )
        assertEquals("https://tmdb.elfhosted.com/meta/movie/tmdb:27205.json", c.metaUrl(MediaKind.MOVIE, 27205))
        assertEquals("https://tmdb.elfhosted.com/meta/series/tmdb:1396.json", c.metaUrl(MediaKind.TV, 1396))
        val custom = VidriftClient(catalogueBase = "http://localhost:9000/")
        assertEquals("http://localhost:9000/catalog/movie/tmdb.top.json", custom.catalogueUrl("movie", "tmdb.top"))
    }

    @Test fun `parses TMDB addon cards, detail and episodes`() {
        val cards = VidriftMeta.parseStremioCards(
            """{"metas":[
                {"id":"tmdb:27205","type":"movie","name":"Inception","year":"2010","poster":"https://image.tmdb.org/t/p/w500/a.jpg","background":"https://image.tmdb.org/t/p/w1280/b.jpg","imdbRating":"8.4","description":"Dreams."},
                {"id":"tmdb:1396","type":"series","name":"Breaking Bad","releaseInfo":"2008–2013","imdbRating":"9.5"},
                {"id":"bad","type":"movie","name":"Skip me"}
            ]}""",
        )
        assertEquals(2, cards.size)
        assertEquals(27205, cards[0].id)
        assertEquals(MediaKind.MOVIE, cards[0].kind)
        assertEquals("Inception", cards[0].title)
        assertEquals("2010", cards[0].year)
        assertEquals(8.4, cards[0].rating, 0.001)
        assertEquals("https://image.tmdb.org/t/p/w500/a.jpg", cards[0].posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w1280/b.jpg", cards[0].backdropUrl)
        assertEquals("Dreams.", cards[0].overview)
        assertEquals(1396, cards[1].id)
        assertEquals(MediaKind.TV, cards[1].kind)
        assertEquals("2008", cards[1].year)

        val tvMeta = """{"meta":{"id":"tmdb:1396","type":"series","name":"Breaking Bad","description":"Chem.",
            "genre":["Drama","Crime"],"runtime":"56min","poster":"https://image.tmdb.org/t/p/w500/bb.jpg",
            "videos":[
                {"season":0,"episode":1,"number":1,"name":"Special"},
                {"season":1,"episode":1,"number":1,"name":"Pilot","overview":"One.","thumbnail":"https://img/s1.jpg","firstAired":"2008-01-20T00:00:00.000Z","runtime":"58min"},
                {"season":1,"episode":2,"number":2,"name":"Cat's in the Bag...","overview":"Two.","released":"2008-01-27T00:00:00.000Z"}
            ]}}"""
        val detail = VidriftMeta.parseStremioDetail(tvMeta, MediaKind.TV)!!
        assertEquals("Breaking Bad", detail.card.title)
        assertEquals(listOf("Drama", "Crime"), detail.genres)
        assertEquals(56, detail.runtimeMin)
        assertEquals(1, detail.seasons.size)
        assertEquals(1, detail.seasons[0].number)
        assertEquals(2, detail.seasons[0].episodeCount)
        assertEquals("2008", detail.seasons[0].year)
        val eps = VidriftMeta.parseStremioEpisodes(tvMeta, 1)
        assertEquals(listOf(1, 2), eps.map { it.number })
        assertEquals("Pilot", eps[0].name)
        assertEquals("2008-01-20", eps[0].airDate)
        assertEquals("https://img/s1.jpg", eps[0].stillUrl)
        assertEquals(58, eps[0].runtime)
        assertTrue(VidriftMeta.parseStremioEpisodes(tvMeta, 0).any { it.name == "Special" })

        val movieMeta = """{"meta":{"id":"tmdb:27205","type":"movie","name":"Inception","runtime":"2h28min","genres":["Action"]}}"""
        val movie = VidriftMeta.parseStremioDetail(movieMeta, MediaKind.MOVIE)!!
        assertEquals(148, movie.runtimeMin)
        assertEquals(listOf("Action"), movie.genres)
        assertTrue(movie.seasons.isEmpty())
        assertNull(VidriftMeta.parseStremioDetail("{\"meta\":null}", MediaKind.MOVIE))
    }

    @Test fun `parses VidRift embed episode list fallback`() {
        val eps = VidriftMeta.parseVidriftEpisodes(
            """{"season":1,"seasons":[1,2],"episodes":[{"episode":2,"name":"Cat","runtime":48,"still":"https://img/2.jpg","overview":"Two"},{"episode":1,"name":"Pilot","runtime":58,"still":"https://img/1.jpg","overview":"One"}]}""",
            1,
        )
        assertEquals(listOf(1, 2), eps.map { it.number })
        assertEquals("Pilot", eps[0].name)
        assertEquals(58, eps[0].runtime)
        assertEquals("https://img/1.jpg", eps[0].stillUrl)
        assertEquals("Two", eps[1].overview)
    }

    @Test fun `subtitles pick English and detect SRT with a query string`() {
        val html = """<html><script>var embedMeta = {"bigbangUrl":"https://cdn.example/v.m3u8",
            "bigbangSubtitles":[
                {"lang":"ar","label":"Arabic","url":"https://s.example/ar.vtt"},
                {"lang":"en","label":"English","url":"https://s.example/en.srt?token=1"},
                {"lang":"fr","label":"French","url":"https://s.example/fr.srt"}
            ]};</script></html>"""
        val streams = VidriftMeta.resolveEmbedAll(html, "https://embed.vidrift.in/embed/tv/1396/1/1", "UA/2")
        assertEquals(1, streams.size)
        val subs = streams[0].subtitles
        assertEquals(listOf("text/vtt", "application/x-subrip", "application/x-subrip"), subs.map { it.mimeType })
        assertEquals("en", VidriftMeta.preferredSubtitleLanguage(subs))
        assertEquals("ar", VidriftMeta.preferredSubtitleLanguage(listOf(subs[0])))
        assertNull(VidriftMeta.preferredSubtitleLanguage(emptyList()))
    }

    @Test fun `resolveEmbedAll returns every server in page order with headers`() {
        val streams = VidriftMeta.resolveEmbedAll(embedHtml, embedUrl, "TestUA/1")
        assertEquals(3, streams.size)
        assertEquals(
            listOf(
                "https://hazel9.example/p/66f9add21b075f04/index.m3u8?cdn=e1",
                "https://hazel9.example/p/66f9add21b075f04/index.m3u8?cdn=pl",
                "https://embed.vidrift.net/api/orion/abc/master.m3u8",
            ),
            streams.map { it.url },
        )
        assertEquals("hls", streams[0].kind)
        streams.forEach { s ->
            assertEquals(embedUrl, s.headers["Referer"])
            assertEquals("TestUA/1", s.headers["User-Agent"])
            assertEquals("https://embed.vidrift.net", s.headers["Origin"])
            assertEquals(1, s.subtitles.size)
            assertEquals("VidRift", s.source)
            assertEquals(embedUrl, s.embedUrl)
        }
        val fallbackHtml = """<html><script>var cfg = {"bigbangUrl":"https:\/\/cdn.example\/quoted.m3u8"};</script></html>"""
        val quoted = VidriftMeta.resolveEmbedAll(fallbackHtml, "https://embed.vidrift.in/embed/movie/1", "UA")
        assertEquals(1, quoted.size)
        assertEquals("https://cdn.example/quoted.m3u8", quoted[0].url)
    }

    @Test fun `host adapters recognise all domains and normalise page URLs`() {
        assertEquals("voe", VidriftHosts.adapterFor("https://voe.sx/abc123"))
        assertEquals("vidhide", VidriftHosts.adapterFor("https://vidhide.com/d/xyz"))
        assertEquals("streamtape", VidriftHosts.adapterFor("https://streamtape.com/e/id1"))
        assertEquals("dood", VidriftHosts.adapterFor("https://dood.to/e/id1"))
        assertEquals("mixdrop", VidriftHosts.adapterFor("https://mixdrop.co/e/id1"))
        assertEquals("primevid", VidriftHosts.adapterFor("https://primevid.to/e/id1"))
        assertEquals("luluvdo", VidriftHosts.adapterFor("https://lplaygo.com/e/id1"))
        assertEquals("vidmoly", VidriftHosts.adapterFor("https://vidmoly.me/embed-id1.html"))
        assertEquals("vinovo", VidriftHosts.adapterFor("https://vinovo.to/e/id1"))
        assertEquals("vidara", VidriftHosts.adapterFor("https://vidara.so/e/id1"))
        assertEquals("streamplay", VidriftHosts.adapterFor("https://streamplay.to/e/id1"))
        assertNull(VidriftHosts.adapterFor("https://example.com/e/id1", "Unknown"))
        assertEquals("vidmoly", VidriftHosts.adapterFor("https://unknown.example/abc", "Vidmoly"))

        assertEquals("https://voe.sx/e/abc123", VidriftHosts.pageUrlFor("https://voe.sx/abc123", "voe"))
        assertEquals("https://voe.sx/e/abc123", VidriftHosts.pageUrlFor("https://voe.sx/e/abc123", "voe"))
        assertEquals("https://vidhide.com/e/xyz", VidriftHosts.pageUrlFor("https://vidhide.com/d/xyz", "vidhide"))
        assertEquals("https://vidhide.com/e/xyz", VidriftHosts.pageUrlFor("https://vidhide.com/xyz", "vidhide"))
        assertEquals("https://streamtape.com/v/id1", VidriftHosts.pageUrlFor("https://streamtape.com/e/id1", "streamtape"))
        assertEquals("https://dood.to/e/id1", VidriftHosts.pageUrlFor("https://dood.to/d/id1", "dood"))
        assertEquals("https://mixdrop.co/e/id1", VidriftHosts.pageUrlFor("https://mixdrop.co/f/id1", "mixdrop"))
        assertEquals("https://lplaygo.com/e/id1", VidriftHosts.pageUrlFor("https://lplaygo.com/id1", "luluvdo"))
        assertEquals("https://vinovo.to/e/id1", VidriftHosts.pageUrlFor("https://vinovo.to/id1", "vinovo"))
        assertEquals("https://vidara.to/e/id1", VidriftHosts.pageUrlFor("https://vidara.to/d/id1", "vidara"))
        assertEquals("https://streamplay.to/e/id1", VidriftHosts.pageUrlFor("https://streamplay.to/id1", "streamplay"))
        assertEquals("https://vidmoly.me/embed-id1.html", VidriftHosts.pageUrlFor("https://vidmoly.me/id1", "vidmoly"))
        assertEquals("https://vidmoly.me/embed-id1.html", VidriftHosts.pageUrlFor("https://vidmoly.me/embed-id1.html", "vidmoly"))
    }

    @Test fun `host page parsers cover voe, vidhide links, streamtape and dood family`() {
        // Build a Voe payload the same way the player does, then decode it back.
        val voeUrl = "https://cdn.voe.test/e/abc/master.m3u8"
        val step5 = java.util.Base64.getEncoder().encodeToString(voeUrl.toByteArray())
        val step4 = step5.reversed()
        val step3 = step4.map { (it.code + 3).toChar() }.joinToString("")
        val b64 = java.util.Base64.getEncoder().encodeToString(step3.toByteArray())
        val raw = buildString {
            for (ch in b64) when (ch) {
                in 'A'..'Z' -> append((((ch - 'A' + 13) % 26) + 'A'.code).toChar())
                in 'a'..'z' -> append((((ch - 'a' + 13) % 26) + 'a'.code).toChar())
                else -> append(ch)
            }
        }
        assertEquals(voeUrl, VidriftHosts.decodeVoePayload(raw))
        val voeHtml = """<html><script type="application/json">["$raw"]</script></html>"""
        assertEquals("hls" to voeUrl, VidriftHosts.fromPage("voe", "https://voe.sx/e/abc", voeHtml, "https://voe.sx/e/abc").first())

        val vidhideHtml = """<html><script>var jw = {links:{"hls4":"https://cdn.vidhide.test/master.m3u8","mp4":"https://cdn.vidhide.test/v.mp4"}};</script></html>"""
        val vidhide = VidriftHosts.fromPage("vidhide", "https://vidhide.com/e/xyz", vidhideHtml, "https://vidhide.com/e/xyz")
        assertTrue(vidhide.contains("hls" to "https://cdn.vidhide.test/master.m3u8"))
        assertTrue(vidhide.contains("mp4" to "https://cdn.vidhide.test/v.mp4"))
        val bareLinks = """<html><script>var cfg = {links:"https://cdn.vidhide.test/master.m3u8"};</script></html>"""
        assertEquals("hls" to "https://cdn.vidhide.test/master.m3u8", VidriftHosts.jwSources(bareLinks, "https://vidhide.com/e/xyz").first())

        val tapePage = """<html><script>document.getElementById('robotlink').innerHTML = '//tape.example/get_video?id=1' + ('xyz&token=abcdef').substring(3);</script></html>"""
        assertEquals("https://tape.example/get_video?id=1&token=abcdef", VidriftHosts.fromPage("streamtape", "https://streamtape.com/v/a", tapePage, "https://streamtape.com/v/a").first().second)

        val doodPage = """<html><body><script>var pass = "/pass_md5/abc/abctoken";</script></body></html>"""
        val pass = VidriftHosts.extractDoodPass(doodPage, "https://vinovo.to/e/abc")
        assertNotNull(pass)
        assertEquals("https://vinovo.to/pass_md5/abc/abctoken", pass!!.url)
        assertEquals("abctoken", pass.token)
        assertEquals(
            "https://cdn.example/prefix/suffix123?token=abctoken&expiry=1700000000000",
            VidriftHosts.buildDoodUrl("https://cdn.example/prefix/", pass.token, "suffix123", 1700000000000L),
        )
        val packedDood = """<html><script>eval(function(p,a,c,k,e,d){return p}('a="https://cdn.dood.test/v/index.m3u8"',62,1,'x'.split('|')))</script></html>"""
        for (adapter in listOf("vinovo", "vidara", "streamplay")) {
            val parsed = VidriftHosts.fromPage(adapter, "https://$adapter.to/e/abc", packedDood, "https://$adapter.to/e/abc")
            assertEquals("hls" to "https://cdn.dood.test/v/index.m3u8", parsed.first())
        }
    }

    @Test fun `stream diagnostics show URL, host and HTTP status`() {
        val f = StreamFailure("https://cdn.example/master.m3u8?token=1", StreamDiagnostics.hostOf("https://cdn.example/master.m3u8?token=1"), 403, "Invalid response code")
        val text = f.describe()
        assertTrue(text.contains("URL: https://cdn.example/master.m3u8?token=1"))
        assertTrue(text.contains("Host: cdn.example"))
        assertTrue(text.contains("HTTP status: 403"))
        assertTrue(text.contains("Reason: Invalid response code"))
        assertTrue(StreamDiagnostics.describe("bad url", null, null).contains("HTTP status: none"))
        assertEquals("unknown host", StreamDiagnostics.hostOf("not a url"))
    }
}
