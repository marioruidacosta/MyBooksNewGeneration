import type { ReleaseBook } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import { authorKey, catalogTitleKey, firstAuthorKey, libraryAuthors, searchKey } from '../text/keys'

const byText = (a: string, b: string) => (a < b ? -1 : a > b ? 1 : 0)

/**
 * The library's other books by a new book's first author (as Android's author panel lists them): read first, then
 * A–Z, leaving out the book itself (same ISBN, or the same title before any subtitle).
 */
export function otherBooksBy(book: ReleaseBook, library: Book[]): Book[] {
  const name = book.authors[0]?.trim() ?? ''
  if (name === '') return []
  const key = authorKey(libraryAuthors(library)(name))
  const title = catalogTitleKey(book.title)
  return library
    .filter((b) => b.isbn !== book.isbn && catalogTitleKey(b.title) !== title && firstAuthorKey(b.authors) === key)
    .sort((a, b) => Number(a.status !== 'READ') - Number(b.status !== 'READ') || byText(searchKey(a.title), searchKey(b.title)))
}
