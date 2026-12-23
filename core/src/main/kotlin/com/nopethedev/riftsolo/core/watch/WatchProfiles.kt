package com.nopethedev.riftsolo.core.watch

import com.nopethedev.riftsolo.core.data.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Someone who watches on this device. A blank [name] or [avatar] (only the first profile) means "the app's own". */
@Serializable
data class LocalProfile(val id: String, val name: String = "", val avatar: String = "")

@Serializable
data class LocalProfiles(val profiles: List<LocalProfile> = listOf(LocalProfile(WatchProfiles.MAIN)), val active: String = WatchProfiles.MAIN)

/**
 * "Who's watching?" for when there's no Rift of your own to hold the profiles: each has its own Continue Watching and
 * My List on this device. The first one keeps what was there before profiles.
 */
class WatchProfiles(private val dir: File) {
    private val file = File(dir, "watch-profiles.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val stores = HashMap<String, WatchStore>()
    private val _state = MutableStateFlow(
        runCatching { json.decodeFromString(LocalProfiles.serializer(), file.readText()) }.getOrDefault(LocalProfiles())
            .let { d -> if (d.profiles.any { it.id == MAIN }) d else d.copy(profiles = listOf(LocalProfile(MAIN)) + d.profiles) },
    )
    val state: StateFlow<LocalProfiles> = _state.asStateFlow()

    private fun set(next: LocalProfiles) {
        _state.value = next
        runCatching { AtomicFile.write(file, json.encodeToString(LocalProfiles.serializer(), next)) }
    }

    private fun fileName(id: String) = if (id == MAIN) "watch.json" else "watch-$id.json"

    /** The history and list of one profile; the same object each time, so there's one writer per file. */
    @Synchronized
    fun store(id: String = _state.value.active): WatchStore = stores.getOrPut(id) { WatchStore(dir, fileName = fileName(id)) }

    @Synchronized
    fun select(id: String) {
        if (_state.value.profiles.any { it.id == id }) set(_state.value.copy(active = id))
    }

    /** Null when there are already [MAX]. */
    @Synchronized
    fun add(name: String, avatar: String): LocalProfile? {
        if (_state.value.profiles.size >= MAX) return null
        val p = LocalProfile(UUID.randomUUID().toString().take(8), name.trim().take(NAME_MAX), avatar)
        set(_state.value.copy(profiles = _state.value.profiles + p))
        return p
    }

    @Synchronized
    fun edit(id: String, name: String, avatar: String) =
        set(_state.value.copy(profiles = _state.value.profiles.map { if (it.id == id) it.copy(name = name.trim().take(NAME_MAX), avatar = avatar) else it }))

    /** The first profile stays. Deleting the one in use goes back to it. */
    @Synchronized
    fun remove(id: String) {
        if (id == MAIN) return
        val s = _state.value
        set(LocalProfiles(s.profiles.filterNot { it.id == id }, if (s.active == id) MAIN else s.active))
        stores.remove(id)
        runCatching { File(dir, fileName(id)).delete() }
    }

    companion object {
        const val MAIN = "main"
        const val MAX = 5
        const val NAME_MAX = 24
    }
}
