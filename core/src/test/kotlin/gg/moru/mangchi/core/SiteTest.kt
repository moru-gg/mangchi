package gg.moru.mangchi.core

import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SiteTest {
    private val server = TestSite()
    private val site = Site(server.address)

    @AfterTest
    fun close() = server.close()

    private fun soon() = Deadline.after(5_000)

    @Test
    fun `asks for the index again without getting it again`() {
        server.serve(mapOf("index" to "hello".toByteArray()))
        val first = assertNotNull(site.get("index", 100, soon()))
        assertContentEquals("hello".toByteArray(), first.body)
        val second = assertNotNull(site.get("index", 100, soon(), first.tag))
        assertNull(second.body)
        assertEquals(first.tag, second.tag)
    }

    @Test
    fun `goes nowhere else`() {
        val elsewhere = TestSite()
        elsewhere.use {
            server.answer = { exchange, _ ->
                exchange.responseHeaders.add("Location", elsewhere.address + "index")
                exchange.sendResponseHeaders(302, -1)
            }
            assertFailsWith<IOException> { site.get("index", 100, soon()) }
            assertEquals(emptyList(), elsewhere.asked)
        }
    }

    @Test
    fun `stops at too much, said or not`() {
        server.answer = { exchange, _ ->
            exchange.sendResponseHeaders(200, 1_000_000)
            exchange.responseBody.write(ByteArray(1_000_000))
        }
        assertFailsWith<IOException> { site.get("said", 1_000, soon()) }
        server.answer = { exchange, _ ->
            exchange.sendResponseHeaders(200, 0)
            while (true) exchange.responseBody.write(ByteArray(10_000))
        }
        assertFailsWith<IOException> { site.get("endless", 100_000, soon()) }
    }

    @Test
    fun `a site that drips does not hold anyone up`() {
        server.answer = { exchange, _ ->
            exchange.sendResponseHeaders(200, 0)
            while (true) {
                exchange.responseBody.write(1)
                exchange.responseBody.flush()
                Thread.sleep(50)
            }
        }
        val began = System.nanoTime()
        assertFailsWith<IOException> { site.get("index", 1_000_000, Deadline.after(500)) }
        assertTrue(System.nanoTime() - began < 10_000_000_000)
    }

    @Test
    fun `takes a file only if it is what its name says`() {
        val file = gzip("{}")
        val ref = Ref(sha256(file), file.size, emptyList())
        server.serve(mapOf(ref.path to file))
        assertContentEquals(file, site.file(ref, 1_000, soon()))

        val other = gzip("[]")
        assertEquals(file.size, other.size)
        server.serve(mapOf(ref.path to other))
        assertNull(site.file(ref, 1_000, soon()))
        server.serve(emptyMap())
        assertNull(site.file(ref, 1_000, soon()))
    }

    @Test
    fun `does not unpack a bomb`() {
        val bomb = gzip(" ".repeat(50_000_000))
        assertTrue(bomb.size < 100_000)
        assertFailsWith<IOException> { unpack(bomb, 1_000_000) }
        assertEquals("가", unpack(gzip("가"), 3))
    }
}
