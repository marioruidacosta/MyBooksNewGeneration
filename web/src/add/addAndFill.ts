import { bookToFields } from '../sync/codec'
import { isOverLimit } from '../sync/limits'
import type { LibraryStore } from '../sync/store'
import { fillEmpty } from '../tidy/fillEmpty'
import { createBook } from './addBook'
import type { Found } from './lookup'

/** [undo] answers whether it took the book back out. */
export type AddedBook = { id: string; undo: () => boolean }

/**
 * Adds [listed] to To read or To buy at once; what [more] then finds (cover, description, pages…) fills only what is
 * empty. [undo] takes it back out, unless it was changed since.
 */
export function addAndFill(store: LibraryStore, listed: Found, status: 'TO_READ' | 'WISHLIST', more: () => Promise<Found | null>): AddedBook {
  const id = createBook(store, listed, { status })
  // What was written here: anything else in the book is the person's.
  const created = store.book(id)
  let written: Record<string, unknown> = created ? bookToFields(created) : {}
  let undone = false

  void more()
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
