package com.nopethedev.riftsolo.core.sync

import com.nopethedev.riftsolo.core.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class ServerException(message: String, val status: Int = 0, val body: JsonObject? = null) : Exception(message)

@Serializable
data class ServerUser(val id: String, val email: String, val name: String = "", val createdAt: Long = 0)

/** A profile on a self-hosted Rift. */
@Serializable
data class ServerProfile(val id: String, val name: String, val avatar: String = "", val isKids: Boolean = false, val hasPin: Boolean = false)

/**
 * REST client for the two servers Rift Solo can sync with: rift-server (github.com/nopethedev/rift-server, accounts and
 * the shared cache) and a self-hosted Rift (github.com/nopethedev/rift), which speaks the same account and sync calls
 * and adds profiles, Watch and playback from its library.
 */
class RiftServer(
    private val baseUrl: () -> String,
    private val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build(),
) {
    /** The cache gets a short leash: a slow server must never make the app slower than going to the node itself. */
    internal val quick = http.newBuilder().connectTimeout(1500, TimeUnit.MILLISECONDS).callTimeout(2500, TimeUnit.MILLISECONDS).build()
    internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mediaJson = "application/json".toMediaType()

    internal suspend fun call(method: String, path: String, body: JsonElement? = null, token: String? = null, client: OkHttpClient = http): JsonObject = withContext(Dispatchers.IO) {
        val base = baseUrl().trim().trimEnd('/').toHttpUrlOrNull() ?: throw ServerException("Set a server address first")
        val url = base.newBuilder().addPathSegments(path.substringBefore('?').trimStart('/')).apply {
            path.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.forEach { kv ->
                addQueryParameter(java.net.URLDecoder.decode(kv.substringBefore('='), "UTF-8"), java.net.URLDecoder.decode(kv.substringAfter('=', ""), "UTF-8"))
            }
        }.build()
        val req = Request.Builder().url(url).method(method, body?.let { json.encodeToString(JsonElement.serializer(), it).toRequestBody(mediaJson) })
            .header("Accept", "application/json").apply { if (token != null) header("Authorization", "Bearer $token") }.build()
        try {
            client.newCall(req).execute().use { r ->
                val text = r.body.string()
                val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { JsonObject(emptyMap()) }
                if (!r.isSuccessful) throw ServerException(obj["error"]?.jsonPrimitive?.content ?: "Server answered ${r.code}", r.code, obj)
                obj
            }
        } catch (e: ServerException) { throw e } catch (e: Exception) {
            throw ServerException("Can't reach the server: ${e.message}")
        }
    }

    internal fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

    /** [kind] is "rift" for a self-hosted Rift, which also lists its [profiles]; [profileId] is set when there's no choice to make. */
    data class Session(val token: String, val user: ServerUser, val kind: String = "cloud", val profiles: List<ServerProfile> = emptyList(), val profileId: String? = null)

    private fun session(o: JsonObject) = Session(
        o["token"]!!.jsonPrimitive.content, json.decodeFromJsonElement(ServerUser.serializer(), o["user"]!!),
        kind = (o["kind"] as? JsonPrimitive)?.content ?: "cloud",
        profiles = o["profiles"]?.let { json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(ServerProfile.serializer()), it) }.orEmpty(),
        profileId = (o["profileId"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
    )

    /** Self-hosted Rift: which profile this app is. */
    suspend fun selectProfile(token: String, profileId: String, pin: String?) {
        call("PUT", "v1/profile", buildJsonObject { put("profileId", profileId); if (!pin.isNullOrEmpty()) put("pin", pin) }, token)
    }

    /** Self-hosted Rift: the account's profiles. */
    suspend fun profiles(token: String): List<ServerProfile> =
        call("GET", "v1/me", token = token)["profiles"]?.let { json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(ServerProfile.serializer()), it) }.orEmpty()

    /** The profiles and how many there can be; [max] is null on a Rift too old to change them from an app. */
    data class Profiles(val all: List<ServerProfile>, val max: Int?)

    suspend fun profileList(token: String): Profiles {
        val o = call("GET", "v1/me", token = token)
        val all = o["profiles"]?.let { json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(ServerProfile.serializer()), it) }.orEmpty()
        return Profiles(all, (o["maxProfiles"] as? JsonPrimitive)?.content?.toIntOrNull())
    }

    suspend fun createProfile(token: String, name: String, avatar: String) {
        call("POST", "v1/profiles", buildJsonObject { put("name", name); put("avatar", avatar) }, token)
    }

    /** [pin] is needed when the profile has one. */
    suspend fun editProfile(token: String, id: String, name: String, avatar: String, pin: String? = null) {
        call("PATCH", "v1/profiles/${enc(id)}", buildJsonObject { put("name", name); put("avatar", avatar); if (!pin.isNullOrEmpty()) put("currentPin", pin) }, token)
    }

    suspend fun deleteProfile(token: String, id: String, pin: String? = null) {
        call("DELETE", "v1/profiles/${enc(id)}" + if (pin.isNullOrEmpty()) "" else "?pin=${enc(pin)}", token = token)
    }

    /** A server-relative path (playback links) as a full address. */
    fun absolute(path: String) = baseUrl().trim().trimEnd('/') + path

    suspend fun signUp(email: String, password: String, name: String, device: String) =
        session(call("POST", "v1/auth/signup", buildJsonObject { put("email", email); put("password", password); put("name", name); put("device", device) }))

    suspend fun signIn(email: String, password: String, device: String) =
        session(call("POST", "v1/auth/signin", buildJsonObject { put("email", email); put("password", password); put("device", device) }))

    suspend fun signOut(token: String) { call("POST", "v1/auth/signout", JsonObject(emptyMap()), token) }
    suspend fun me(token: String): ServerUser = json.decodeFromJsonElement(ServerUser.serializer(), call("GET", "v1/me", token = token)["user"]!!)
    suspend fun deleteAccount(token: String) { call("DELETE", "v1/me", token = token) }

    data class Doc(val version: Int, val data: JsonElement?)

    /** A synced document, or version 0 with no data when nothing was synced yet. */
    suspend fun getDoc(token: String, kind: String): Doc = try {
        val o = call("GET", "v1/sync/$kind", token = token)
        Doc(o["version"]!!.jsonPrimitive.content.toInt(), o["data"])
    } catch (e: ServerException) { if (e.status == 404) Doc(0, null) else throw e }

    /** Writes a document. Null when another device wrote first (call [getDoc], merge, try again). */
    suspend fun putDoc(token: String, kind: String, baseVersion: Int, data: JsonElement): Int? = try {
        call("PUT", "v1/sync/$kind", buildJsonObject { put("baseVersion", baseVersion); put("data", data) }, token)["version"]!!.jsonPrimitive.content.toInt()
    } catch (e: ServerException) { if (e.status == 409) null else throw e }

    suspend fun getLibrary(token: String): Pair<Int, Library?> {
        val d = getDoc(token, "library")
        return d.version to d.data?.let { runCatching { json.decodeFromJsonElement(Library.serializer(), it) }.getOrNull() }
    }
    suspend fun putLibrary(token: String, baseVersion: Int, lib: Library) = putDoc(token, "library", baseVersion, json.encodeToJsonElement(Library.serializer(), lib))

    // ---- shared cache ----
    data class Cached(val value: JsonElement, val expiresAt: Long)

    suspend fun cacheGet(ns: String, key: String): Cached? = try {
        val o = call("GET", "v1/cache/$ns?key=${enc(key)}", client = quick)
        Cached(o["value"]!!, o["expiresAt"]?.jsonPrimitive?.longOrNull ?: 0)
    } catch (e: ServerException) { null }

    suspend fun cacheLookup(ns: String, keys: List<String>): Map<String, Cached> = try {
        val o = call("POST", "v1/cache/$ns/lookup", buildJsonObject { put("keys", kotlinx.serialization.json.JsonArray(keys.map(::JsonPrimitive))) }, client = quick)
        o["found"]?.jsonObject?.mapValues { (_, v) -> Cached(v.jsonObject["value"]!!, v.jsonObject["expiresAt"]?.jsonPrimitive?.longOrNull ?: 0) }.orEmpty()
    } catch (e: ServerException) { emptyMap() }

    suspend fun cachePut(ns: String, key: String, value: JsonElement, expiresAt: Long) {
        runCatching { call("PUT", "v1/cache/$ns", buildJsonObject { put("key", key); put("value", value); if (expiresAt > 0) put("expiresAt", expiresAt) }, client = quick) }
    }

    companion object {
        /** The server new installs talk to (Rift Solo's own, on Void Hosting). Users can sign in to another one instead. */
        const val DEFAULT_URL = "https://rift.voidhosting.vip"

        /**
         * A typed server address as a full one. Without a scheme it's https, except for addresses on the home network
         * (192.168.x.x, 10.x, localhost, *.local, a bare machine name), where a self-hosted Rift usually has no certificate.
         */
        fun normalizeUrl(input: String): String {
            val t = input.trim().trimEnd('/')
            if (t.startsWith("http://") || t.startsWith("https://")) return t
            val authority = t.substringBefore('/')
            val host = if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')
            val lan = host == "localhost" || host == "[::1]" || (host.isNotEmpty() && '.' !in host && !host.startsWith("[")) || host.endsWith(".local") || host.endsWith(".lan") ||
                Regex("""(10|127)(\.\d{1,3}){3}|192\.168(\.\d{1,3}){2}|172\.(1[6-9]|2\d|3[01])(\.\d{1,3}){2}|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])(\.\d{1,3}){2}""").matches(host)
            return (if (lan) "http://" else "https://") + t
        }
    }
}
