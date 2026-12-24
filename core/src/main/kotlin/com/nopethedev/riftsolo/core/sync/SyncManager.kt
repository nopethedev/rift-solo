package com.nopethedev.riftsolo.core.sync

import com.nopethedev.riftsolo.core.data.LibraryStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the library in step with Rift Server: on app start, after signing in, and when the user asks.
 * Read the server copy → merge it into the local one (item by item, see [LibraryMerge]) → write the result back.
 * If another device wrote in between, the server refuses and we go round again.
 */
class SyncManager(
    private val accounts: AccountStore,
    private val library: LibraryStore,
    private val server: RiftServer = RiftServer({ accounts.account.value.serverUrl }),
    private val device: String = "Rift Solo",
) {
    sealed interface State {
        data object Idle : State
        data object Syncing : State
        data class Done(val at: Long) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    private val lock = Mutex()
    val account get() = accounts.account

    private val _profiles = MutableStateFlow<List<ServerProfile>>(emptyList())
    /** Profiles to choose from after signing in to your own Rift; empty when there's nothing to ask. */
    val profiles: StateFlow<List<ServerProfile>> = _profiles.asStateFlow()

    suspend fun signUp(email: String, password: String, name: String) = enter { server.signUp(email.trim(), password, name.trim(), device) }
    suspend fun signIn(email: String, password: String) = enter { server.signIn(email.trim(), password, device) }

    private suspend fun enter(block: suspend () -> RiftServer.Session) {
        val s = block()
        val profile = s.profiles.firstOrNull { it.id == s.profileId }
        accounts.update { it.copy(token = s.token, email = s.user.email, name = s.user.name, libraryVersion = 0, lastError = null, kind = s.kind, profileId = profile?.id, profileName = profile?.name, isKids = profile?.isKids == true, musicProfileId = profile?.id) }
        if (s.kind == "rift" && profile == null) _profiles.value = s.profiles else sync()
    }

    /**
     * Your own Rift: picks who is using the app (with the PIN, if the profile has one), then syncs. The first pick after
     * signing in is also the one this device's songs belong to.
     */
    suspend fun chooseProfile(profile: ServerProfile, pin: String? = null) {
        val token = accounts.account.value.token ?: return
        server.selectProfile(token, profile.id, pin)
        _profiles.value = emptyList()
        accounts.update {
            it.copy(profileId = profile.id, profileName = profile.name, isKids = profile.isKids, libraryVersion = 0, lastError = null, musicProfileId = it.musicProfileId ?: profile.id)
        }
        sync()
    }

    /** Your own Rift's profiles, as they are now. Forgets whose songs these were if that profile is gone. */
    suspend fun serverProfiles(): RiftServer.Profiles {
        val token = accounts.account.value.token ?: return RiftServer.Profiles(emptyList(), null)
        val list = server.profileList(token)
        val all = list.all
        accounts.update { a ->
            val mine = all.firstOrNull { it.id == a.profileId } // renamed, here or on the website
            a.copy(
                musicProfileId = a.musicProfileId?.takeIf { id -> all.isEmpty() || all.any { it.id == id } },
                profileName = mine?.name ?: a.profileName, isKids = mine?.isKids ?: a.isKids,
            )
        }
        return list
    }

    suspend fun addProfile(name: String, avatar: String) = server.createProfile(token(), name.trim(), avatar)
    suspend fun editProfile(id: String, name: String, avatar: String, pin: String?) = server.editProfile(token(), id, name.trim(), avatar, pin)

    /** The one in use stays: the app would be left without a profile. */
    suspend fun removeProfile(id: String, pin: String?) {
        if (id != accounts.account.value.profileId) server.deleteProfile(token(), id, pin)
    }

    private fun token() = accounts.account.value.token ?: throw ServerException("Sign in first")

    suspend fun signOut() {
        val token = accounts.account.value.token
        if (token != null) runCatching { server.signOut(token) }
        _profiles.value = emptyList()
        accounts.update { it.signedOut().copy(lastError = null) }
        _state.value = State.Idle
    }

    /** Deletes the account and everything synced with it on the server. Local data stays. */
    suspend fun deleteAccount() {
        val token = accounts.account.value.token ?: return
        server.deleteAccount(token)
        accounts.update { it.signedOut() }
        _state.value = State.Idle
    }

    fun setServer(url: String) = accounts.update { if (it.serverUrl == url.trim()) it else it.signedOut().copy(serverUrl = url.trim(), kind = "cloud") }
    fun setShareCache(on: Boolean) = accounts.update { it.copy(shareCache = on) }

    /** One round of sync. Returns false (and records why) when it couldn't. Safe to call any time; calls don't overlap. */
    suspend fun sync(): Boolean = lock.withLock {
        val acc = accounts.account.value
        val token = acc.token ?: return@withLock false
        if (!acc.ready) { // your own Rift, profile not chosen yet: (re)ask
            if (_profiles.value.isEmpty()) runCatching { _profiles.value = server.profiles(token) }
            return@withLock false
        }
        if (!acc.syncsLibrary) return@withLock true
        _state.value = State.Syncing
        try {
            repeat(4) {
                val (version, remote) = server.getLibrary(token)
                if (remote != null) library.mergeIn(remote)
                val merged = library.library.value
                if (remote != null && LibraryMerge.same(merged, remote)) return@withLock done(version)
                val written = server.putLibrary(token, version, merged)
                if (written != null) return@withLock done(written)
                // Another device synced in between: read again and merge its copy too.
            }
            throw ServerException("The library kept changing on another device; try again")
        } catch (e: CancellationException) { throw e } catch (e: ServerException) {
            if (e.status == 428) accounts.update { it.signedOut().copy(lastError = "That profile no longer exists. Sign in again.") }
            else if (e.status == 401 || e.status == 403) accounts.update { it.copy(token = null, lastError = e.message) }
            else accounts.update { it.copy(lastError = e.message) }
            _state.value = State.Failed(e.message ?: "Sync failed")
            false
        }
    }

    private fun done(version: Int): Boolean {
        val now = System.currentTimeMillis()
        accounts.update { it.copy(libraryVersion = version, lastSyncAt = now, lastError = null) }
        _state.value = State.Done(now)
        return true
    }

    /** [Account.kind] stays: it describes the server address, which is still there. */
    private fun Account.signedOut() = copy(token = null, email = null, name = null, libraryVersion = 0, lastSyncAt = 0, profileId = null, profileName = null, isKids = false, musicProfileId = null)
}
