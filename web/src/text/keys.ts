import type { Book } from '../sync/model'
import { normalizeIsbn } from './isbn'

/** Removes accents: decomposes (NFD) and drops the combining marks ("Ética" gives "Etica"). */
export function foldAccents(text: string): string {
  return text.normalize('NFD').replace(/\p{Mn}+/gu, '')
}

/** Lowercase and without accents ("José" gives "jose"). */
export function searchKey(text: string): string {
  return foldAccents(text).toLowerCase()
}

/** "Ensaio sobre a Cegueira: romance" and "Ensaio Sobre a Cegueira" are the same book. */
export function catalogTitleKey(title: string): string {
  const i = title.indexOf(':')
  return searchKey((i < 0 ? title : title.slice(0, i)).trim())
}

/** Portuguese, French and English transliterations of Russian names alike: Tchékhov/Chekhov, Turguéniev/Turgenev. */
const transliterated = (word: string): string =>
  word.replace(/tch/g, 'ch').replace(/zh/g, 'j').replace(/gu(?=[ei])/g, 'g').replace(/y/g, 'i').replace(/ie/g, 'e')

/** The folded words of a name, in order, each spelled as authorKey spells it. */
const nameWords = (name: string): string[] =>
  searchKey(name)
    .split(/[^\p{L}\p{N}]+/u)
    .filter((w) => w.length > 0)
    .map(transliterated)

/**
 * Who an author is, whatever the name order: the folded words of the name, sorted. Each word is also spelled the
 * same whatever the transliteration ("Dostoiévski", "Dostoevsky" and "Dostoyevsky" all give "dostoevski").
 */
export function authorKey(name: string): string {
  return nameWords(name).sort().join(' ')
}

/** Who a publisher is, ignoring case, accents and punctuation ("Tinta-da-China" and "Tinta da China": "tinta da china"). */
export function publisherMatchKey(name: string): string {
  return searchKey(name)
    .split(/[^\p{L}\p{N}]+/u)
    .filter((w) => w.length > 0)
    .join(' ')
}

/** The first of "A, B". */
export function firstAuthor(authors: string): string {
  const i = authors.indexOf(',')
  return (i < 0 ? authors : authors.slice(0, i)).trim()
}

export function firstAuthorKey(authors: string): string {
  return authorKey(firstAuthor(authors))
}

/**
 * A name from a catalogue as the library writes that author (each book's first author; the others are mostly
 * translators): "Kang Han" is the library's "Han Kang", and a lone surname ("Dostoievski", as the National Library
 * lists some writers) is the one library author with that surname. Unchanged when the library doesn't have them, or
 * can't tell which.
 */
export function libraryAuthors(library: Book[]): (name: string) => string {
  const byKey = new Map<string, string>()
  const bySurname = new Map<string, Set<string>>()
  for (const book of library) {
    const name = firstAuthor(book.authors)
    const words = nameWords(name)
    if (words.length === 0) continue
    const key = authorKey(name)
    if (!byKey.has(key)) byKey.set(key, name)
    const surname = words[words.length - 1]
    const keys = bySurname.get(surname) ?? new Set<string>()
    keys.add(key)
    bySurname.set(surname, keys)
  }
  return (name) => {
    const known = byKey.get(authorKey(name))
    if (known !== undefined) return known
    const words = nameWords(name)
    const keys = words.length === 1 ? bySurname.get(words[0]) : undefined
    return keys?.size === 1 ? (byKey.get([...keys][0]) ?? name) : name
  }
}

export type Candidate = { isbn?: string | null; title: string; authors: string }

/** The library's copy of a candidate: same ISBN, or the same title (before any subtitle) by the same first author. */
export function findInLibrary(candidate: Candidate, books: Book[]): Book | undefined {
  const isbn = candidate.isbn ?? null
  const byIsbn = isbn !== null ? books.find((b) => b.isbn === isbn) : undefined
  if (byIsbn) return byIsbn
  const title = catalogTitleKey(candidate.title)
  const author = authorKey(libraryAuthors(books)(firstAuthor(candidate.authors)))
  return books.find((b) => catalogTitleKey(b.title) === title && firstAuthorKey(b.authors) === author)
}

/** The library by ISBN and by title and first author, each book's keys worked out once: for many lookups, as the app's LibraryIndex. */
export function libraryIndex(books: Book[]) {
  const spelling = libraryAuthors(books)
  const key = (title: string, authors: string) => `${catalogTitleKey(title)}|${authorKey(spelling(firstAuthor(authors)))}`
  // As 13 digits: the book page keeps an ISBN as it was typed.
  const isbns = new Set(books.flatMap((b) => (b.isbn === null ? [] : [normalizeIsbn(b.isbn) ?? b.isbn])))
  const titles = new Map<string, Book[]>()
  for (const b of books) {
    const k = key(b.title, b.authors)
    titles.set(k, [...(titles.get(k) ?? []), b])
  }
  return {
    hasIsbn: (isbn: string): boolean => isbns.has(isbn),
    /** Whether findInLibrary finds it. */
    contains: ({ isbn, title, authors }: Candidate): boolean => (isbn != null && isbns.has(isbn)) || titles.has(key(title, authors)),
    /** The books with this title by this first author; none without an author (a title alone isn't a book). */
    copies: (title: string, authors: string): Book[] => (firstAuthor(authors) === '' ? [] : titles.get(key(title, authors)) ?? []),
  }
}
