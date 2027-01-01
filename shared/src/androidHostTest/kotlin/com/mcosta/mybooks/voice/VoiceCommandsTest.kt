package com.mcosta.mybooks.voice

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.platform.SpeechProblem
import com.mcosta.mybooks.platform.SpokenLanguage
import com.mcosta.mybooks.platform.localeTag
import com.mcosta.mybooks.platform.speechProblem
import android.speech.SpeechRecognizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceCommandsTest {
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.contentOrNull

    @Test
    fun phrasesMeanWhatTheyMeanOnTheWebsite() {
        val phrases = Json.parseToJsonElement(File("../voice/phrases.json").readText()).jsonArray.map { it.jsonObject }
        assertTrue(phrases.size > 40)
        for (phrase in phrases) {
            val said = phrase.text("say")!!
            val means = phrase.getValue("means").jsonObject
            val expected = when (val kind = means.text("kind")) {
                "search" -> Heard.Search(means.text("words")!!)
                "page" -> Heard.Page(means.getValue("page").jsonPrimitive.int, means.text("title"))
                "finished" -> Heard.Finished(means.text("title"))
                "add" -> Heard.Add(means.text("title")!!, ReadingStatus.valueOf(means.text("status")!!))
                "where" -> Heard.Where(means.text("title")!!)
                else -> error("$kind isn't known here")
            }
            assertEquals(expected, hear(said), said)
        }
    }

    private var ids = 0L
    private fun book(title: String, authors: String = "Someone") = Book(id = ++ids, title = title, authors = authors)
    private val books = listOf(
        book("Emma", "Jane Austen"), book("Os Maias", "Eça de Queirós"), book("Ensaio sobre a Cegueira", "José Saramago"),
        book("Ensaio sobre a Lucidez", "José Saramago"), book("Emma e Outras Histórias"), book("Dune: Messiah", "Frank Herbert"),
        book("O Ano da Morte de Ricardo Reis", "José Saramago"),
    )
    private fun said(title: String) = booksSaid(title, books).map { it.id }

    @Test
    fun theBookThatWasSaid() {
        assertEquals(listOf(1L), said("emma"))
        assertEquals(listOf(2L), said("Maias"))
        assertEquals(listOf(3L), said("o ensaio sobre a cegueira"))
        assertEquals(listOf(1L), said("a Emma"))
        assertEquals(listOf(2L), said("OS MAÍAS"))
        assertEquals(listOf(6L), said("Dune"))
        assertEquals(listOf(3L, 4L), said("ensaio"))
        assertEquals(listOf(7L), said("Ricardo Reis"))
        assertEquals(listOf(1L), said("Emma by Jane Austen"))
        assertEquals(emptyList(), said("Ma"))
        assertEquals(emptyList(), said("o"))
        assertEquals(emptyList(), said("?"))
    }

    @Test
    fun aTitleInTheLibraryWinsOverACommand() {
        assertIs<Heard.Where>(commandIn("Where is Emma?", books))
        assertNull(commandIn("where is Emma", books + book("Where Is Emma?")))
        assertNull(commandIn("Emma", books))
    }

    @Test
    fun aNumberTooBigForAnyBookIsASearch() {
        assertIs<Heard.Search>(hear("page 99999999999999"))
    }

    @Test
    fun listensInPortugalsPortugueseAndThePhonesOwnEnglish() {
        assertEquals("pt-PT", localeTag(SpokenLanguage.PORTUGUESE, Locale.forLanguageTag("pt-BR")))
        assertEquals("en-US", localeTag(SpokenLanguage.ENGLISH, Locale.US))
        assertEquals("en-GB", localeTag(SpokenLanguage.ENGLISH, Locale.forLanguageTag("pt-PT")))
    }

    @Test
    fun whatThePhoneReportsIsSaidPlainly() {
        assertEquals(SpeechProblem.NOTHING_HEARD, speechProblem(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(SpeechProblem.NOT_ALLOWED, speechProblem(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals(SpeechProblem.NETWORK, speechProblem(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(SpeechProblem.LANGUAGE, speechProblem(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
        assertEquals(SpeechProblem.BUSY, speechProblem(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals(SpeechProblem.OTHER, speechProblem(SpeechRecognizer.ERROR_CLIENT))
    }
}
