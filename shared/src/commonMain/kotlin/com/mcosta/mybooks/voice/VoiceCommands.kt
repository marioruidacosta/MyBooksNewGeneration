package com.mcosta.mybooks.voice

import com.mcosta.mybooks.data.authors.catalogTitleKey
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.searchKey

// What was said, in English or Portuguese, as the website's `voice/commands.ts`: both are tested with voice/phrases.json.

sealed interface Heard {
    data class Search(val words: String) : Heard

    /** Something to do, and not a search. */
    sealed interface Command : Heard

    /** The page reached; of the book being read when no title was said. */
    data class Page(val page: Int, val title: String?) : Command
    data class Finished(val title: String?) : Command
    data class Add(val title: String, val status: ReadingStatus) : Command
    data class Where(val title: String) : Command
}

/** A page spoken as a word: the small numbers are often written out. */
private val numbers = listOf(
    listOf("one", "um", "uma"), listOf("two", "dois", "duas"), listOf("three", "tres"), listOf("four", "quatro"), listOf("five", "cinco"),
    listOf("six", "seis"), listOf("seven", "sete"), listOf("eight", "oito"), listOf("nine", "nove"), listOf("ten", "dez"),
)
private val number = """\d{1,3}(?:[.,]\d{3})+|\d+|${numbers.flatten().joinToString("|")}"""

/** Null for a number no book has pages for. */
private fun numberOf(text: String): Int? {
    val word = numbers.indexOfFirst { text in it }
    return if (word >= 0) word + 1 else text.filter { it.isDigit() }.toIntOrNull()
}

// Each pattern reads the words without accents or capitals; the title is then taken from the words as they were said.
/** The page, then the title. */
private val pagePatterns = listOf(
    Regex("^(?:(?:i'm|im|i am) )?(?:now )?(?:(?:on|at) )?page ($number)(?: (?:of|in|on) (.+))?$"),
    Regex("^(?:(?:estou|vou|ja vou|ja estou|cheguei) )?(?:(?:na|a) )?pagina ($number)(?: (?:de|do|da|dos|das|no|na|em) (.+))?$"),
)
private val finishedPatterns = listOf(
    Regex("^(?:(?:i|i've|ive|i have) )?(?:just )?finished(?: reading)?(?: (.+))?$"),
    Regex("^(?:ja )?(?:acabei|terminei)(?: de ler)?(?: (.+))?$"),
)
private val addPatterns = listOf(
    Regex("^(?:add|put) (.+?) (?:(?:to|on|in) )?(?:my )?(?:to buy|wish ?list)(?: list)?$") to ReadingStatus.WISHLIST,
    Regex("^(?:add|put) (.+?) (?:(?:to|on|in) )?(?:my )?(?:to read|to-read|reading list)(?: list)?$") to ReadingStatus.TO_READ,
    Regex("^i want to buy (.+)$") to ReadingStatus.WISHLIST,
    Regex("^i want to read (.+)$") to ReadingStatus.TO_READ,
    Regex("^add (.+)$") to ReadingStatus.TO_READ,
    Regex("^(?:adiciona|adicionar|acrescenta|junta|poe|mete) (.+?) (?:(?:a|na) lista )?(?:(?:para|por|a|de) )?(?:comprar|compras|desejos)$") to ReadingStatus.WISHLIST,
    Regex("^(?:adiciona|adicionar|acrescenta|junta|poe|mete) (.+?) (?:(?:a|na) lista )?(?:(?:para|por|a|de) )?(?:ler|leitura)$") to ReadingStatus.TO_READ,
    Regex("^quero comprar (.+)$") to ReadingStatus.WISHLIST,
    Regex("^quero ler (.+)$") to ReadingStatus.TO_READ,
    Regex("^(?:adiciona|adicionar|acrescenta) (.+)$") to ReadingStatus.TO_READ,
)
private val wherePatterns = listOf(
    Regex("^where(?:'s| is| are| did i put) (?:my (?:copy of )?)?(.+)$"),
    Regex("^onde (?:e que )?(?:eu )?(?:esta|estao|pus|guardei|deixei|tenho) (.+)$"),
)

