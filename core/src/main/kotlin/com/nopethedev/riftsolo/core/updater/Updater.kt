package com.nopethedev.riftsolo.core.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** A version parsed into numeric parts and optional pre-release words, e.g. `v1.1-beta-build.12`. */
data class ParsedVersion(val numbers: List<Int>, val pre: List<String>) {
    val isPrerelease: Boolean get() = pre.isNotEmpty()
}

object VersionCompare {
    fun parse(raw: String): ParsedVersion {
        var s = raw.trim()
        while (s.startsWith("v", ignoreCase = true)) s = s.substring(1)
        val cut = s.indexOfFirst { it == '-' || it == '+' }
        val core = if (cut >= 0) s.substring(0, cut) else s
        val tail = if (cut >= 0) s.substring(cut + 1) else ""
        val numbers = core.split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }.toMutableList()
        while (numbers.size > 1 && numbers.last() == 0) numbers.removeAt(numbers.size - 1)
        val pre = if (cut >= 0 && s[cut] == '-') tail.split('.', '-').filter { it.isNotEmpty() } else emptyList()
        return ParsedVersion(numbers, pre)
    }

    /** True when [candidate] is a newer version than [current]. Stable versions beat pre-releases of the same number. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate)
        val b = parse(current)
        val n = maxOf(a.numbers.size, b.numbers.size)
        for (i in 0 until n) {
            val x = a.numbers.getOrElse(i) { 0 }
            val y = b.numbers.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        if (a.pre.isEmpty() && b.pre.isEmpty()) return false
        if (a.pre.isEmpty()) return true
        if (b.pre.isEmpty()) return false
        for (i in 0 until minOf(a.pre.size, b.pre.size)) {
            val x = a.pre[i]
            val y = b.pre[i]
            if (x == y) continue
            val xn = x.toLongOrNull()
            val yn = y.toLongOrNull()
            return if (xn != null && yn != null) xn > yn else x.compareTo(y) > 0
        }
        return a.pre.size > b.pre.size
    }
}

data class ApkAsset(val name: String, val url: String, val size: Long)

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val name: String,
    val notes: String,
    val prerelease: Boolean,
    val draft: Boolean,
    val assets: List<ApkAsset>,
    val htmlUrl: String,
)

data class UpdateCandidate(
    val version: String,
    val tag: String,
    val name: String,
    val notes: String,
    val apk: ApkAsset,
    val htmlUrl: String,
)

object ReleaseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Parse a GitHub `releases/latest` payload. Returns null when it is not a usable release JSON. */
    fun parseRelease(payload: String): ReleaseInfo? {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
        val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (tag.isEmpty()) return null
        val assets = (root["assets"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val url = o["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val size = o["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            ApkAsset(name, url, size)
        }
        return ReleaseInfo(
            tag = tag,
            version = tag.trim().removePrefix("v").removePrefix("V"),
            name = root["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            notes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            prerelease = root["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false,
            draft = root["draft"]?.jsonPrimitive?.booleanOrNull ?: false,
            assets = assets,
            htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    /** Pick the Android APK asset: the file whose name ends in `-android.apk`. */
    fun pickApk(assets: List<ApkAsset>): ApkAsset? =
        assets.firstOrNull { it.name.endsWith("-android.apk", ignoreCase = true) }

    /** First line of the release notes as a short line, with Markdown heading marks removed. */
    fun shortNotes(body: String, maxChars: Int = 160): String {
        val line = body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("```") && it.replace("#", "").isNotBlank() } ?: ""
        val clean = line.trimStart('#').trim().removePrefix("-").trim().removePrefix("*").trim()
        return if (clean.length > maxChars) clean.take(maxChars - 1).trimEnd() + "…" else clean
    }

    /**
     * Decide whether [currentVersion] should be offered [release]. Drafts are ignored; pre-releases are ignored unless
     * the installed app is itself a pre-release build (its version has a `-suffix`). Needs an Android APK asset.
     */
    fun candidateFor(currentVersion: String, release: ReleaseInfo): UpdateCandidate? {
        if (release.draft) return null
        val appIsPrerelease = VersionCompare.parse(currentVersion).isPrerelease
        val releaseIsPrerelease = release.prerelease || VersionCompare.parse(release.version).isPrerelease
        if (releaseIsPrerelease && !appIsPrerelease) return null
        if (!VersionCompare.isNewer(release.version, currentVersion)) return null
        val apk = pickApk(release.assets) ?: return null
        return UpdateCandidate(
            version = release.version,
            tag = release.tag,
            name = release.name,
            notes = shortNotes(release.notes),
            apk = apk,
            htmlUrl = release.htmlUrl,
        )
    }

    fun candidateFromJson(currentVersion: String, payload: String): UpdateCandidate? {
        val release = parseRelease(payload) ?: return null
        return candidateFor(currentVersion, release)
    }
}

/** Background check against the latest GitHub release of Rift Solo. Short timeouts; anything wrong returns null. */
object GithubUpdater {
    const val LATEST_URL = "https://api.github.com/repos/nopethedev/rift-solo/releases/latest"

    fun http(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkLatest(currentVersion: String, http: OkHttpClient = http(), url: String = LATEST_URL): UpdateCandidate? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "RiftSolo-Updater")
                    .build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body?.string().orEmpty()
                    ReleaseParser.candidateFromJson(currentVersion, body)
                }
            }.getOrNull()
        }
}
