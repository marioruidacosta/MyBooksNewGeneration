package com.mcosta.mybooks.ui.scan

import com.mcosta.mybooks.domain.isbnCheckOk

/** A key of the ISBN keypad. */
sealed interface KeypadKey {
    data class Digit(val d: Char) : KeypadKey
    data object X : KeypadKey
    data object Back : KeypadKey
    /** "978-" or "979-": fills the start in one tap. */
    data class Prefix(val p: String) : KeypadKey
}

enum class KeypadVerdict { Typing, Right, Wrong }

private val PREFIX = Regex("^97[89]")

/** What has been typed on the ISBN keypad (as the website's keypad.ts): digits, and an X only as the 10th. */
data class IsbnKeypadState(val digits: String = "") {
    fun press(key: KeypadKey): IsbnKeypadState = when (key) {
        is KeypadKey.Prefix -> copy(digits = (key.p + if (PREFIX.containsMatchIn(digits)) digits.drop(3) else digits).take(13))
        KeypadKey.Back -> copy(digits = digits.dropLast(1))
        KeypadKey.X -> if (digits.length == 9 && !PREFIX.containsMatchIn(digits)) copy(digits = digits + "X") else this
        is KeypadKey.Digit -> if (digits.length >= 13 || digits.endsWith("X")) this else copy(digits = digits + key.d)
    }

    /** "978 972 004714 4" for an ISBN-13 (and anything starting 978/979), "9 720 04714 3" for an ISBN-10. */
    val grouped: String
        get() {
            val sizes = if (PREFIX.containsMatchIn(digits)) listOf(3, 3, 6, 1) else listOf(1, 3, 5, 1)
            val parts = mutableListOf<String>()
            var at = 0
            for (n in sizes) {
                if (at >= digits.length) break
                parts += digits.substring(at, minOf(at + n, digits.length))
                at += n
            }
            return parts.joinToString(" ")
        }

    /** Right or wrong once the number is complete (13 starting 978/979, or 10 not starting so); typing until then. */
    val verdict: KeypadVerdict
        get() {
            val complete = digits.length == 13 || (digits.length == 10 && !PREFIX.containsMatchIn(digits))
            return when {
                !complete -> KeypadVerdict.Typing
                (digits.length == 10 || PREFIX.containsMatchIn(digits)) && isbnCheckOk(digits) -> KeypadVerdict.Right
                else -> KeypadVerdict.Wrong
            }
        }
}
