import { normalizeIsbn, NotFoundWithErrors, type Lookup } from '../add/lookup'
import { addBook } from '../add/addBook'
import { statusChange } from '../book/status'
import { placeAtEnd, setPlace } from '../physical/places'
import type { Book, Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'

/** What became of one ISBN, as in the app's batch scan (`ScanResult`). */
export type ScanResultKind = 'looking' | 'added' | 'have' | 'notFound' | 'failed' | 'undone' | 'placed' | 'onShelf' | 'printed'

export type ScanItem = {
  isbn: string
  result: ScanResultKind
  bookId?: string
  /** Where a book moved onto this shelf was, for Undo. */
  before?: { shelfId: string | null; position: number | null; status: Status }
}

/**
 * Scanning books in a row, on the website, with the outcomes of the app's `BatchScanViewModel` one for one: a book
 * found is added to the chosen status (or, scanning onto a shelf, placed at its end in scan order); one already in the
 * library isn't added again (onto a shelf it moves there, a To buy one becoming To read; Undo puts it back); a printed
 * ISBN not in the library waits for [confirm]. Newest first.
 */
export class ScanSession {
  private list: ScanItem[] = []
  private listeners = new Set<() => void>()
  private chain: Promise<void> = Promise.resolve()
  private status: Status = 'TO_READ'

  constructor(
    private readonly store: LibraryStore,
    private readonly lookup: Lookup,
    private readonly opts: { shelfId?: string } = {},
  ) {}

  get ontoShelf(): boolean {
    return this.opts.shelfId !== undefined
  }

  items(): ScanItem[] {
    return this.list
  }

  currentStatus(): Status {
    return this.status
  }

  setStatus(status: Status): void {
    this.status = status
    this.notify()
  }

  subscribe(fn: () => void): () => void {
    this.listeners.add(fn)
    return () => this.listeners.delete(fn)
  }

  /** A scanned ISBN (13 digits); one already listed this time is not looked up again (false). */
  async scanned(isbn: string): Promise<boolean> {
    if (this.has(isbn)) return false
    this.push(isbn)
    await this.resolve(isbn, this.status)
    return true
  }

  /** A printed ISBN: one in the library is handled at once; any other waits for [confirm] (a misread adds nothing). */
  async printed(isbn: string): Promise<boolean> {
    if (this.has(isbn)) return false
    this.push(isbn)
    if (this.owned(isbn)) await this.resolve(isbn, this.status)
    else this.set(isbn, { result: 'printed' })
    return true
  }

  async confirm(isbn: string): Promise<void> {
    if (this.item(isbn)?.result !== 'printed') return
    this.set(isbn, { result: 'looking' })
    await this.resolve(isbn, this.status)
  }

  async retry(isbn: string): Promise<void> {
    if (this.item(isbn)?.result !== 'failed') return
    this.set(isbn, { result: 'looking' })
    await this.resolve(isbn, this.status)
  }

  /** Takes an added book back out, or puts a moved one back where it was (place and status). */
  undo(isbn: string): void {
    const item = this.item(isbn)
    if (!item?.bookId) return
    if (item.result === 'added') {
      this.store.remove('books', item.bookId)
    } else if (item.result === 'placed' && item.before) {
      const book = this.store.book(item.bookId)
      if (book && book.status !== item.before.status) this.store.edit('books', book.id, statusChange(book, item.before.status, Date.now()))
      setPlace(this.store, item.bookId, item.before.shelfId, item.before.position)
    } else {
      return
    }
    this.set(isbn, { result: 'undone' })
  }

  private item(isbn: string) {
    return this.list.find((i) => i.isbn === isbn)
  }

  private has(isbn: string): boolean {
    return this.item(isbn) !== undefined
  }

  private owned(isbn: string): Book | undefined {
    return this.store.books().find((b) => b.isbn !== null && normalizeIsbn(b.isbn) === isbn)
  }

  private push(isbn: string) {
    this.list = [{ isbn, result: 'looking' }, ...this.list]
    this.notify()
  }

  private set(isbn: string, change: Partial<ScanItem>) {
    this.list = this.list.map((i) => (i.isbn === isbn ? { ...i, ...change } : i))
    this.notify()
  }

  private notify() {
    for (const fn of this.listeners) fn()
  }

  /** Onto a shelf the books are placed one at a time, in scan order: a slow lookup mustn't swap two books. */
  private resolve(isbn: string, status: Status): Promise<void> {
    const shelf = this.opts.shelfId
    if (shelf === undefined) return this.add(isbn, status)
    const next = this.chain.then(() => this.add(isbn, 'TO_READ', shelf))
    this.chain = next.catch(() => {})
    return next
  }

  private async add(isbn: string, status: Status, shelf?: string): Promise<void> {
    const mine = this.owned(isbn)
    if (mine) {
      this.set(isbn, shelf === undefined ? { result: 'have', bookId: mine.id } : this.moveOnto(mine, shelf))
      return
    }
    let found
    try {
      found = await this.lookup.lookupIsbn(isbn)
    } catch (e) {
      this.set(isbn, { result: e instanceof NotFoundWithErrors ? 'notFound' : 'failed' })
      return
    }
    if (!found) {
      this.set(isbn, { result: 'notFound' })
      return
    }
    const r = addBook(this.store, { ...found, isbn }, Date.now(), status)
    if (!r.added) {
      const book = this.store.book(r.id)
      this.set(isbn, shelf === undefined || !book ? { result: 'have', bookId: r.id } : this.moveOnto(book, shelf))
      return
    }
    if (shelf !== undefined) placeAtEnd(this.store, r.id, shelf)
    this.set(isbn, { result: 'added', bookId: r.id })
  }

  /** A book of the library onto this shelf: it stays if it's there; otherwise it moves to the end (To buy → To read). */
  private moveOnto(book: Book, shelf: string): Partial<ScanItem> {
    if (book.shelfId === shelf && book.status !== 'WISHLIST') return { result: 'onShelf', bookId: book.id }
    const before = { shelfId: book.shelfId, position: book.shelfPosition, status: book.status }
    if (book.status === 'WISHLIST') this.store.edit('books', book.id, statusChange(book, 'TO_READ', Date.now()))
    placeAtEnd(this.store, book.id, shelf)
    return { result: 'placed', bookId: book.id, before }
  }
}
