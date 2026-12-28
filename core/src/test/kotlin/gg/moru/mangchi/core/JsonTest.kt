package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JsonTest {
    @Test
    fun `reads what the site sends`() {
        assertEquals(
            mapOf("a" to listOf(1L, 2.5, true, null, "속도: \"%s\"\n"), "b" to emptyMap<String, Any>()),
            Json.read(""" {"a": [1, 2.5, true, null, "\uc18d도: \"%s\"\n"], "b": {}} """),
        )
    }

    @Test
    fun `takes only JSON from the site`() {
        for (text in listOf("", "{", "[1,]", "{a:1}", "{'a':1}", "[1] 2", "// no\n1", "\"a", "\"\\x\"", "\"\\u12\"", "nul", "\"a\nb\"")) {
            assertFailsWith<JsonError>(text) { Json.read(text) }
        }
    }

    @Test
    fun `nesting cannot exhaust the stack`() {
        assertFailsWith<JsonError> { Json.read("[".repeat(1_000_000)) }
        assertFailsWith<JsonError> { Json.read("{\"a\":".repeat(1_000_000)) }
    }

    @Test
    fun `a file of nothing but tiny values cannot exhaust the memory`() {
        assertFailsWith<JsonError> { Json.read("[" + "0,".repeat(5_000_000) + "0]") }
    }

    @Test
    fun `reads what mods write as the game does`() {
        val text = "\uFEFF// ours\n{ /* a */ \"a\": \"1\", 'b': '2'; c = three, # last\n \"d\": \"two\nlines\" }"
        assertEquals(mapOf("a" to "1", "b" to "2", "c" to "three", "d" to "two\nlines"), Json.readLenient(text))
        // The game passes over the whole file.
        assertFailsWith<JsonError> { Json.readLenient("{ \"a\": \"1\", }") }
        assertFailsWith<JsonError> { Json.readLenient("{ \"a\": \"1\" \"b\": \"2\" }") }
        assertFailsWith<JsonError> { Json.readLenient("{ \"a\": \"1\\ 2\" }") }
    }

    @Test
    fun `writes what it reads`() {
        val value = mapOf("a \"b\"\\" to listOf("줄\n바꿈\t\u0001\u2028", 3L, null, false))
        val text = StringBuilder().also { Json.write(value, it) }.toString()
        assertEquals(value, Json.read(text))
    }
}
