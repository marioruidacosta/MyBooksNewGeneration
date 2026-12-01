import { setPlace } from '../physical/places'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'

/**
 * Makes [book] a paper book: its ebook record and bookmarks go, here and on every device, and each device then removes
 * its own file (`useEbookPruning`; the app's PaperSweep). A place on a shelf from before shows again.
 */
export function choosePaper(store: LibraryStore, book: Book): void {
  store.edit('books', book.id, { medium: 'PAPER' })
  store.forgetEbook(book.id)
}

/**
 * Makes [book] an ebook, off its shelf. Returns what puts the place and the former choice back, unless the choice was
 * made again since (a file added: going back to Paper would remove it).
 */
export function chooseEbook(store: LibraryStore, book: Book): () => void {
  store.edit('books', book.id, { medium: 'EBOOK' }, { restamp: ['medium'] })
  const at = store.bookTimes(book.id).medium
  if (book.shelfId !== null) setPlace(store, book.id, null, null)
  return () => {
    if (store.bookTimes(book.id).medium !== at) return
    store.edit('books', book.id, { medium: book.medium })
    if (book.shelfId !== null) setPlace(store, book.id, book.shelfId, book.shelfPosition)
  }
}
