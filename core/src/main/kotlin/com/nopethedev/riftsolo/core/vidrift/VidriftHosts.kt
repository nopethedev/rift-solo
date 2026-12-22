package com.nopethedev.riftsolo.core.vidrift

/**
 * Host page parsers ported from Rift's webdl host adapters (src/server/webdl/hosts): Voe, Vidhide/Filemoon, Streamtape,
 * DoodStream, Mixdrop, PrimeVid, Vidmoly and Luluvdoo. Pure string work so it can be unit-tested offline; the client
 * does the HTTP calls and the DoodStream pass_md5 handshake.
 */
object VidriftHosts {
    private val HOST_KEYS = listOf(
        "voe" to listOf("voe.sx", "voe.to", "voe.cx", "voe.lol", "voe.si"),
        "vidhide" to listOf("vidhide.com", "vidhide.pro", "vidhidevip.com", "vidhideplus.com", "vidhidepre.com", "vidhidehub.com", "vidhidefast.com", "filemoon.sx", "filemoon.to", "filemoon.in", "filemoon.ws", "filemoon.nl", "moonfile.cc"),
        "streamtape" to listOf("streamtape.com", "streamtape.to", "streamtape.net", "streamtape.xyz", "streamtape.site", "shavetape.cash", "tapecontent.net"),
        "dood" to listOf("dood.to", "dood.wf", "dood.watch", "dood.so", "doods.pro", "d0000d.com", "d000d.com", "ds2play.com", "dood.ws", "dood.la", "dood.li", "dood.yt", "dood.re", "dood.pm", "dood.sh", "dooood.com", "doodstream.com", "doodstream.to", "playmogo.com", "my3cloud.com", "my3cloud.net"),
        "mixdrop" to listOf("mixdrop.co", "mixdrop.to", "mixdrop.ag", "mixdrop.bz", "mixdrop.ch", "mixdrop.club", "mixdrop.si", "mixdrop.sx", "mixdrop.vc", "mixdrop.watch", "mixdrop.ps", "m1xdrop.co"),
        "primevid" to listOf("primevid.to", "primevid.net", "primevid.cc", "primevid.pro", "primevid.stream"),
        "luluvdo" to listOf("luluvdo.com", "luluvdoo.com", "luluvdo.to", "luluvdoo.to", "lplaygo.com", "lplaygo.to"),
        "vidmoly" to listOf("vidmoly.to", "vidmoly.me", "vidmoly.net", "vidmoly.biz", "vidmoly.cfd"),
        "vinovo" to listOf("vinovo.to", "vinovo.si", "vinovo.me", "vinovo.bz"),
        "vidara" to listOf("vidara.to", "vidara.so", "vidara.si"),
        "streamplay" to listOf("streamplay.to", "streamplay.pw", "streamplay.cc", "streamplay.cfd"),
    )

    private fun hostOf(url: String): String = runCatching { java.net.URI(url).host ?: "" }.getOrDefault("").lowercase()

    /** Which adapter family handles this link, by host name first, then by the source's display name. */
    fun adapterFor(url: String, sourceName: String? = null): String? {
        val host = hostOf(url)
        if (host.isNotEmpty()) {
            HOST_KEYS.forEach { (id, domains) -> if (domains.any { host == it || host.endsWith(".$it") }) return id }
        }
        val s = sourceName?.lowercase()?.replace(Regex("[^a-z0-9]"), "") ?: return null
        if (s.isEmpty()) return null
        return when {
            "voe" in s -> "voe"
            "streamtape" in s -> "streamtape"
            "dood" in s -> "dood"
            "mixdrop" in s -> "mixdrop"
            "vidhide" in s || "filemoon" in s -> "vidhide"
            "primevid" in s -> "primevid"
            "luluvdo" in s || "lplaygo" in s -> "luluvdo"
            "vidmoly" in s -> "vidmoly"
            "vinovo" in s -> "vinovo"
            "vidara" in s -> "vidara"
            "streamplay" in s -> "streamplay"
            else -> null
        }
    }

    /** Source server display name → adapter id, for PrimeSrc's server rows. */
    fun adapterForName(name: String): String? = adapterFor("", name)

