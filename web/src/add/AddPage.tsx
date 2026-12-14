import { useSyncExternalStore } from 'react'
import type { CoverStorage } from '../covers/storage'
import { shelfFor, type EbookShelf } from '../ebooks/shelf'
import { isInstalled } from '../pwa/installed'
import type { LibraryStore } from '../sync/store'
import { AddBookForm } from './AddBookForm'
import { AddEbook } from './AddEbook'
import { defaultLookup, type Lookup } from './lookup'
import { PasteIsbns } from './PasteIsbns'

type Props = {
  store: LibraryStore
  lookup?: Lookup
  onOpen: (id: string) => void
  /** An ISBN to look up as the page opens (from the jump box). */
  initialIsbn?: string
  /** Opens the camera scanner; left out, there is no Scan button. */
  onScan?: () => void
  /** The app installed on the Home Screen (ebooks are added there); left out, this browser is asked. */
  installed?: boolean
  /** The ebooks kept on this device; left out, the signed-in account's. */
  shelf?: Promise<EbookShelf | null>
  /** Opens a book's ebook in the reader. */
  onRead?: (id: string) => void
  /** Where cover photos go, and how a picture is made a cover; the real ones unless a test brings its own. */
  storage?: CoverStorage
  shrink?: (file: Blob) => Promise<Blob>
}

const NO_SHELF: Promise<EbookShelf | null> = Promise.resolve(null)

/** Add books: scan with the camera, an ebook file, a book's details (as the app's Add book), a list of pasted ISBNs. */
export function AddPage({ store, lookup = defaultLookup, onOpen, initialIsbn, onScan, installed = isInstalled(), shelf, onRead = () => {}, storage, shrink }: Props) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  return (
    <main className="add-page">
      <h1>Add a book</h1>
      <div className="add-ways">
        {onScan && (
          <section className="add-way" aria-label="Scan with the camera">
            <button type="button" className="primary" onClick={onScan}>
              Scan with the camera
            </button>
            <p className="hint">One book or a whole pile: barcodes, printed ISBNs or covers.</p>
          </section>
        )}
        <AddEbook store={store} installed={installed} shelf={installed ? shelf ?? shelfFor(store.owner) : NO_SHELF} onOpen={onOpen} onRead={onRead} />
      </div>
      <AddBookForm store={store} lookup={lookup} onOpen={onOpen} initialIsbn={initialIsbn} storage={storage} shrink={shrink} />
      <PasteIsbns store={store} lookup={lookup} books={books} />
    </main>
  )
}
