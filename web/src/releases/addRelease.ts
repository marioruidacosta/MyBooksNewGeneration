import { addAndFill } from '../add/addAndFill'
import type { Found, Lookup } from '../add/lookup'
import type { LibraryStore } from '../sync/store'
import { owned, publisherName } from './releases'
import type { ReleaseBook } from './releasesClient'

/** [undo] answers whether it took the book back out. */
export type AddedRelease = { id: string; added: boolean; undo: () => boolean }

/** A new book as the list describes it. */
export const listedBook = (b: ReleaseBook): Found => ({
  isbn: b.isbn, title: b.title, authors: b.authors, publisher: publisherName(b), year: b.year, pages: null,
  // The published cover (kept as the book's own photo by covers/keepCovers); none: the lookup's, once added.
  coverUrl: [b.cover, b.bnCover].find((c) => c?.startsWith('https://')) ?? null, description: null,
})

/**
 * Adds a new book to To read or To buy at once, unless the library has it ([added] false, its id). What the list doesn't
 * say (cover, description, pages…) is then looked up by ISBN and fills only what is empty.
 */
export function addRelease(store: LibraryStore, b: ReleaseBook, status: 'TO_READ' | 'WISHLIST', lookup: Lookup): AddedRelease {
  const have = owned(store.books())(b)
  if (have) return { id: have.id, added: false, undo: () => false }
  return { added: true, ...addAndFill(store, listedBook(b), status, () => lookup.lookupIsbn(b.isbn)) }
}
