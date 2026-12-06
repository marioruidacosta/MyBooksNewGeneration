package com.mcosta.mybooks.domain

/**
 * The library's authors (each book's first author; the others are mostly translators), to write a name from a
 * catalogue as the library writes it: "Kang Han" is the library's "Han Kang", and a lone surname ("Dostoievski", as
 * the National Library lists some writers) is the one library author with that surname.
 */
class LibraryAuthors(library: List<Book>) {
    private val byKey = mutableMapOf<String, String>()
    private val bySurname = mutableMapOf<String, MutableSet<String>>()

    init {
        for (book in library) {
            val name = book.authors.substringBefore(',').trim()
            val words = nameWords(name)
            if (words.isEmpty()) continue
            val key = authorKey(name)
            byKey.getOrPut(key) { name }
            bySurname.getOrPut(words.last()) { mutableSetOf() } += key
        }
    }

    /** [name] as the library writes that author; unchanged when the library doesn't have them, or can't tell which. */
    fun spelling(name: String): String {
        byKey[authorKey(name)]?.let { return it }
        val only = nameWords(name).singleOrNull()?.let { bySurname[it]?.singleOrNull() } ?: return name
        return byKey.getValue(only)
    }
}
