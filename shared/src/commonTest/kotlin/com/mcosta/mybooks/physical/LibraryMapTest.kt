package com.mcosta.mybooks.physical

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The same cases as the website's libraryMap.test.ts. */
class LibraryMapTest {
    private val main = Bookcase("m", "Main", "Office", listOf(BookcaseColumn("c1", listOf("a1", "a2")), BookcaseColumn("c2", listOf("b1"))))
    private val small = Bookcase("s", "Small", "Bedroom", listOf(BookcaseColumn("c3", listOf("z1"))))
    private var lastId = 0L

    private fun book(title: String, shelf: String?, position: Double? = null, authors: String = "Someone", tags: List<String> = emptyList(), status: ReadingStatus = ReadingStatus.READ) =
        Book(id = ++lastId, title = title, authors = authors, shelfId = shelf, shelfPosition = position, tags = tags, status = status)

    private fun build(vararg books: Book, alone: Boolean = false) = network(books.toList().placedBooks(listOf(main)), alone)
    private fun hubs(net: Network) = net.nodes.filter { it.kind != DotKind.BOOK }.map { "${it.kind} ${it.name} ${it.near.size}" }
    private fun names(s: Slice?) = s?.kids?.map { "${it.name} ${it.count}" }

    @Test
    fun onlyBooksOnARealShelfInShelfOrder() {
        val placed = listOf(
            book("last", "b1"), book("second", "a1", 2.0), book("first", "a1", 1.0), book("nowhere", null), book("gone", "old"),
            book("to buy", "a1", status = ReadingStatus.WISHLIST), book("bed", "z1"),
        ).placedBooks(listOf(main, small))
        assertEquals(listOf("bed A1", "first A1", "second A1", "last B1"), placed.map { "${it.book.title} ${it.place.label}" })
    }

    @Test
    fun sharedTagsAndFirstAuthorsLinkBooks() {
        val net = build(
            book("Idiot", "a1", 1.0, "Fyodor Dostoevsky, Filipe Guerra", listOf("Russian")),
            book("Demons", "a1", 2.0, "Fiódor Dostoiévski, Filipe Guerra", listOf("Russian", "Big")),
            book("Seagull", "a2", 1.0, "Anton Chekhov, Filipe Guerra", listOf("Russian")),
            book("Lonely", "a2", 2.0, "Nobody Else"),
            book("Blank", "a2", 3.0, ""),
        )
        assertEquals(listOf("TAG Russian 3", "AUTHOR Fyodor Dostoevsky 2"), hubs(net))
        assertEquals(5, net.links.size)
        assertEquals(2, net.alone)
        assertEquals(listOf("Idiot", "Demons", "Seagull"), net.nodes.filter { it.kind == DotKind.BOOK }.map { it.name })
        assertEquals(net.nodes.indices.toList(), net.nodes.map { it.index })
    }

    @Test
    fun booksOnTheirOwnShowWhenAsked() {
        val net = build(book("A", "a1", authors = "X"), book("B", "a1", authors = "Y"), alone = true)
        assertEquals(listOf("A", "B"), net.nodes.map { it.name })
        assertEquals(2, net.alone)
    }

    @Test
    fun booksWithoutAnAuthorAreNotLinkedByIt() {
        assertEquals(emptyList(), hubs(build(book("A", "a1", authors = ""), book("B", "a1", authors = ""))))
    }

    @Test
    fun aTagWrittenTwiceOnABookCountsOnce() {
        assertEquals(emptyList(), hubs(build(book("A", "a1", authors = "X", tags = listOf("t", "t")), book("B", "a1", authors = "Y"))))
    }

