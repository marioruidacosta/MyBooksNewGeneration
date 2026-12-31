import { useSyncExternalStore } from 'react'
import { shelfFor, type EbookShelf } from '../ebooks/shelf'
import { useOpenSearch } from '../jump/searchContext'
import { isInstalled } from '../pwa/installed'
import type { LibraryStore } from '../sync/store'
import { AddEbook } from './AddEbook'
import { defaultLookup, type Lookup } from './lookup'
import { PasteIsbns } from './PasteIsbns'

type Props = {
  store: LibraryStore
  lookup?: Lookup
  onOpen: (id: string) => void
  /** Opens Enter manually, a screen of its own. */
  onManual: () => void
  /** Opens the camera scanner; left out, there is no Scan button. */
  onScan?: () => void
  /** The app installed on the Home Screen (ebooks are added there); left out, this browser is asked. */
  installed?: boolean
  /** The ebooks kept on this device; left out, the signed-in account's. */
  shelf?: Promise<EbookShelf | null>
  /** Opens a book's ebook in the reader. */
  onRead?: (id: string) => void
}

const NO_SHELF: Promise<EbookShelf | null> = Promise.resolve(null)

/** Add books: scan with the camera, search by title or author, Enter manually (a screen of its own), an ebook file, a list of pasted ISBNs. */
export function AddPage({ store, lookup = defaultLookup, onOpen, onManual, onScan, installed = isInstalled(), shelf, onRead = () => {} }: Props) {
  const openSearch = useOpenSearch()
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
        <section className="add-way" aria-label="Search by title or author">
          <button type="button" onClick={() => openSearch()}>
            Search by title or author
          </button>
          <p className="hint">For a book you don't have in your hand.</p>
        </section>
        <section className="add-way" aria-label="Enter manually">
          <button type="button" onClick={onManual}>
            Enter manually
          </button>
          <p className="hint">Type the ISBN, or the book's details yourself.</p>
        </section>
        <AddEbook store={store} installed={installed} shelf={installed ? shelf ?? shelfFor(store.owner) : NO_SHELF} onOpen={onOpen} onRead={onRead} />
      </div>
      <PasteIsbns store={store} lookup={lookup} books={books} />
    </main>
  )
}
