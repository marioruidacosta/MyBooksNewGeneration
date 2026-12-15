import { useEffect, useRef } from 'react'
import type { CoverStorage } from '../covers/storage'
import type { LibraryStore } from '../sync/store'
import { AddBookForm } from './AddBookForm'
import { defaultLookup, type Lookup } from './lookup'

type Props = {
  store: LibraryStore
  lookup?: Lookup
  /** An ISBN to look up as the screen opens (from the jump box). */
  initialIsbn?: string
  /** Scanning onto a shelf: the book goes at the end of it, and To buy isn't offered. */
  shelfId?: string
  onBack: () => void
  /** The book was added. */
  onAdded: (id: string) => void
  /** Over another page (a scan, whose list must stay): the whole screen, with Back closing it. */
  over?: boolean
  storage?: CoverStorage
  shrink?: (file: Blob) => Promise<Blob>
}

/**
 * "Enter ISBN manually", wherever it's offered: a screen of its own with the book's details form, as the app's
 * Enter manually. From the Add page it is a page; over a scan it covers the whole screen and Back returns to the scan.
 */
export function ManualAdd({ store, lookup = defaultLookup, initialIsbn, shelfId, onBack, onAdded, over = false, storage, shrink }: Props) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!over) return
    // Over a page, it starts at its top and takes the focus, as a new screen would.
    ref.current?.focus()
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onBack()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [over, onBack])
  const content = (
    <>
      <header className="manual-add__bar">
        <button type="button" className="quiet" onClick={onBack}>
          ← Back
        </button>
        <h1>Enter ISBN manually</h1>
      </header>
      <AddBookForm store={store} lookup={lookup} onOpen={onAdded} initialIsbn={initialIsbn} shelfId={shelfId} storage={storage} shrink={shrink} />
    </>
  )
  return over ? (
    <div ref={ref} className="manual-add manual-add--over" role="dialog" aria-modal="true" aria-label="Enter ISBN manually" tabIndex={-1}>
      {content}
    </div>
  ) : (
    <main className="add-page manual-add">{content}</main>
  )
}
