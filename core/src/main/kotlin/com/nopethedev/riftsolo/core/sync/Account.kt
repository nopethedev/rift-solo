package com.nopethedev.riftsolo.core.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Account(
    val serverUrl: String = RiftServer.DEFAULT_URL,
    val token: String? = null,
    val email: String? = null,
    val name: String? = null,
    /** Server version of the library this device last saw (for the server's conflict check). */
    val libraryVersion: Int = 0,
    val lastSyncAt: Long = 0,
    val lastError: String? = null,
    /**
     * Share search results / stream links with the server's anonymous cache, and use what others shared. On by default;
     * the user can turn it off any time (Profile → Account). Nothing in it is tied to an account.
     */
    val shareCache: Boolean = true,
    /** "cloud" (rift-server) or "rift" (your own self-hosted Rift). */
    val kind: String = "cloud",
    /** Self-hosted Rift: the profile this app syncs with. */
    val profileId: String? = null,
    val profileName: String? = null,
    val isKids: Boolean = false,
    /** Self-hosted Rift: the profile this device's songs belong to. Someone else watching doesn't get them. */
    val musicProfileId: String? = null,
) {
    val signedIn get() = token != null
    val ownServer get() = signedIn && kind == "rift"
    /** Signed in and, on your own Rift, a profile chosen: ready to sync. */
    val ready get() = signedIn && (kind != "rift" || profileId != null)
    val hasServer get() = serverUrl.isNotBlank()
    /** False while another profile of your Rift is the one in use: the library then waits. */
    val syncsLibrary get() = kind != "rift" || musicProfileId == null || musicProfileId == profileId
}

/** The account in a small JSON file next to the library. */
class AccountStore(dir: File) {
    private val file = File(dir, "account.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _account = MutableStateFlow(runCatching { json.decodeFromString(Account.serializer(), file.readText()) }.getOrDefault(Account())
        // Installs from before there was a default server saved an empty one: give them the default.
        .let { if (it.serverUrl.isBlank()) it.copy(serverUrl = RiftServer.DEFAULT_URL) else it }
        // Signed in before the Watch profile switcher: the profile picked then is the one the songs belong to.
        .let { if (it.musicProfileId == null) it.copy(musicProfileId = it.profileId) else it })
    val account: StateFlow<Account> = _account.asStateFlow()

    fun update(block: (Account) -> Account) {
        _account.update(block)
        synchronized(this) { runCatching { com.nopethedev.riftsolo.core.data.AtomicFile.write(file, json.encodeToString(Account.serializer(), _account.value)) } }
    }
}