/** Words that name the book in hand and no title. */
private val thisBook = setOf("it", "this", "my book", "the book", "this book", "o livro", "o meu livro", "este livro", "este", "livro")
private val whitespace = Regex("\\s+")
private val lastStop = Regex("[.?!…]+$")

/** What was heard without the full stop or question mark some phones put at its end. */
fun withoutStop(said: String): String = said.trim().replace(lastStop, "")

/** What [said] asks for; a search for its words when it is no command. */
fun hear(said: String): Heard {
    val words = withoutStop(said).replace('’', '\'').replace('‘', '\'').split(whitespace).filter { it.isNotEmpty() }
    val plain = words.joinToString(" ") { searchKey(it) }

    /** The title as it was said: the last words, as many as the pattern took. */
    fun titleOf(title: String?): String? {
        if (title.isNullOrEmpty() || title in thisBook) return null
        val first = plain.substring(0, plain.lastIndexOf(title)).count { it == ' ' }
        val taken = words.drop(first).take(title.split(' ').size)
        val named = taken.take(2).joinToString(" ") { searchKey(it) } in setOf("the book", "o livro")
        return (if (named) taken.drop(2) else taken).joinToString(" ")
    }

    for (pattern in pagePatterns) {
        val found = pattern.find(plain)?.groupValues ?: continue
        val page = numberOf(found[1]) ?: continue
        return Heard.Page(page, titleOf(found[2]))
    }
    for (pattern in finishedPatterns) {
        val found = pattern.find(plain)?.groupValues ?: continue
        return Heard.Finished(titleOf(found[1]))
    }
    for ((pattern, status) in addPatterns) {
        val title = titleOf(pattern.find(plain)?.groupValues?.get(1)) ?: continue
        return Heard.Add(title, status)
    }
    for (pattern in wherePatterns) {
        val title = titleOf(pattern.find(plain)?.groupValues?.get(1)) ?: continue
        return Heard.Where(title)
    }
    return Heard.Search(words.joinToString(" "))
}

private val articles = setOf("the", "a", "an", "o", "os", "as", "um", "uma")

/** Said between a title and its author: "Emma by Jane Austen". */
private val by = setOf("by", "de", "do", "da")
private val notWord = Regex("[^\\p{L}\\p{N}]+")

private fun wordsOf(text: String): List<String> = searchKey(text).split(notWord).filter { it.isNotEmpty() }
private fun withoutArticle(words: List<String>): List<String> = if (words.size > 1 && words.first() in articles) words.drop(1) else words
private fun bare(text: String): String = withoutArticle(wordsOf(text)).joinToString(" ")

/** Whether [said] is all of [title], give or take an article, capitals, accents and a subtitle. */
fun hasTitle(said: String, title: String): Boolean = bare(said).let { it == bare(title) || it == bare(catalogTitleKey(title)) }

/** What [said] asks the app to do; null for a search. The title of a book in the library is a search, whatever it reads like. */
fun commandIn(said: String, books: List<Book>): Heard.Command? {
    val heard = hear(said) as? Heard.Command ?: return null
    val title = bare(said)
    return heard.takeIf { books.none { bare(it.title) == title } }
}

/** The books [title] can mean: those with exactly that title, else those holding its words, else with the author's help. */
fun booksSaid(title: String, books: List<Book>): List<Book> {
    val said = withoutArticle(wordsOf(title))
    if (said.all { it in articles }) return emptyList()
    books.filter { hasTitle(title, it.title) }.let { if (it.isNotEmpty()) return it }
    books.filter { wordsOf(it.title).containsAll(said) }.let { if (it.isNotEmpty()) return it }
    val named = said.filterNot { it in by }
    return books.filter { wordsOf("${it.title} ${it.authors}").containsAll(named) }
}
