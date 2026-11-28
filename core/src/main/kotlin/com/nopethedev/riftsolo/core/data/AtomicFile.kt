package com.nopethedev.riftsolo.core.data

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Writes a file all at once: to a temp file next to it, then moved over it. A crash mid-write leaves the old file.
 * (File.renameTo can't replace an existing file on Windows, which silently kept every save after the first one from
 * reaching the disk there; Files.move with REPLACE_EXISTING can.)
 */
object AtomicFile {
    fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File.createTempFile(file.name + ".", ".tmp", file.parentFile)
        try {
            tmp.writeText(text)
            var attempt = 0
            while (true) {
                try {
                    try { Files.move(tmp.toPath(), file.toPath(), REPLACE_EXISTING, ATOMIC_MOVE) }
                    catch (_: AtomicMoveNotSupportedException) { Files.move(tmp.toPath(), file.toPath(), REPLACE_EXISTING) }
                    return
                } catch (e: IOException) {
                    // Windows: an antivirus or a reader can hold the file for a moment.
                    if (++attempt >= 5) throw e
                    Thread.sleep(40L * attempt)
                }
            }
        } finally {
            tmp.delete()
        }
    }
}
