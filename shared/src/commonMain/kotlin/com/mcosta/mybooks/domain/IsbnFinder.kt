package com.mcosta.mybooks.domain

/*
 * The scanner's ISBN rules, as the website's isbnFinder.ts (the same cases test both): a barcode counts only as a book's
 * EAN-13 (978 or 979, right check digit); in read text, the first ISBN-13 (978/979) or ISBN-10 (last character may be X)
 * whose check digit is right. Returned as printed, uppercase; lookups normalise it with [Isbn.normalize].
 */

private val ISBN13 = Regex("""^97[89]\d{10}$""")
private val ISBN10 = Regex("""^\d{9}[\dX]$""")
private val RUN = Regex("""[0-9X][0-9X\- ]{8,20}[0-9X]""")

private fun check13(d: String): Boolean {
    val total = (0 until 12).sumOf { i -> d[i].digitToInt() * if (i % 2 == 0) 1 else 3 }
    return (10 - total % 10) % 10 == d[12].digitToInt()
}

private fun check10(d: String): Boolean =
    (0 until 10).sumOf { i -> (if (d[i] == 'X') 10 else d[i].digitToInt()) * (10 - i) } % 11 == 0

/** Whether [digits] (13 digits, or 10 with a final X allowed) has a right check digit. */
fun isbnCheckOk(digits: String): Boolean = when {
    digits.length == 13 && digits.all(Char::isDigit) -> check13(digits)
    ISBN10.matches(digits) -> check10(digits)
    else -> false
}

/** Whether a barcode's text is a book's: EAN-13 starting 978 or 979 with a right check digit. */
fun isBookBarcode(raw: String): Boolean = ISBN13.matches(raw) && check13(raw)

/** The first ISBN in [text] as printed (13 or 10 characters), or null. */
fun findIsbn(text: String): String? {
    for (run in RUN.findAll(text.uppercase().replace('O', '0'))) {
        val d = run.value.filter { it.isDigit() || it == 'X' }
        for (i in 0..d.length - 13) d.substring(i, i + 13).let { if (ISBN13.matches(it) && check13(it)) return it }
        for (i in 0..d.length - 10) d.substring(i, i + 10).let { if (ISBN10.matches(it) && check10(it)) return it }
    }
    return null
}
