package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.core.vidrift.MediaKind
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
}
