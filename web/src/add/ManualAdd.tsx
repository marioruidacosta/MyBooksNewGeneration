import { useCallback, useEffect, useRef, useState } from 'react'
import { useRouter } from '@tanstack/react-router'
import type { CoverStorage } from '../covers/storage'
import type { LibraryStore } from '../sync/store'
import { AddBookForm } from './AddBookForm'
import type { Form } from './bookForm'
import { LeaveDialog, LeaveGuard } from './LeaveDialog'
import { defaultLookup, type Lookup } from './lookup'

type Props = {
  store: LibraryStore
  lookup?: Lookup
  /** An ISBN to look up as the screen opens (from the jump box). */
  initialIsbn?: string
  /** What the form starts with (a series' missing book). */
  initial?: Partial<Form>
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
 * "Enter manually", wherever it's offered: a screen of its own with the book's details form, as the app's. From the Add
 * page it is a page; over a scan it covers the whole screen and Back returns to the scan. Leaving it with something
 * typed asks first.
 */
export function ManualAdd({ store, lookup = defaultLookup, initialIsbn, initial, shelfId, onBack, onAdded, over = false, storage, shrink }: Props) {
  const ref = useRef<HTMLDivElement>(null)
  const router = useRouter({ warn: false }) as ReturnType<typeof useRouter> | null
  const changed = useRef(false)
  const onChanged = useCallback((now: boolean) => {
    changed.current = now
  }, [])
  const blocks = useCallback(() => changed.current, [])
  const [asking, setAsking] = useState(false)
  const leave = useCallback(() => {
    // Answered: the guard doesn't ask again.
    changed.current = false
    onBack()
  }, [onBack])
  const back = useCallback(() => {
    if (changed.current) setAsking(true)
    else onBack()
  }, [onBack])
  useEffect(() => {
    if (!over) return
    // Over a page, it starts at its top and takes the focus, as a new screen would.
    ref.current?.focus()
    const onKey = (e: KeyboardEvent) => {
      // A dialog on top (the keypad, the question) takes its own Escape.
      if (e.key === 'Escape' && !document.querySelector('.dialog')) back()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [over, back])
  const content = (
    <>
      <header className="manual-add__bar">
        <button type="button" className="quiet" onClick={back}>
          ← Back
        </button>
        <h1>Enter manually</h1>
      </header>
      <AddBookForm
        store={store}
        lookup={lookup}
        onOpen={(id) => {
          changed.current = false
          onAdded(id)
        }}
        onChanged={onChanged}
        initialIsbn={initialIsbn}
        initial={initial}
        shelfId={shelfId}
        storage={storage}
        shrink={shrink}
      />
      {router && <LeaveGuard blocks={blocks} onLeave={over ? leave : undefined} />}
      {asking && <LeaveDialog onLeave={leave} onStay={() => setAsking(false)} />}
    </>
  )
  return over ? (
    <div ref={ref} className="manual-add manual-add--over" role="dialog" aria-modal="true" aria-label="Enter manually" tabIndex={-1}>
      {content}
    </div>
  ) : (
    <main className="add-page manual-add">{content}</main>
  )
}
