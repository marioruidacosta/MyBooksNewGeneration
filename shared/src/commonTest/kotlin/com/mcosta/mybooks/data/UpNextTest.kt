package com.mcosta.mybooks.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The same cases as the website's upnext/list.test.ts. */
class UpNextTest {
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }
    /** "a" is book 1, "b" book 2 and so on; all in To read. */
    private val waiting = MutableStateFlow(('a'..'f').associate { it.toString() to id(it) })
    private val changes = mutableListOf<String>()

    private fun id(name: Char) = (name - 'a' + 1).toLong()
    private fun upNext(value: String = ""): UpNext {
        stored["home.upNext"] = value
        return UpNext(prefs, waiting, { changes += it }, CoroutineScope(Dispatchers.Unconfined))
    }
    private suspend fun UpNext.shown() = chosen.first().joinToString("") { ('a' + (it.toInt() - 1)).toString() }

    @Test
    fun keepsTheOrderChosen() = runTest {
        val next = upNext()
        assertEquals("", next.shown())
        next.add(id('c'))
        next.add(id('a'))
        assertEquals("ca", next.shown())
        assertEquals("c\na", stored["home.upNext"])
        assertEquals(listOf("home.upNext", "home.upNext"), changes)
        assertEquals("ca", UpNext(prefs, waiting).shown())
    }

    @Test
    fun takesFiveBooksEachOnce() = runTest {
        val next = upNext()
        for (name in "aabcde") assertTrue(next.add(id(name)))
        assertFalse(next.add(id('f')))
        assertEquals("abcde", next.shown())
        assertEquals(5, changes.size)
    }

    @Test
    fun aBookNoLongerInToReadFreesItsPlace() = runTest {
        val next = upNext("a\nb\nc\nd\ne")
        waiting.value -= "b"
        assertEquals("acde", next.shown())
        assertTrue(next.add(id('f')))
        assertEquals("a\nc\nd\ne\nf", next.stored())
    }

    @Test
    fun movesABookOnePlace() = runTest {
        val next = upNext("a\nb\nc")
        next.move(id('c'), -1)
        assertEquals("acb", next.shown())
        next.move(id('a'), 1)
        assertEquals("cab", next.shown())
        next.move(id('c'), -1)
        next.move(id('b'), 1)
        assertEquals("cab", next.shown())
        assertEquals(2, changes.size)
    }

    @Test
    fun removesABook() = runTest {
        val next = upNext("a\nb")
        next.remove(id('a'))
        assertEquals("b", next.stored())
        next.remove(id('b'))
        assertNull(next.stored())
        assertEquals("", next.shown())
    }

    @Test
    fun aBookThatBecameAnotherKeepsItsPlace() = runTest {
        val next = upNext("a\nb")
        next.bookMoved("a", "f")
        assertEquals("fb", next.shown())
        // Already there itself: one place, the first.
        next.bookMoved("b", "f")
        assertEquals("f", next.stored())
        next.bookMoved("nothing", "b")
        assertEquals("f", stored["home.upNext"])
        assertTrue(changes.isEmpty())
    }

    @Test
    fun readsWhatAnotherDeviceWrote() = runTest {
        val next = upNext()
        next.pulled("\nb\n a \nb\ngone\n")
        assertEquals("ba", next.shown())
        next.pulled(null)
        assertEquals("", next.shown())
        assertTrue(changes.isEmpty())
    }
}