    private fun absolutise(raw: String, pageUrl: String): String? {
        val v = raw.trim().replace("&amp;", "&").replace("\\/", "/")
        if (v.isEmpty()) return null
        if (v.startsWith("http://") || v.startsWith("https://")) return v
        if (v.startsWith("//")) return "https:$v"
        return runCatching { java.net.URI(pageUrl).resolve(v).toString() }.getOrNull()?.takeIf { it.startsWith("http") }
    }

    private fun kindOf(v: String): String? = when {
        Regex("\\.m3u8(?:$|[?#])", RegexOption.IGNORE_CASE).containsMatchIn(v) || v.contains(".m3u8", true) -> "hls"
        Regex("\\.mp4(?:$|[?#])", RegexOption.IGNORE_CASE).containsMatchIn(v) || v.contains(".mp4", true) -> "mp4"
        else -> null
    }

    // ---- Dean Edwards packer (Vidmoly / Luluvdoo) ----

    fun unpackPacked(html: String): String {
        val re = Regex("eval\\(\\s*function\\s*\\(p\\s*,\\s*a\\s*,\\s*c\\s*,\\s*k\\s*,\\s*e\\s*,\\s*[dr]\\s*\\)[\\s\\S]*?\\}\\s*\\(\\s*'([\\s\\S]*?)'\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*'([\\s\\S]*?)'\\s*\\.split\\(\\s*'\\|'\\s*\\)")
        return re.replace(html) { m ->
            val a = m.groupValues[2].toIntOrNull() ?: 0
            val c = m.groupValues[3].toIntOrNull() ?: 0
            val dict = m.groupValues[4].split("|")
            if (a <= 0) return@replace m.value
            val decoded = Regex("\\b\\w+\\b").replace(m.groupValues[1]) { t ->
                val n = t.value.toIntOrNull(36) ?: return@replace t.value
                if (n < 0 || n >= c || n >= dict.size || dict[n].isEmpty()) t.value else dict[n]
            }
            decoded
        }
    }

    // ---- JW Player config (PrimeVid, Vidmoly, Luluvdoo, Vidhide, Dood family) ----

