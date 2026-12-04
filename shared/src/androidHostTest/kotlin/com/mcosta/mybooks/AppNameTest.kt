package com.mcosta.mybooks

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The app is called Libravio wherever a person reads its name: no text in the shared code, the Android app or the
 * iPhone shell says "MyBooks" any more.
 */
class AppNameTest {
    /**
     * Lines that keep the old name on purpose: addresses that must not change, and names no person reads (the user
     * agent sent to book services, log tags, the camera's temporary file).
     */
    private val allowed = listOf(
        "github.io/MyBooks", "userAgent = \"MyBooks/", "Log.w(\"MyBooks\"", "println(\"MyBooks:", "\"mybooks-result-",
    )

    /** Every source set that ships (commonMain, androidMain, iosMain), the Android app and the iPhone shell's Swift. */
    private val sources: List<File> = File("src").listFiles { f -> f.isDirectory && f.name.endsWith("Main") }!!.toList() +
        File("../androidApp/src/main") + File("../iosApp")

    @Test
    fun noVisibleMyBooksLeft() {
        val literal = Regex("\"[^\"]*(MyBooks|mybooks-)[^\"]*\"")
        val left = sources.asSequence().flatMap { it.walkTopDown() }.filter { it.extension == "kt" || it.extension == "swift" }.flatMap { file ->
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
