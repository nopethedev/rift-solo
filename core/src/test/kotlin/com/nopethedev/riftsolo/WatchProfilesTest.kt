package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.core.data.LibraryStore
import com.nopethedev.riftsolo.core.sync.AccountStore
import com.nopethedev.riftsolo.core.sync.RiftServer
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.sync.SyncManager
import com.nopethedev.riftsolo.core.watch.WatchProfiles
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProfilesTest {
    private val dir: File = createTempDirectory("profiles").toFile()
    private var server: HttpServer? = null

    @After fun clean() { server?.stop(0); dir.deleteRecursively() }

    @Test fun eachProfileKeepsItsOwnListAndTheFirstKeepsWhatWasThere() {
        WatchProfiles(dir).store().setListed(RiftTitle(1, "movie", "Old"), true)
        val profiles = WatchProfiles(dir)
        assertEquals(listOf("Old"), profiles.store().feed().myList.map { it.title })

        val second = profiles.add("Sam", "star:rose")!!
        profiles.select(second.id)
        assertTrue(profiles.store().feed().myList.isEmpty())
        profiles.store().setListed(RiftTitle(2, "movie", "Theirs"), true)

        val reopened = WatchProfiles(dir)
        assertEquals(second.id, reopened.state.value.active)
        assertEquals(listOf("Theirs"), reopened.store().feed().myList.map { it.title })
        reopened.remove(second.id)
        assertEquals(WatchProfiles.MAIN, reopened.state.value.active)
        assertEquals(listOf("Old"), reopened.store().feed().myList.map { it.title })
        reopened.remove(WatchProfiles.MAIN) // the first one stays
        assertEquals(1, reopened.state.value.profiles.size)
    }

    @Test fun thereIsAMaximum() {
        val profiles = WatchProfiles(dir)
        repeat(WatchProfiles.MAX - 1) { profiles.add("P$it", "star:rose") }
        assertNull(profiles.add("One too many", "star:rose"))
    }

    /** Watching as someone else on your own Rift must not put this device's songs into their profile. */
    @Test fun anotherProfileWatchingDoesNotTakeTheLibrary() = runBlocking {
        val calls = mutableListOf<String>()
        var session = ""
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { server = it }
        s.createContext("/") { x ->
            val body = x.requestBody.readBytes().decodeToString()
            val path = x.requestURI.path
            var status = 200
            val answer = when {
                path == "/v1/auth/signin" -> """{"token":"t","kind":"rift","user":{"id":"u","email":"me","name":"Me"},"profiles":[{"id":"a","name":"A"},{"id":"b","name":"B","hasPin":true}]}"""
                path == "/v1/profile" -> {
                    val id = Regex("\"profileId\":\"(\\w+)\"").find(body)!!.groupValues[1]
                    if (id == "b" && "\"pin\":\"1234\"" !in body) { status = 403; """{"error":"Incorrect PIN"}""" } else { session = id; """{"ok":true}""" }
                }
                x.requestMethod == "GET" -> { calls += "read $session"; status = 404; "{}" }
                else -> { calls += "write $session"; """{"version":1}""" }
            }.toByteArray()
            x.sendResponseHeaders(status, answer.size.toLong())
            x.responseBody.use { it.write(answer) }
        }
        s.start()

        val accounts = AccountStore(dir)
        val manager = SyncManager(accounts, LibraryStore(dir, CoroutineScope(Dispatchers.Default)), RiftServer({ "http://127.0.0.1:${s.address.port}" }))
        manager.signIn("me", "password")
        val (a, b) = manager.profiles.value
        manager.chooseProfile(a)
        assertEquals(listOf("read a", "write a"), calls)

        calls.clear()
        assertTrue(runCatching { manager.chooseProfile(b, "0000") }.isFailure)
        assertEquals("a", accounts.account.value.profileId)
        manager.chooseProfile(b, "1234")
        assertEquals("b", accounts.account.value.profileId)
        assertTrue(manager.sync())
        assertEquals(emptyList<String>(), calls)

        manager.chooseProfile(a)
        assertEquals(listOf("read a", "write a"), calls)
    }
}