    fun jwSources(html: String, pageUrl: String): List<Pair<String, String>> {
        val out = LinkedHashSet<Pair<String, String>>()
        fun push(raw: String) {
            val v = absolutise(raw, pageUrl) ?: return
            val k = kindOf(v) ?: return
            out += k to v
        }
        Regex("\\b(?:file|src|source|links?|hls\\d*|hls|mp4|video_url|videoUrl)\\s*[\"']?\\s*[:=]\\s*[\"']((?:https?:)?\\/\\/[^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { push(it.groupValues[1]) }
        Regex("[\"']((?:https?:)?\\/\\/[^\"']+\\.(?:m3u8|mp4)[^\"']*)[\"']", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { push(it.groupValues[1]) }
        return out.toList()
    }

    // ---- Voe ----

    private fun rot13(s: String): String = buildString {
        for (ch in s) {
            when (ch) {
                in 'A'..'Z' -> append((((ch - 'A' + 13) % 26) + 'A'.code).toChar())
                in 'a'..'z' -> append((((ch - 'a' + 13) % 26) + 'a'.code).toChar())
                else -> append(ch)
            }
        }
    }

    private fun b64(s: String): String? {
        val padded = if (s.length % 4 == 0) s else s + "=".repeat(4 - s.length % 4)
        return runCatching {
            java.util.Base64.getDecoder().decode(padded).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    fun decodeVoePayload(raw: String): String? {
        var s = rot13(raw)
        for (j in listOf("@$", "^^", "~@", "%?", "*~", "!!", "#&")) s = s.replace(j, "")
        val step3 = b64(s.replace(Regex("[^A-Za-z0-9+/=]"), "")) ?: return null
        val step4 = step3.map { (it.code - 3).toChar() }.joinToString("")
        val step5 = step4.reversed()
        return b64(step5.trim())?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun extractVoeSources(html: String, pageUrl: String): List<Pair<String, String>> {
        val out = LinkedHashSet<Pair<String, String>>()
        fun pushUrl(raw: String) {
            val v = absolutise(raw, pageUrl) ?: return
            val k = kindOf(v) ?: return
            out += k to v
        }
        fun walkJson(text: String) {
            Regex("(?:https?:)?//[^\\s\"']+\\.(?:m3u8|mp4)[^\\s\"']*", RegexOption.IGNORE_CASE)
                .findAll(text).forEach { pushUrl(it.value) }
        }
        Regex("<script[^>]+type=[\"']application/json[\"'][^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { m ->
                val raw = m.groupValues[1].trim()
                val decoded = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(raw) }.getOrNull()
                val payload = when (decoded) {
                    is kotlinx.serialization.json.JsonArray -> (decoded.firstOrNull() as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { decodeVoePayload(it) }
                    is kotlinx.serialization.json.JsonPrimitive -> decodeVoePayload(decoded.content)
                    else -> null
                } ?: decodeVoePayload(raw)
                walkJson(payload ?: raw)
            }
        val plain = Regex("\\bsources\\s*=\\s*(\\{[\\s\\S]{0,4000}?\\})\\s*;").find(html)
        if (plain != null) walkJson(plain.groupValues[1].replace('\'', '"'))
        if (out.isEmpty()) walkJson(html)
        return out.toList()
    }

    // ---- Mixdrop ----

    fun extractMixdropSources(html: String, pageUrl: String): List<Pair<String, String>> {
        val out = LinkedHashSet<Pair<String, String>>()
        fun push(raw: String) {
            val v = absolutise(raw, pageUrl) ?: return
            val k = kindOf(v) ?: return
            out += k to v
        }
        val core = Regex("\\bMDCore\\s*=\\s*\\{([\\s\\S]{0,4000}?)\\}\\s*;").find(html)?.groupValues?.get(1)
        if (core != null) {
            for (key in listOf("hls", "vurl", "wurl", "source", "file")) {
                Regex("[\"']?${Regex.escape(key)}[\"']?\\s*:\\s*[\"']([^\"']+)[\"']").find(core)?.groupValues?.get(1)?.let(::push)
            }
        }
        Regex("\\b(?:wurl|vurl|hls|source|file)\\s*[=:]\\s*[\"']((?:https?:)?\\/\\/[^\"']+\\.(?:m3u8|mp4)[^\"']*)[\"']", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { push(it.groupValues[1]) }
        return out.toList()
    }

    // ---- Streamtape robotlink ----

    private class ConcatParser(val expr: String) {
        var i = 0
        fun ws() { while (i < expr.length && expr[i].isWhitespace()) i++ }
        fun parseChain(start: String): String {
            var s = start
            while (true) {
                ws()
                val m = Regex("^\\.?(substring|slice)\\(\\s*(\\d+)\\s*(?:,\\s*(\\d+)\\s*)?\\)").find(expr.substring(i)) ?: return s
                i += m.value.length
                val a = m.groupValues[2].toInt(); val b = m.groupValues[3].toIntOrNull()
                s = if (m.groupValues[1] == "substring") (if (b != null) s.substring(a, b) else s.substring(a))
                    else (if (b != null) s.slice(a until minOf(b, s.length)) else s.drop(a))
            }
        }
        fun parseExpr(): String? {
            var left = parseFactor() ?: return null
            while (true) {
                ws()
                if (i >= expr.length || expr[i] != '+') break
                i++
                val right = parseFactor() ?: return null
                left += right
            }
            return left
        }
        fun parseFactor(): String? {
            ws()
            if (i >= expr.length) return null
            if (expr[i] == '(') {
                i++
                val inner = parseExpr() ?: return null
                ws()
                if (i >= expr.length || expr[i] != ')') return null
                i++
                return parseChain(inner)
            }
            val q = expr[i]
            if (q == '\'' || q == '"') {
                i++
                val sb = StringBuilder()
                while (i < expr.length && expr[i] != q) {
                    if (expr[i] == '\\' && i + 1 < expr.length) { i++; sb.append(expr[i]); i++ }
                    else sb.append(expr[i++])
                }
                if (i < expr.length) i++
                return parseChain(sb.toString())
            }
            return null
        }
    }

    private fun evalConcat(expr: String): String? {
        return runCatching { ConcatParser(expr).parseExpr() }.getOrNull()
    }

    fun extractStreamtapeLink(html: String): String? {
        val patterns = listOf(
            Regex("getElementById\\(\\s*['\"](?:robotlink|norobotlink)['\"]\\s*\\)\\s*\\.innerHTML\\s*=\\s*([^;]+);"),
            Regex("id=[\"'](?:robotlink|norobotlink)[\"'][^>]*>([\\s\\S]{0,2000}?)</[a-z]+>", RegexOption.IGNORE_CASE),
        )
        for (re in patterns) {
            for (m in re.findAll(html)) {
                val value = evalConcat(m.groupValues[1].trim()) ?: continue
                if (value.contains("get_video", true)) return value.replace("&amp;", "&")
            }
        }
        val direct = Regex("['\"]((?:https?:)?//[^'\"]*/get_video\\?[^'\"]+)['\"]").find(html)
        return direct?.groupValues?.get(1)?.replace("&amp;", "&")
    }

    // ---- DoodStream pass_md5 ----

    data class DoodPass(val url: String, val token: String)

    fun extractDoodPass(html: String, pageUrl: String): DoodPass? {
        val raw = Regex("/pass_md5/[^\\s'\"<>\\\\]+").find(html)?.value?.replace("&amp;", "&") ?: return null
        val url = if (raw.startsWith("http")) raw else absolutise(raw, pageUrl) ?: return null
        val token = raw.substringBefore('?').split('/').filter { it.isNotEmpty() }.lastOrNull() ?: ""
        return DoodPass(url, token)
    }

    fun buildDoodUrl(prefix: String, token: String, suffix: String, expiryMs: Long): String {
        val base = prefix.trim().trimEnd('/') + "/"
        return "$base$suffix?token=${java.net.URLEncoder.encode(token, "UTF-8")}&expiry=$expiryMs"
    }

    fun challengeOn(html: String): String? {
        val h = html.lowercase()
        return when {
            "just a moment" in h || "cf-chl" in h || "challenges.cloudflare.com" in h -> "Cloudflare"
            "ddos-guard" in h -> "DDoS-Guard"
            "h-captcha" in h || "hcaptcha.com" in h -> "hCaptcha"
            else -> null
        }
    }

    /**
     * The page URL that holds the player for a link, normalised to the shape each host uses (ported from Rift's host
     * adapters): `/e/<id>` for most, `/v/<id>` for Streamtape, `/embed-<id>.html` for Vidmoly.
     */
    fun pageUrlFor(url: String, adapter: String): String {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return url
        val authority = uri.authority ?: return url
        val origin = "${uri.scheme ?: "https"}://$authority"
        val path = (uri.path ?: "").trim('/')
        val last = path.split('/').filter { it.isNotEmpty() }.lastOrNull()
        fun embedOrId() = when {
            path.startsWith("e/") || path.startsWith("v/") -> url
            last != null -> "$origin/e/$last"
            else -> url
        }
        return when (adapter) {
            "voe" -> if (path.startsWith("e/")) url else last?.let { "$origin/e/$it" } ?: url
            "vidhide" -> when {
                path.startsWith("e/") -> url
                path.startsWith("d/") -> "$origin/e/${path.removePrefix("d/")}"
                last != null -> "$origin/e/$last"
                else -> url
            }
            "streamtape" -> last?.let { "$origin/v/$it" } ?: url
            "dood", "vinovo", "vidara", "streamplay", "mixdrop", "primevid", "luluvdo" -> embedOrId()
            "vidmoly" -> if (Regex("embed-[A-Za-z0-9]+\\.html").containsMatchIn(path)) url
                else last?.let { "$origin/embed-$it.html" } ?: url
            else -> url
        }
    }

    /** Media candidates read straight from a host page (no browser capture). */
    fun fromPage(adapter: String, url: String, html: String, pageUrl: String): List<Pair<String, String>> {
        val parsed = when (adapter) {
            "voe" -> extractVoeSources(html, pageUrl)
            "streamtape" -> extractStreamtapeLink(html)?.let { link ->
                absolutise(link, pageUrl)?.let { listOf("mp4" to it) }
            } ?: emptyList()
            "mixdrop" -> extractMixdropSources(html, pageUrl)
            "dood", "vinovo", "vidara", "streamplay" -> jwSources(unpackPacked(html), pageUrl)
            "luluvdo" -> jwSources(unpackPacked(html), pageUrl)
            "vidmoly", "primevid", "vidhide" -> jwSources(html, pageUrl)
            else -> emptyList()
        }
        if (parsed.isNotEmpty()) return parsed
        // Last resort: any manifest / file string in the page.
        return jwSources(unpackPacked(html), pageUrl)
    }
}
