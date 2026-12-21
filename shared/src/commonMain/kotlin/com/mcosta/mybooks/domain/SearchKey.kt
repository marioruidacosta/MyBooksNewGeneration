package com.mcosta.mybooks.domain

/** Removes accents: decomposes characters (NFD) and drops the combining marks ("Ética" → "Etica"). */
expect fun foldAccents(text: String): String

/** Folds text for searching: lowercase and without accents ("Ética" → "etica", "José" → "jose"). */
fun searchKey(text: String): String = foldAccents(text).lowercase()

/**
 * Who an author is, whatever the name order: the folded words of [name], sorted ("Han Kang" and "Kang Han" → "han kang").
 * Catalogues file names as "Surname, Forename" and the app turns them round, which puts names already written surname
 * first (Han Kang, Mo Yan) the wrong way; comparing words, not order, still finds the same person. Each word is also
 * spelled the same whatever the transliteration ("Dostoiévski", "Dostoevsky" and "Dostoyevsky" → "dostoevski").
 */
fun authorKey(name: String): String = nameWords(name).sorted().joinToString(" ")

/** Who a publisher is, ignoring case, accents and punctuation ("Tinta-da-China" and "Tinta da China" → "tinta da china"). */
fun publisherMatchKey(name: String): String = searchKey(name).split(nonNameChars).filter(String::isNotEmpty).joinToString(" ")

/** The folded words of [name], in order, each spelled as [authorKey] spells it. */
internal fun nameWords(name: String): List<String> =
    searchKey(name).split(nonNameChars).filter(String::isNotEmpty).map(::transliterated)

/** Portuguese, French and English transliterations of Russian names alike: Tchékhov/Chekhov, Turguéniev/Turgenev. */
private fun transliterated(word: String): String =
    word.replace("tch", "ch").replace("zh", "j").replace(softGu, "g").replace('y', 'i').replace("ie", "e")

private val softGu = Regex("gu(?=[ei])")

private val nonNameChars = Regex("[^\\p{L}\\p{N}]+")

/** Unicode combining marks (category Mn), removed after decomposition. */
internal val combiningMarks = Regex("\\p{Mn}+")
