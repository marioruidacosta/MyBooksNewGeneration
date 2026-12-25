import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import type { ToastApi } from '../ui/toastContext'

/** Deletes [books] at once, with [message] and an Undo that brings them back with the quotes this delete took. */
export function deleteBooks(store: LibraryStore, books: Book[], toast: ToastApi, message: string): void {
  // What undo needs, taken before the books go: every field of each book (the book itself) and its quotes.
  const gone = books.map((b) => ({
    book: b,
    times: store.bookTimes(b.id),
    quotes: store.quotes(b.id).map((q) => ({ quote: q, times: store.quoteTimes(q.id) })),
  }))
  for (const b of books) store.remove('books', b.id)
  toast.show(message, {
    label: 'Undo',
    // Only `deleted: false` is written, for the books and for the quotes this delete took: a field changed on the
    // phone meanwhile keeps its newer value. It is a normal stamped edit, so it syncs.
    run: () => {
      for (const { book, times, quotes } of gone) {
        store.restoreBook(book, times)
        for (const q of quotes) store.restoreQuote(q.quote, q.times)
      }
    },
  }, { focus: true })
}
