package com.nopethedev.riftsolo.desktop

import com.nopethedev.riftsolo.core.EngineChoice
import com.nopethedev.riftsolo.core.SourceProvider
import com.nopethedev.riftsolo.core.data.AtomicFile
import com.nopethedev.riftsolo.core.data.Settings
import com.nopethedev.riftsolo.core.engine.LavalinkNode
import com.nopethedev.riftsolo.core.engine.LavalinkPresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Where Rift Solo keeps its files on each OS. */
object AppDirs {
    val data: File by lazy {
        val home = System.getProperty("user.home")
        val os = System.getProperty("os.name").lowercase()
        val dir = System.getenv("RIFT_SOLO_HOME")?.let(::File) ?: when {
            os.contains("win") -> File(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", "RiftSolo")
            os.contains("mac") -> File(home, "Library/Application Support/RiftSolo")
            else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "rift-solo")
        }
        dir.apply { mkdirs() }
    }
}

/** Settings as a JSON file (the phone uses DataStore; same fields). */
class DesktopSettingsStore(dir: File) {
    @Serializable
    private data class Saved(
        val onboarded: Boolean = false,
        val name: String = "",
        val avatar: String = "headphones:violet",
        val genres: Set<String> = emptySet(),
        val engine: String = EngineChoice.LAVALINK.id,
        val providers: Set<String> = setOf(SourceProvider.YOUTUBE.id, SourceProvider.SOUNDCLOUD.id),
        val allowAllSongs: Boolean = false,
        val nodes: List<LavalinkNode> = emptyList(),
        val discordPresence: Boolean = true,
        val lyricsSource: String = "auto",
        val volume: Int = 80,
        val nowPlayingPanel: Boolean = true,
        val accent: String = "violet",
        val background: String = "dark",
    )

    private val file = File(dir, "settings.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private fun load() = runCatching { json.decodeFromString(Saved.serializer(), file.readText()) }.getOrDefault(Saved())
    private fun Saved.toSettings() = Settings(
        onboarded = onboarded, name = name, avatar = avatar, genres = genres, engine = EngineChoice.of(engine), providers = providers,
        allowAllSongs = allowAllSongs, nodes = LavalinkPresets.merge(nodes), discordPresence = discordPresence, lyricsSource = lyricsSource,
        accent = accent, background = background,
    )

    private var saved = load()
    private val _settings = MutableStateFlow(saved.toSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    val volume get() = saved.volume

    fun current() = _settings.value

    fun update(block: (Settings) -> Settings) {
        _settings.update(block)
        val s = _settings.value
        saved = saved.copy(onboarded = s.onboarded, name = s.name, avatar = s.avatar, genres = s.genres, engine = s.engine.id, providers = s.providers,
            allowAllSongs = s.allowAllSongs, nodes = s.nodes, discordPresence = s.discordPresence, lyricsSource = s.lyricsSource,
            accent = s.accent, background = s.background)
        write()
    }

    fun setVolume(v: Int) { saved = saved.copy(volume = v); write() }
    val nowPlayingPanel get() = saved.nowPlayingPanel
    fun setNowPlayingPanel(on: Boolean) { saved = saved.copy(nowPlayingPanel = on); write() }

    private fun write() = synchronized(this) { runCatching { AtomicFile.write(file, json.encodeToString(Saved.serializer(), saved)) } }
}

/** What was playing and how the window looked when the app closed, restored on the next start. */
@Serializable
data class Session(
    val queue: List<com.nopethedev.riftsolo.core.Track> = emptyList(),
    val index: Int = -1,
    val positionMs: Long = 0,
    val context: String = "",
    val width: Int = 1280,
    val height: Int = 820,
    val x: Int? = null,
    val y: Int? = null,
    val maximized: Boolean = false,
    /** Watch was showing rather than Music. */
    val watching: Boolean = false,
)

class SessionStore(dir: File) {
    private val file = File(dir, "session.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun load(): Session = runCatching { json.decodeFromString(Session.serializer(), file.readText()) }.getOrDefault(Session())
    fun save(s: Session) = runCatching { AtomicFile.write(file, json.encodeToString(Session.serializer(), s)) }
}
