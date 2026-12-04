package com.mcosta.mybooks

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The app is called Libravio wherever a person reads its name: no text in the shared code says "MyBooks" any more. */
class AppNameTest {
    /** Lines that keep the old name on purpose: addresses that must not change. */
    private val allowed = listOf("github.io/MyBooks")

    @Test
    fun noVisibleMyBooksLeft() {
        val literal = Regex("\"[^\"]*(MyBooks|mybooks-)[^\"]*\"")
        val left = File("src/commonMain/kotlin").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                // Comments name the old app by its history; only code a person sees counts.
                val trimmed = line.trim()
                val text = if (trimmed.startsWith("*") || trimmed.startsWith("/*")) "" else line.substringBefore("//")
                if (literal.containsMatchIn(text) && allowed.none { it in text }) "${file.name}:${i + 1}: ${line.trim()}" else null
            }
        }.toList()
        assertEquals(emptyList(), left, "Texts that still say MyBooks")
    }

    @Test
    fun theNameIsLibravio() {
        assertEquals("Libravio", APP_NAME)
        assertEquals("libravio", APP_FILE_PREFIX)
    }
}