    @Test
    fun settlesWithLinkedBooksNearTheirCircleAndNothingOnTopOfAnotherCircle() {
        val net = build(*Array(60) { book("b$it", "a1", authors = "Author ${it % 12}", tags = if (it % 3 == 0) listOf("T") else emptyList()) })
        net.settle(narrow = false)
        assertTrue(net.nodes.all { it.x.isFinite() && it.y.isFinite() })
        val circles = net.nodes.filter { it.kind != DotKind.BOOK }
        for (a in circles) for (b in circles) if (a !== b) assertTrue(hypot(a.x - b.x, a.y - b.y) > a.r + b.r)
        for (l in net.links) if (l.hub.kind == DotKind.AUTHOR) assertTrue(hypot(l.hub.x - l.book.x, l.hub.y - l.book.y) < 150)
        val some = net.nodes[5]
        assertSame(some, net.hitDot(some.x, some.y, 8.0))
        assertNull(net.hitDot(100_000.0, 0.0, 8.0))
    }

    @Test
    fun byPlaceStartsInsideTheOnlyBookcaseWithBooks() {
        val root = sunburst(listOf(book("A", "a1"), book("B", "b1"), book("C", "b1")).placedBooks(listOf(main, small)), SunburstBy.PLACE)
        assertEquals("Main", root.say)
        assertEquals(listOf("A 1", "B 2"), names(root))
        assertEquals(listOf("B1 2"), names(root.kids[1]))
        assertEquals("Shelf B1", root.kids[1].kids[0].say)
        assertEquals(3, root.rings)
    }

    @Test
    fun byPlaceStartsAtHomeWithSeveralBookcases() {
        val root = sunburst(listOf(book("A", "a1"), book("Z", "z1")).placedBooks(listOf(main, small)), SunburstBy.PLACE)
        assertEquals("Home", root.say)
        assertEquals(listOf("Small 1", "Main 1"), names(root))
        assertEquals(4, root.rings)
    }

    @Test
    fun byTagUsesTheFirstTagAndPutsNoTagLast() {
        val root = sunburst(
            listOf(book("1", "a1"), book("2", "a1"), book("3", "a1", tags = listOf("Poetry", "Gift")), book("4", "a1", authors = "")).placedBooks(listOf(main)),
            SunburstBy.TAG,
        )
        assertEquals(listOf("Poetry 1", "No tag 3"), names(root))
        assertEquals(listOf("Someone 2", "Unknown author 1"), names(root.kids[1]))
    }

    private fun quarters() = sunburst(
        listOf(book("A", "a1"), book("B", "b1"), book("C", "b1"), book("D", "b1")).placedBooks(listOf(main)), SunburstBy.PLACE,
    )

    @Test
    fun slicesShareTheirParentInProportion() {
        val root = quarters()
        assertEquals(listOf(0.0 to 0.25, 0.25 to 1.0), root.kids.map { it.start to it.end })
        assertEquals(listOf(0.25, 0.5, 0.75), root.kids[1].kids[0].kids.map { it.start })
    }

    @Test
    fun aTapFindsTheSliceUnderIt() {
        val root = quarters()
        fun hit(at: Slice, dx: Double, dy: Double) = hitSlice(at, SunburstBy.PLACE, 100.0, dx, dy)
        assertSame(root, hit(root, 0.0, 0.0))
        // Just right of twelve o'clock, first ring: column A holds the first quarter.
        assertEquals("A", hit(root, 20.0, -35.0)?.name)
        assertEquals("B", hit(root, -40.0, 0.0)?.name)
        assertEquals("D", hit(root, -95.0, 0.0)?.placed?.book?.title)
        assertNull(hit(root, 90.0, 90.0))
        assertEquals("B", hit(root.kids[1].kids[0], 60.0, 0.0)?.placed?.book?.title)
    }

    @Test
    fun aLongNameTakesTwoLines() {
        val width = { t: String -> t.length * 7f }
        assertEquals(listOf("Portuguese", "Classics"), labelLines("PortugueseClassics", 80f, true, width))
        assertEquals(listOf("Portuguese…"), labelLines("PortugueseClassics", 80f, false, width))
        assertEquals(listOf("Poetry"), labelLines("Poetry", 80f, true, width))
        assertEquals(emptyList(), labelLines("Poetry", 20f, false, width))
    }
}
