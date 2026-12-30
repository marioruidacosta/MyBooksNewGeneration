package com.mcosta.mybooks.data.suggestions

import kotlin.test.Test
import kotlin.test.assertEquals

class HiddenSuggestionsTest {
    @Test
    fun hiddenKeysAddUp() {
        val hidden = HiddenSuggestions(null)
        hidden.hide("a")
        hidden.addAll(listOf("b", " ", "a"))
        assertEquals(setOf("a", "b"), hidden.keys.value)
    }
}
