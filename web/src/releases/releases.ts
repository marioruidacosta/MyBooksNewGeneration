import type { Book } from '../sync/model'
import { authorKey, catalogTitleKey, firstAuthor, firstAuthorKey, libraryAuthors, searchKey } from '../text/keys'
import { GENRES, type Genre, type ReleaseBook } from './releasesClient'

// The rules of New in Portugal, with the app's results (`ReleaseSort`, `ReleaseGroups`, `releaseAlert`).

export type ReleaseSort = 'title' | 'author' | 'publisher'

const ARTICLE = /^(o|a|os|as|um|uma|the|an)\s+/

/** A title to order by: case, accents, leading marks (quotes, «) and a leading article aside. */
const titleKey = (title: string): string => searchKey(title.trim()).replace(/^[^\p{L}\p{N}]+/u, '').replace(ARTICLE, '')

/** The first author by surname ("José Saramago" under S), or null without one. */
function surnameKey(authors: string[]): string | null {
  // The National Library sometimes puts several people in one entry.
  const first = authors.flatMap((a) => a.split(',')).map((a) => a.trim()).find((a) => a !== '')
  return first === undefined ? null : searchKey(`${first.slice(first.lastIndexOf(' ') + 1)} ${first}`)
}

/** A publisher as listed, without the cataloguers' brackets; null for none ("[s.n.]": the book names no publisher). */
export function cleanPublisher(raw: string | null): string | null {
  const name = (raw ?? '').replace(/^[ [\]]+|[ [\]]+$/g, '')
  return name === '' || /\bs\.\s?n\./i.test(name) ? null : name
}

export const publisherName = (b: ReleaseBook): string | null => cleanPublisher(b.publisher)

const compare = (a: string, b: string): number => (a < b ? -1 : a > b ? 1 : 0)

/** The books in order; those without an author or publisher last, ties by title. */
export function sorted(books: ReleaseBook[], sort: ReleaseSort): ReleaseBook[] {
  // Keys worked out once per book, not per comparison.
  const keyed = books.map((book) => {
    const name = publisherName(book)
    return {
      book, title: titleKey(book.title),
      key: sort === 'author' ? surnameKey(book.authors) : sort === 'publisher' ? (name === null ? null : searchKey(name)) : '',
    }
  })
  keyed.sort((a, b) => {
    if ((a.key === null) !== (b.key === null)) return a.key === null ? 1 : -1
    return compare(a.key ?? '', b.key ?? '') || compare(a.title, b.title) || compare(a.book.id, b.book.id)
  })
  return keyed.map((k) => k.book)
}

/** Searches [books]: every word in the title, authors, translators or publisher. Nothing typed is all of them. */
export function searcher(books: ReleaseBook[]): (query: string) => ReleaseBook[] {
  let keys: string[] | null = null
  return (query) => {
    const words = searchKey(query).split(/\s+/).filter((w) => w !== '')
    if (words.length === 0) return books
    keys ??= books.map((b) => searchKey([b.title, ...b.authors, ...b.translators, b.publisher ?? ''].join('\n')))
    const all = keys
    return books.filter((_, i) => words.every((w) => all[i].includes(w)))
  }
}

/** The genres with books, in the app's order. */
export function genreCounts(books: ReleaseBook[]): { key: Genre; label: string; count: number }[] {
  const counts = new Map<Genre, number>()
  for (const b of books) counts.set(b.genre, (counts.get(b.genre) ?? 0) + 1)
  return GENRES.flatMap((g) => {
    const count = counts.get(g.key)
    return count === undefined ? [] : [{ key: g.key, label: g.label, count }]
  })
}

/** Title and first author as one key; null without an author: a title alone isn't a book. */
const bookKey = (title: string, author: string): string | null => (author === '' ? null : `${catalogTitleKey(title)}|${author}`)

/** The library's copy of a new book: the same ISBN. (The lists' titles carry no volume numbers, so a title can't say.) */
export function owned(library: Book[]): (b: ReleaseBook) => Book | undefined {
  const byIsbn = new Map<string, Book>()
  for (const book of library) if (book.isbn !== null && !byIsbn.has(book.isbn)) byIsbn.set(book.isbn, book)
  return (b) => byIsbn.get(b.isbn)
}

/**
 * A book of the library with a new book's title (before any subtitle) and first author (a lone surname being the
 * library's one author with it): another edition or volume of it.
 */
export function alike(library: Book[]): (b: ReleaseBook) => Book | undefined {
  const spelling = libraryAuthors(library)
  const byKey = new Map<string, Book>()
  for (const book of library) {
    const key = bookKey(book.title, firstAuthorKey(book.authors))
    if (key !== null && !byKey.has(key)) byKey.set(key, book)
  }
  return (b) => {
    const key = bookKey(b.title, authorKey(spelling(firstAuthor(b.authors.join(', ')))))
    return key === null ? undefined : byKey.get(key)
  }
}

/** Publishers of at least this many of the library's books are favourites. */
const FAVOURITE = 3

/** The new books by the first author of a book you have, or from a favourite publisher; not those you have, in any edition. */
export function forYou(books: ReleaseBook[], library: Book[]): ReleaseBook[] {
  const has = owned(library)
  const like = alike(library)
  const spelling = libraryAuthors(library)
  const authors = new Set(library.map((m) => firstAuthorKey(m.authors)).filter((k) => k !== ''))
  const publishers = new Map<string, number>()
  for (const m of library) {
    const name = cleanPublisher(m.publisher)
    if (name !== null) publishers.set(searchKey(name), (publishers.get(searchKey(name)) ?? 0) + 1)
  }
  return books.filter((b) => {
    const name = publisherName(b)
    const wanted = authors.has(authorKey(spelling((b.authors[0] ?? '').trim()))) || (name !== null && (publishers.get(searchKey(name)) ?? 0) >= FAVOURITE)
    return wanted && has(b) === undefined && like(b) === undefined
  })
}

/** "Where to buy": each shop's own search for an ISBN. */
export function storeLinks(isbn: string): { name: string; url: string }[] {
  const q = encodeURIComponent(isbn.trim())
  return [
    { name: 'Bertrand', url: `https://www.bertrand.pt/pesquisa/${q}` },
    { name: 'Almedina', url: `https://www.almedina.net/catalogsearch/result/?q=${q}` },
    { name: 'Wook', url: `https://www.wook.pt/pesquisa?keyword=${q}` },
    { name: 'Fnac', url: `https://www.fnac.pt/SearchResult/ResultList.aspx?Search=${q}` },
  ]
}
