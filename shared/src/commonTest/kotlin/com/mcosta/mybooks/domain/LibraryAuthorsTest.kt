package com.mcosta.mybooks.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryAuthorsTest {
    private val authors = LibraryAuthors(
        listOf(
            Book(title = "Noites Brancas", authors = "Fyodor Dostoevsky, Nina Guerra, Filipe Guerra"),
            Book(title = "Flores", authors = "Afonso Cruz"),
            Book(title = "A casa do diabo", authors = "Mafalda Ivo Cruz"),
            Book(title = "Lições de Grego", authors = "Han Kang"),
            Book(title = "O Jogador", authors = "Fyodor Dostoevsky"),
        ),
    )

    /** The National Library lists some writers by surname alone ("Dostoievski"). */
    @Test fun aLoneSurnameIsTheOneAuthorWithIt() = assertEquals("Fyodor Dostoevsky", authors.spelling("Dostoievski"))

    @Test fun aSurnameTwoAuthorsShareIsLeftAlone() = assertEquals("Cruz", authors.spelling("Cruz"))

    @Test fun translatorsAreNotTheBooksAuthors() = assertEquals("Guerra", LibraryAuthors(listOf(Book(title = "X", authors = "Ana Lopes, Nina Guerra"))).spelling("Guerra"))

    @Test fun theSameAuthorIsWrittenAsTheLibraryWritesThem() = assertEquals("Han Kang", authors.spelling("Kang Han"))

    @Test fun anAuthorNotInTheLibraryStaysAsItIs() = assertEquals("Lídia Jorge", authors.spelling("Lídia Jorge"))
}
