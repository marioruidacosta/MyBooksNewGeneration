import { createBook } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { bookToFields } from '../sync/codec'
import { isOverLimit } from '../sync/limits'
import type { LibraryStore } from '../sync/store'
import { fillEmpty } from '../tidy/fillEmpty'
import { owned, publisherName } from './releases'
import type { ReleaseBook } from './releasesClient'

/** [undo] answers whether it took the book back out. */
export type AddedRelease = { id: string; added: boolean; undo: () => boolean }

/**
 * Adds a new book to To read or To buy at once, unless the library has it ([added] false, its id). What the list doesn't
 * say (cover, description, pages…) is then looked up by ISBN and fills only what is empty. [undo] takes it back out,
 * unless it was changed since.
 */
export function addRelease(store: LibraryStore, b: ReleaseBook, status: 'TO_READ' | 'WISHLIST', lookup: Lookup): AddedRelease {
  const have = owned(store.books())(b)
  if (have) return { id: have.id, added: false, undo: () => false }
  const listed: Found = {
    isbn: b.isbn, title: b.title, authors: b.authors, publisher: publisherName(b), year: b.year, pages: null,
    // The published cover (kept as the book's own photo by covers/keepCovers); none: the lookup's, below.
    coverUrl: [b.cover, b.bnCover].find((c) => c?.startsWith('https://')) ?? null, description: null,
  }
  const id = createBook(store, listed, { status })
  // What was written here: anything else in the book is the person's.
  const created = store.book(id)
  let written: Record<string, unknown> = created ? bookToFields(created) : {}
  let undone = false

  void lookup
    .lookupIsbn(b.isbn)
    .then((found) => {
      const book = store.book(id)
      if (!found || !book || undone) return
      const fill = Object.fromEntries(Object.entries(fillEmpty(book, found)).filter(([f, v]) => !isOverLimit(f, v)))
      if (Object.keys(fill).length === 0) return
      store.edit('books', id, fill)
      written = { ...written, ...fill }
    })
    // Not filled: it can be on its page.
    .catch(() => {})

  return {
    id,
    added: true,
    undo: () => {
      const book = store.book(id)
      if (!book || undone) return undone
      const now = bookToFields(book)
      if (Object.keys(now).some((f) => now[f] !== written[f]) || store.quotes(id).length > 0 || store.hasPhoneData(id)) return false
      undone = true
      store.remove('books', id)
      return true
    },
  }
}
