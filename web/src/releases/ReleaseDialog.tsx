import { useEffect, useState } from 'react'
import type { Found, Lookup } from '../add/lookup'
import { Dialog } from '../community/ui'
import type { Book } from '../sync/model'
import { ReleaseActions, type AddStatus } from './ReleaseActions'
import { ReleaseCover } from './ReleaseCover'
import { storeLinks } from './releases'
import type { ReleaseBook } from './releasesClient'

type Props = {
  book: ReleaseBook
  /** The library's copy, when it has one. */
  owned: Book | undefined
  lookup: Lookup
  /** Adds it; what takes it back out, or null when nothing was added. */
  onAdd: (status: AddStatus) => (() => void) | null
  onOpen: (id: string) => void
  onClose: () => void
}

/** A new book's details, with what another source knows about it: its description, and a cover where the list has none. */
export function ReleaseDialog({ book, owned, lookup, onAdd, onOpen, onClose }: Props) {
  const [found, setFound] = useState<Found | null>(null)
  // Its own Undo: the message at the foot of the page is behind the dialog.
  const [undo, setUndo] = useState<{ run: () => void } | null>(null)

  useEffect(() => {
    let live = true
    lookup.lookupIsbn(book.isbn).then(
      (f) => {
        if (live) setFound(f)
      },
      () => {},
    )
    return () => {
      live = false
    }
  }, [lookup, book.isbn])

  const cover = book.cover ?? (found?.coverUrl?.startsWith('https://') ? found.coverUrl : null)
  const published = [book.place, book.year].filter(Boolean).join(' · ')
  const add = (status: AddStatus) => {
    const run = onAdd(status)
    setUndo(run && { run })
  }
  const takeOut = () => {
    undo?.run()
    setUndo(null)
  }

  return (
    <Dialog title={book.title} onClose={onClose}>
      <div className="release-details">
        <ReleaseCover book={{ ...book, cover }} className="release__cover--large" />
        <div className="release__text">
          {book.authors.length > 0 && <span>{book.authors.join(', ')}</span>}
          {book.publisher && <span>{book.publisher}</span>}
          {published && <span>{published}</span>}
          {book.translators.length > 0 && <span>{`Translated by ${book.translators.join(', ')}`}</span>}
          <span className="hint">{`ISBN ${book.isbn}`}</span>
        </div>
      </div>
      <ReleaseActions owned={owned} onAdd={add} onOpen={onOpen} onUndo={undo ? takeOut : undefined} />
      {found?.description && <p className="release-description">{found.description}</p>}
      <h3 className="release-shops__title">Where to buy</h3>
      <ul className="release-shops">
        {storeLinks(book.isbn).map((s) => (
          <li key={s.name}>
            <a href={s.url} target="_blank" rel="noopener noreferrer">{s.name}</a>
          </li>
        ))}
      </ul>
      {book.link && (
        <p className="release-shops">
          <a href={book.link} target="_blank" rel="noopener noreferrer">View at the National Library</a>
        </p>
      )}
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Close</button>
      </div>
    </Dialog>
  )
}
