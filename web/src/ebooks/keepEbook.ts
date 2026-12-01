import { createBook } from '../add/addBook'
import type { Found } from '../add/lookup'
import { chooseEbook } from '../book/chooseMedium'
import { isEbook } from '../book/medium'
import { statusChange } from '../book/status'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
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
  const first = (await shelf.ids()).length === 0
  let id: string
  let undo: () => void
  // An ebook before its file is here: a file of a paper book would be let go.
  if (existing) {
    const book = store.book(existing.id)
    if (!book) throw new Error('the book is no longer in your library')
    id = book.id
    undo = isEbook(book, store.ebookIds()) ? chosenAgain(store, book) : chooseEbook(store, book)
  } else {
    id = createBook(store, found)
    store.edit('books', id, { medium: 'EBOOK' })
    undo = () => store.remove('books', id)
  }
  try {
    await shelf.put(id, file)
  } catch (e) {
    undo()
    throw e
  }
  if (first) await keepStorage()
  const book = store.book(id)
  if (read && book && (book.status === 'TO_READ' || book.status === 'WISHLIST')) store.edit('books', id, statusChange(book, 'READING', Date.now()))
  return id
}

/** An ebook chosen again, so it counts as newer than another device's Paper; its leftover shelf stays. */
function chosenAgain(store: LibraryStore, book: Book): () => void {
  store.edit('books', book.id, { medium: 'EBOOK' }, { restamp: ['medium'] })
  return () => store.edit('books', book.id, { medium: book.medium })
}
