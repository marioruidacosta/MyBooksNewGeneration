package com.mcosta.mybooks.data.releases

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.searchKey

data class FavouritePublisher(val name: String, val books: Int)

private val NO_PUBLISHER = Regex("""\bs\.\s?n\.""", RegexOption.IGNORE_CASE)

/** Publishers with at least 3 of the reader's [books] ("[s.n.]" and the like aren't publishers), most books first. */
fun favouritePublishers(books: List<Book>): List<FavouritePublisher> =
    books.mapNotNull { b -> b.publisher?.trim(' ', '[', ']')?.takeIf { it.isNotEmpty() && !NO_PUBLISHER.containsMatchIn(it) } }
        .groupBy { searchKey(it) }
        .values
        .filter { it.size >= 3 }
        .map { names -> FavouritePublisher(names.groupingBy { it }.eachCount().maxBy { it.value }.key, names.size) }
        .sortedWith(compareByDescending<FavouritePublisher> { it.books }.thenBy { searchKey(it.name) })
