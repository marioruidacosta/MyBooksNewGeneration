import { createBook } from '../add/addBook'
import type { Found } from '../add/lookup'
import { chooseEbook } from '../book/chooseMedium'
import { isEbook } from '../book/medium'
import { statusChange } from '../book/status'
import { blobBytes } from '../io/blobBytes'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { ReaderError } from '../ui/problemText'
import { keepStorage, type EbookShelf } from './shelf'

/** Whether adding a file would change a book: a paper one by choice, or on a shelf and not an ebook (the app's rule). */
export const isPaperForSure = (book: Book, ebookIds: ReadonlySet<string>): boolean =>
  !isEbook(book, ebookIds) && (book.medium === 'PAPER' || book.shelfId !== null)

/**
 * Keeps [file] as the ebook of [existing], or of a new To read book from [found]; with [read], a To read or To buy one
 * moves to Reading. Gives the book's id. When the file can't be kept nothing has changed, and what went wrong is thrown.
 */
export async function keepEbook(
  store: LibraryStore, shelf: EbookShelf, file: File, found: Found, existing: Book | undefined, read: boolean,
): Promise<string> {
  // The slow part, and the one iOS may end the app in: before anything changes.
  const bytes = await blobBytes(file)
  const first = (await shelf.ids()).length === 0
  const id = existing ? await keepFor(store, shelf, file, bytes, existing, read) : await keepNew(store, shelf, file, bytes, found, read)
  if (first) await keepStorage()
  return id
}

/** A new book, created in one step once its file is kept (until then the file is nobody's, and the pruning's to take). */
async function keepNew(store: LibraryStore, shelf: EbookShelf, file: File, bytes: Uint8Array, found: Found, read: boolean): Promise<string> {
  const id = crypto.randomUUID()
  await shelf.keep(id, file, bytes)
  // At once, with nothing in between: no pruning can see the file without its book.
  return createBook(store, found, { id, medium: 'EBOOK', ...(read ? { status: 'READING', dateStarted: Date.now() } : {}) })
}

async function keepFor(store: LibraryStore, shelf: EbookShelf, file: File, bytes: Uint8Array, existing: Book, read: boolean): Promise<string> {
  const book = store.book(existing.id)
  if (!book) throw new ReaderError('The book is no longer in your library.')
  const id = book.id
  // An ebook before its file is here: a file of a paper book would be let go.
  const undo = isEbook(book, store.ebookIds()) ? chosenAgain(store, book) : chooseEbook(store, book)
  try {
    await shelf.keep(id, file, bytes)
  } catch (e) {
    undo()
    throw e
  }
  // Deleted or made a paper book on another device meanwhile: such a book keeps no file.
  const now = store.book(id)
  if (!now || now.medium === 'PAPER') {
    await shelf.remove(id)
    throw new ReaderError(now ? 'This is a paper book now, so its ebook was not kept.' : 'The book is no longer in your library.')
  }
  if (read && (now.status === 'TO_READ' || now.status === 'WISHLIST')) store.edit('books', id, statusChange(now, 'READING', Date.now()))
  return id
}

/** An ebook chosen again, so it counts as newer than another device's Paper; its leftover shelf stays. */
function chosenAgain(store: LibraryStore, book: Book): () => void {
  store.edit('books', book.id, { medium: 'EBOOK' }, { restamp: ['medium'] })
  const at = store.bookTimes(book.id).medium
  return () => {
    // Chosen again since: that stays.
    if (store.bookTimes(book.id).medium === at) store.edit('books', book.id, { medium: book.medium })
  }
}
