package com.nopethedev.riftsolo.desktop

import com.nopethedev.riftsolo.core.vidrift.PlayableStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Plays movies and episodes with mpv, which handles HLS, the headers the sources ask for, and subtitles. The Windows
 * installer ships it; on Linux and macOS it's the system's.
 */
class VideoPlayer(dataDir: File, private val locate: () -> File? = ::findMpv) {
    /** [state] as the script reports it: "playing", "eof", "closed", "error", or "" when it never started. */
    data class Status(val state: String, val positionMs: Long, val durationMs: Long)

    sealed interface Result {
        /** Played to the end. */
        data class Ended(val status: Status) : Result
        /** The user closed the player. */
        data class Closed(val status: Status) : Result
        /** This stream wouldn't play. */
        data object Failed : Result
    }

    private val dir = File(dataDir, "video")
    private val statusFile = File(dir, "status.txt")
    @Volatile private var process: Process? = null

    val available get() = locate() != null

    /** Plays [stream] from [startMs] until it ends or is closed; [onStatus] hears where it is every couple of seconds. */
    suspend fun play(stream: PlayableStream, title: String, startMs: Long, onStatus: (Status) -> Unit): Result = withContext(Dispatchers.IO) {
        val mpv = locate() ?: throw IllegalStateException(INSTALL_HINT)
        stop()
        dir.mkdirs()
        statusFile.delete()
        val script = File(dir, "riftsolo.lua")
        script.writeBytes(checkNotNull(javaClass.getResourceAsStream("/riftsolo.lua")) { "riftsolo.lua is missing" }.use { it.readBytes() })
        val builder = ProcessBuilder(command(mpv.absolutePath, script.absolutePath, stream, title, startMs))
            .redirectErrorStream(true)
            .redirectOutput(File(dir, "mpv.log"))
        builder.environment()["RIFT_STATUS"] = statusFile.absolutePath
        val p = builder.start()
        process = p
        try {
            var last = Status("", 0, 0)
            var tick = 0
            while (p.isAlive) {
                delay(250)
                if (++tick % 8 == 0) read()?.let { last = it; onStatus(it) }
            }
            read()?.let { last = it }
            when {
                last.state == "eof" -> Result.Ended(last)
                last.state == "error" || (last.positionMs == 0L && last.state != "closed" && p.exitValue() != 0) -> Result.Failed
                else -> Result.Closed(last)
            }
        } catch (e: CancellationException) {
            p.destroy()
            throw e
        } finally {
            if (process === p) process = null
        }
    }

    fun stop() {
        process?.destroy()
        process = null
    }

    private fun read(): Status? = runCatching { parse(statusFile.readText()) }.getOrNull()

    companion object {
        val INSTALL_HINT: String get() = when {
            System.getProperty("os.name").startsWith("Mac") -> "Playing video needs mpv. Install it with: brew install mpv"
            System.getProperty("os.name").startsWith("Windows") -> "Playing video needs mpv, which is missing from this install. Reinstall Rift Solo."
            else -> "Playing video needs mpv. Install it with your package manager, e.g. sudo apt install mpv"
        }

        fun parse(text: String): Status? {
            val parts = text.trim().split(' ')
            if (parts.size != 3) return null
            val pos = parts[1].toDoubleOrNull() ?: return null
            val dur = parts[2].toDoubleOrNull() ?: return null
            return Status(parts[0], (pos * 1000).toLong(), (dur * 1000).toLong())
        }

        /** Arguments are passed one by one (no shell), so a title or link can't become another option. */
        fun command(mpv: String, script: String, stream: PlayableStream, title: String, startMs: Long): List<String> = buildList {
            add(mpv)
            add("--script=$script")
            add("--force-window=immediate")
            add("--fullscreen")
            add("--keep-open=no")
            add("--ytdl=no")
            add("--hwdec=auto-safe")
            add("--save-position-on-quit=no")
            add("--resume-playback=no")
            add("--title=Rift Solo")
            add("--force-media-title=$title")
            if (startMs > 5_000) add("--start=+${startMs / 1000}")
            stream.headers.forEach { (k, v) ->
                if (k.equals("User-Agent", ignoreCase = true)) add("--user-agent=$v") else add("--http-header-fields-append=$k: $v")
            }
            stream.subtitles.forEach { add("--sub-files-append=${it.url}") }
            add("--")
            add(stream.url)
        }

        /** $RIFT_MPV, then the copy in the installer, then the system's. */
        fun findMpv(): File? {
            val windows = System.getProperty("os.name").startsWith("Windows")
            val exe = if (windows) "mpv.exe" else "mpv"
            val candidates = buildList {
                System.getenv("RIFT_MPV")?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
                System.getProperty("compose.application.resources.dir")?.let { add(File(it, exe)) }
                System.getenv("PATH")?.split(File.pathSeparatorChar)?.forEach { add(File(it, exe)) }
                if (!windows) {
                    // Apps started from the Dock or a menu don't get the shell's PATH.
                    listOf("/opt/homebrew/bin/mpv", "/usr/local/bin/mpv", "/usr/bin/mpv", "/Applications/mpv.app/Contents/MacOS/mpv").forEach { add(File(it)) }
                }
            }
            return candidates.firstOrNull { it.isFile && it.canExecute() }
        }
    }
}
