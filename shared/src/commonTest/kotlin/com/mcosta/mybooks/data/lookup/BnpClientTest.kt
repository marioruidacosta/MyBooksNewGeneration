package com.mcosta.mybooks.data.lookup

import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.BeforeTest
import kotlin.test.Test
import com.mcosta.mybooks.testing.fixture

class BnpClientTest {
    private val server = FakeHttpServer()
    private lateinit var client: BnpClient

    @BeforeTest
    fun setUp() {
        client = BnpClient(server.httpClient(), baseUrl = server.baseUrl)
    }


    private fun xml(name: String) = FakeResponse().setHeader("Content-Type", "text/xml;charset=utf-8").setBody(fixture(name))

    @Test
    fun foundMapsFields() = runTest {
        server.enqueue(xml("bnp_found.xml"))
        val book = (client.lookup("9789726084884") as LookupResult.Found).book
        assertEquals("A violência e o escárnio", book.title)
        assertEquals("Albert Cossery", book.authors)
        assertEquals("Antígona", book.publisher)
        assertEquals(2026, book.publishedYear)
        assertEquals(181, book.pageCount)
        assertEquals("9789726084884", book.isbn)
        assertEquals(
            "https://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?skey=&doc=2283108&img=222422&save=true",
            book.coverUrl,
        )
        assertEquals("/isbn/dc/xml?id=9789726084884", server.takeRequest().path)
    }

    @Test
    fun subtitleMarkersRemovedAndCopyrightYearParsed() = runTest {
        server.enqueue(xml("bnp_middlemarch.xml"))
        val book = (client.lookup("9789896412630") as LookupResult.Found).book
        assertEquals("Middlemarch: um estudo da vida de província", book.title)
        assertEquals("George Eliot", book.authors)
        assertEquals("Relógio d'Água", book.publisher)
        assertEquals(2011, book.publishedYear)
        assertEquals(809, book.pageCount)
    }

    @Test
    fun recordWithoutImageHasNoCover() = runTest {
        server.enqueue(xml("bnp_no_cover.xml"))
        assertNull((client.lookup("9789896412630") as LookupResult.Found).book.coverUrl)
    }

    @Test
    fun registoInexistenteIsNotFound() = runTest {
        server.enqueue(xml("bnp_not_found.xml"))
        assertEquals(LookupResult.NotFound, client.lookup("9780000000002"))
    }

    @Test
    fun serverErrorIsError() = runTest {
        server.enqueue(FakeResponse().setResponseCode(503))
        assertTrue(client.lookup("9789726084884") is LookupResult.Error)
    }

    @Test
    fun malformedXmlIsError() = runTest {
        server.enqueue(FakeResponse().setBody("<html><body>maintenance"))
        assertTrue(client.lookup("9789726084884") is LookupResult.Error)
    }

    @Test
    fun authorNameFormatting() {
        assertEquals("Albert Cossery", bnpPersonName("Cossery, Albert, 1913-2008"))
        assertEquals("George Eliot", bnpPersonName("Eliot, George"))
        assertEquals("Miguel Serras Pereira", bnpPersonName("Pereira, Miguel Serras, 1949-"))
        assertEquals("Platão", bnpPersonName("Platão, 427-347 a.C."))
        assertEquals("Camões", bnpPersonName("Camões"))
    }

    @Test
    fun nonSortMarkersRemovedButRealQuestionMarksKept() {
        assertEquals("A violência e o escárnio", bnpTitle("?A ?violência e o escárnio"))
        assertEquals("Porquê?", bnpTitle("Porquê?"))
        assertEquals("Quem? Eu?", bnpTitle("Quem? Eu?"))
    }

    @Test
    fun editionAndTranslatorsFromUnimarc() = runTest {
        server.enqueue(xml("bnp_found.xml"))
        server.enqueue(xml("bnp_unimarc.xml"))
        val book = (client.lookup("9789722370769") as LookupResult.Found).book
        assertEquals("1ª ed", book.edition)
        assertEquals("Tânia Ganho", book.translator)
        server.takeRequest()
        assertEquals("/isbn/unimarc/xml?id=9789722370769", server.takeRequest().path)
    }

    @Test
    fun severalTranslatorsAreJoined() = runTest {
        val second = """<datafield ind1=" " ind2="1" tag="701"><subfield code="a">Lopes</subfield><subfield code="b">Ana</subfield><subfield code="4">730</subfield></datafield>"""
        val illustrator = """<datafield ind1=" " ind2="1" tag="702"><subfield code="a">Silva</subfield><subfield code="b">Rui</subfield><subfield code="4">440</subfield></datafield>"""
        server.enqueue(xml("bnp_found.xml"))
        server.enqueue(xml("bnp_unimarc.xml").let { it.setBody(it.body.replace("</record>", second + illustrator + "</record>")) })
        assertEquals("Ana Lopes, Tânia Ganho", (client.lookup("9789722370769") as LookupResult.Found).book.translator?.split(", ")?.sorted()?.joinToString(", "))
    }

    @Test
    fun aFailedUnimarcRequestStillFindsTheBook() = runTest {
        server.enqueue(xml("bnp_found.xml"))
        server.enqueue(FakeResponse().setResponseCode(500))
        val book = (client.lookup("9789726084884") as LookupResult.Found).book
        assertEquals("A violência e o escárnio", book.title)
        assertNull(book.edition)
        assertNull(book.translator)
    }

    @Test
    fun aMissAsksForNoUnimarcRecord() = runTest {
        server.enqueue(xml("bnp_not_found.xml"))
        client.lookup("9780000000002")
        server.takeRequest()
        assertEquals(0, server.requestCount)
    }

    @Test
    fun editionLookupReadsOnlyTheUnimarcRecord() = runTest {
        server.enqueue(xml("bnp_unimarc.xml"))
        assertEquals(BnpEdition("1ª ed", "Tânia Ganho"), client.lookupEdition("9789722370769"))
        assertEquals("/isbn/unimarc/xml?id=9789722370769", server.takeRequest().path)
        assertEquals(0, server.requestCount)
    }
}
