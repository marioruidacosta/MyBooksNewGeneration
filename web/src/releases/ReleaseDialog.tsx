import { useEffect, useRef, useState } from 'react'
import type { Found, Lookup } from '../add/lookup'
import { AuthorPanel } from '../authors/AuthorPanel'
import { otherBooksBy } from '../authors/otherBooks'
import type { AuthorSource } from '../authors/wikipediaAuthors'
import { Dialog } from '../community/ui'
import { libraryAuthors } from '../text/keys'
import type { Book } from '../sync/model'
import { KEPT_SINCE_CHANGED, ReleaseActions, type AddStatus } from './ReleaseActions'
import { ReleaseCover } from './ReleaseCover'
import { publisherName, storeLinks } from './releases'
import { nationalLibraryCover, openLibraryCover, type ReleaseBook } from './releasesClient'

type Added = { status: AddStatus; undo: () => boolean }

type Props = {
  book: ReleaseBook
  /** The library's copy, when it has one. */
  owned: Book | undefined
  lookup: Lookup
  /** A book of the library with this title and author. */
  alike: Book | undefined
  /** Adds it; what takes it back out (and answers whether it did), or null when nothing was added. */
  onAdd: (status: AddStatus) => (() => boolean) | null
  onOpen: (id: string) => void
  /** The library, for the author's other books in it. */
  library: Book[]
  /** Who the author is (Wikipedia). */
  authors: AuthorSource
  /** With what was added here and can still be undone. */
  onClose: (left: Added | null) => void
}

/** A new book's details, with what another source knows about it: its description, and a cover where the list has none. */
export function ReleaseDialog({ book, owned, alike, lookup, onAdd, onOpen, library, authors, onClose }: Props) {
  const [found, setFound] = useState<Found | null>(null)
  // Its own Undo: the message at the foot of the page is behind the dialog.
  const [added, setAdded] = useState<Added | null>(null)
  const [stays, setStays] = useState(false)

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

  const cover = book.cover !== null ? nationalLibraryCover(book.cover, 480) : (found?.coverUrl?.startsWith('https://') ? found.coverUrl : openLibraryCover(book.isbn))
  const published = [book.place, book.year].filter(Boolean).join(' · ')
  // Android's details panel: label and value, only what is known.
  const details: [string, string][] = [
    ...(publisherName(book) ? [['Publisher', publisherName(book) as string] as [string, string]] : []),
    ...(published ? [['Published', published] as [string, string]] : []),
    ...(book.translators.length > 0 ? [['Translated by', book.translators.join(', ')] as [string, string]] : []),
    ['ISBN', book.isbn],
  ]
  const add = (status: AddStatus) => {
    const undo = onAdd(status)
    setAdded(undo && { status, undo })
    setStays(false)
  }
  const takeOut = () => {
    if (!added) return
    setStays(!added.undo())
    setAdded(null)
  }
  const close = () => onClose(added)

  // Ctrl/Cmd+Z here is what was added here, not the message behind the dialog.
  const undoKey = useRef(takeOut)
  undoKey.current = takeOut
  const undoable = added !== null
  useEffect(() => {
    if (!undoable) return
    const onKey = (e: KeyboardEvent) => {
      if (!(e.ctrlKey || e.metaKey) || e.shiftKey || e.altKey || e.key.toLowerCase() !== 'z') return
      e.preventDefault()
      e.stopPropagation()
      undoKey.current()
    }
    document.addEventListener('keydown', onKey, true)
    return () => document.removeEventListener('keydown', onKey, true)
  }, [undoable])

  return (
    <Dialog title={book.title} onClose={close}>
      <div className="release-details">
        <ReleaseCover book={{ ...book, cover }} className="release__cover--large" />
        <div className="release__text">
          {book.authors.length > 0 && <span>{book.authors.join(', ')}</span>}
          <dl className="release-facts" aria-label="Details">
            {details.map(([label, value]) => (
              <div key={label}>
                <dt>{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </div>
      <AuthorPanel name={libraryAuthors(library)(book.authors[0] ?? '')} source={authors} others={otherBooksBy(book, library)} onOpen={onOpen} />
      {found?.description && <p className="release-description">{found.description}</p>}
      <h3 className="release-shops__title">Add to my books</h3>
      <ReleaseActions owned={owned} alike={alike} onAdd={add} onOpen={onOpen} onUndo={added ? takeOut : undefined} />
      <p className="hint release-stays" role="status">{stays ? KEPT_SINCE_CHANGED : ''}</p>
      {/* The very book needs no shops, unless it is in To buy. */}
      {(!owned || owned.status === 'WISHLIST') && (
        <>
          <h3 className="release-shops__title">Where to buy</h3>
          <ul className="release-shops">
            {storeLinks(book.isbn).map((s) => (
              <li key={s.name}>
                <a href={s.url} target="_blank" rel="noopener noreferrer">{s.name}</a>
              </li>
            ))}
          </ul>
        </>
      )}
      {book.link && (
        <p className="release-shops">
          <a href={book.link} target="_blank" rel="noopener noreferrer">View at the National Library</a>
        </p>
      )}
      <div className="dialog__actions">
        <button type="button" onClick={close}>Close</button>
      </div>
    </Dialog>
  )
}
