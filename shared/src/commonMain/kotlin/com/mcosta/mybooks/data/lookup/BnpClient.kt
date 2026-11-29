package com.mcosta.mybooks.data.lookup

import com.mcosta.mybooks.domain.Book
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import nl.adaptivity.xmlutil.EventType
import nl.adaptivity.xmlutil.XmlReader
import nl.adaptivity.xmlutil.xmlStreaming

/** A book's edition as printed and its translators (comma-separated), as PORBASE records them; null when it hasn't them. */
data class BnpEdition(val edition: String?, val translator: String?)

/**
 * Biblioteca Nacional de Portugal (PORBASE) URN resolver, which returns Dublin Core XML for an ISBN, and UNIMARC for
 * the edition and the translators (Dublin Core names people without their role).
 * A missing record is HTTP 200 with `<urn-response><error>Registo inexistente</error></urn-response>`.
 */
class BnpClient(
    private val http: HttpClient,
    private val baseUrl: String = "https://urn.porbase.org",
) : BookLookupService {

    override suspend fun lookup(isbn: String): LookupResult = lookupCatching {
        val book = dublinCore(isbn) ?: return LookupResult.NotFound
        // Best effort: without the UNIMARC record the book is still found, without these two fields.
        val more = try {
            lookupEdition(isbn)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        LookupResult.Found(book.copy(edition = more?.edition, translator = more?.translator))
    }

    /** The Dublin Core record alone: a cover search needs nothing else. */
    override suspend fun lookupCover(isbn: String): Book? =
        (lookupCatching { dublinCore(isbn)?.let { LookupResult.Found(it) } ?: LookupResult.NotFound } as? LookupResult.Found)
            ?.book?.takeIf { it.coverUrl != null }

    /**
     * The edition (UNIMARC 205 $a) and the translators (each 7xx with role $4 730, as "first last"), or null when PORBASE
     * has no record. Throws when PORBASE can't be reached or read.
     */
    suspend fun lookupEdition(isbn: String): BnpEdition? {
        val body = http.getOrNull("$baseUrl/isbn/unimarc/xml?id=$isbn") ?: return null
        val fields = parseUnimarc(body) ?: return null
        fun first(sub: List<Pair<String, String>>, code: String) = sub.firstOrNull { it.first == code }?.second?.let(::cleanText)?.ifEmpty { null }
        val edition = fields.firstOrNull { it.first == "205" }?.let { first(it.second, "a") }
        val translators = fields.filter { (tag, sub) -> tag.startsWith("7") && sub.any { it.first == "4" && it.second.trim() == "730" } }
            .mapNotNull { (_, sub) -> listOfNotNull(first(sub, "b"), first(sub, "a")).joinToString(" ").ifEmpty { null } }
            .distinct()
        return BnpEdition(edition, translators.joinToString(", ").ifEmpty { null })
    }

    private suspend fun dublinCore(isbn: String): Book? {
        val body = http.getOrNull("$baseUrl/isbn/dc/xml?id=$isbn") ?: return null
        val record = parseDublinCore(body) ?: return null
        fun values(name: String): List<String> = record[name].orEmpty().map(::cleanText).filter { it.isNotEmpty() }
        val title = values("title").firstOrNull()?.let(::bnpTitle)?.takeIf { it.isNotBlank() }
            ?: return null
        return Book(
                isbn = isbn,
                title = title,
                authors = values("creator").map(::bnpPersonName).joinToString(", "),
                // dc:publisher lists the publisher first, then the place of publication.
                publisher = values("publisher").firstOrNull(),
                publishedYear = yearFrom(values("date").firstOrNull()),
                pageCount = values("format").firstNotNullOfOrNull(::pagesFrom),
                coverUrl = httpsUrl(values("identifier").firstOrNull { "/ImagesBN/" in it }),
            )
    }

    /** Each datafield's tag and its subfields (code, text), in order; null when the root is an error, not a record. */
    private fun parseUnimarc(text: String): List<Pair<String, List<Pair<String, String>>>>? {
        val reader = xmlStreaming.newGenericReader(text)
        val fields = mutableListOf<Pair<String, List<Pair<String, String>>>>()
        var root: String? = null
        var tag: String? = null
        var subfields = mutableListOf<Pair<String, String>>()
        while (reader.hasNext()) {
            when (reader.next()) {
                EventType.START_ELEMENT -> {
                    if (root == null) root = reader.localName
                    when (reader.localName) {
                        "datafield" -> { tag = reader.getAttributeValue(null, "tag"); subfields = mutableListOf() }
                        "subfield" -> if (tag != null) subfields.add((reader.getAttributeValue(null, "code") ?: "") to reader.elementText())
                    }
                }
                EventType.END_ELEMENT -> if (reader.localName == "datafield") {
                    tag?.let { fields.add(it to subfields) }
                    tag = null
                }
                else -> Unit
            }
        }
        return when (root) {
            "collection", "record" -> fields
            "urn-response" -> null
            else -> throw IllegalStateException("Not a UNIMARC record")
        }
    }

    /** Dublin Core element texts by local name, or null when the root isn't `dc` (e.g. `urn-response` errors). */
    private fun parseDublinCore(text: String): Map<String, List<String>>? {
        // The generic (pure Kotlin) reader behaves the same on every platform.
        val reader = xmlStreaming.newGenericReader(text)
        val values = mutableMapOf<String, MutableList<String>>()
        var root: String? = null
        while (reader.hasNext()) {
            if (reader.next() != EventType.START_ELEMENT) continue
            if (root == null) root = reader.localName
            if (reader.namespaceURI == DC_NS) values.getOrPut(reader.localName) { mutableListOf() }.add(reader.elementText())
        }
        return if (root == "dc") values else null
    }

    private fun XmlReader.elementText(): String {
        val text = StringBuilder()
        while (true) {
            when (next()) {
                EventType.TEXT, EventType.CDSECT, EventType.ENTITY_REF, EventType.IGNORABLE_WHITESPACE -> text.append(this.text)
                EventType.END_ELEMENT -> return text.toString()
                else -> Unit
            }
        }
    }

    private companion object {
        const val DC_NS = "http://purl.org/dc/elements/1.1/"
    }
}

/** Removes the "?" PORBASE puts before words to skip when sorting: "?A ?violência" → "A violência". */
internal fun bnpTitle(title: String): String =
    title.replace(Regex("(?:^|(?<=\\s))\\?(?=\\S)"), "").trim()

/** "Cossery, Albert, 1913-2008" → "Albert Cossery"; life dates are dropped. */
internal fun bnpPersonName(heading: String): String {
    val parts = heading.split(",").map { it.trim() }.filter { it.isNotEmpty() && it.none(Char::isDigit) }
    return when (parts.size) {
        0 -> heading.trim()
        1 -> parts[0]
        else -> "${parts[1]} ${parts[0]}"
    }
}

/** "181, [3] p., 21 cm" → 181; "[200] p." → 200. */
private fun pagesFrom(format: String): Int? {
    val beforePages = format.substringBefore(" p.", missingDelimiterValue = "").ifEmpty { return null }
    return Regex("\\d+").find(beforePages)?.value?.toIntOrNull()
}
