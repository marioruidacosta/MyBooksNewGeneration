import { useEffect, useMemo, useRef, useState } from 'react'
import { addAndFill } from '../add/addAndFill'
import type { Found, Lookup } from '../add/lookup'
import { Dialog } from '../community/ui'
import { STATUS_LABELS } from '../library/filters'
import { KEPT_SINCE_CHANGED, type AddStatus } from '../releases/ReleaseActions'
import { ReleaseCover } from '../releases/ReleaseCover'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { normalizeIsbn } from '../text/isbn'
import { findInLibrary } from '../text/keys'
import type { OutsideBook } from './outside'

type Props = {
  store: LibraryStore
  /** The library as it is now. */
  library: Book[]
  book: OutsideBook
  lookup: Lookup
  /** Opens a book of the library. */
  onOpen: (id: string) => void
  onClose: () => void
}

/** What a source left out, filled from another. */
const filled = (a: Found, b: Found | null): Found =>
  b === null
    ? a
    : {
        ...a,
        publisher: a.publisher ?? b.publisher, year: a.year ?? b.year, pages: a.pages ?? b.pages, coverUrl: a.coverUrl ?? b.coverUrl,
        description: a.description ?? b.description, edition: a.edition ?? b.edition, translator: a.translator ?? b.translator,
      }

/** A book found outside the library: what it is, then To read or To buy. */
export function OutsideDialog({ store, library, book, lookup, onOpen, onClose }: Props) {
  const { found } = book
  // One look-up for what is missing, shared by the page and by Add.
  const more = useMemo(() => {
    const missing = found.description === null || found.pages === null || found.coverUrl === null || found.publisher === null
    return found.isbn !== null && missing ? lookup.lookupIsbn(found.isbn).catch(() => null) : Promise.resolve(null)
  }, [found, lookup])
  const [extra, setExtra] = useState<Found | null>(null)
  useEffect(() => {
    let live = true
    void more.then((f) => live && setExtra(f))
    return () => {
      live = false
    }
  }, [more])
  const shown = filled(found, extra)

  const [added, setAdded] = useState<{ id: string; status: AddStatus; undo: () => boolean } | null>(null)
  const [stays, setStays] = useState(false)
  const foot = useRef<HTMLDivElement>(null)
  const pressed = useRef(false)
  // The button pressed goes: the focus stays with the ones in its place.
  useEffect(() => {
    if (!pressed.current) return
    pressed.current = false
    foot.current?.querySelector<HTMLElement>('.outside-book__actions button')?.focus()
  })

  const copy = findInLibrary({ isbn: found.isbn, title: found.title, authors: found.authors.join(', ') }, library)
  const isbnOfCopy = copy?.isbn == null ? null : (normalizeIsbn(copy.isbn) ?? copy.isbn)
  // Two ISBNs that differ are two editions; without both, it is taken for the same book.
  const otherEdition = copy !== undefined && found.isbn !== null && isbnOfCopy !== null && isbnOfCopy !== found.isbn

  const add = (status: AddStatus) => {
    pressed.current = true
    setStays(false)
    setAdded({ status, ...addAndFill(store, found, status, () => more) })
  }
  const takeOut = () => {
    if (!added) return
    pressed.current = true
    setStays(!added.undo())
    setAdded(null)
  }

  const facts: [string, string | number | null | undefined][] = [
    ['Publisher', shown.publisher],
    ['Edition', shown.edition],
    ['Translated by', shown.translator],
    ['Published', shown.year],
    ['Pages', shown.pages],
    ['ISBN', shown.isbn],
  ]
  return (
    <Dialog
      title={found.title}
      onClose={onClose}
      sheet
      head={(heading) => (
        <div className="release-details outside-book">
          <ReleaseCover book={{ title: found.title, authors: found.authors, cover: book.cover ?? shown.coverUrl }} className="outside-book__cover" />
          <div>
            {heading}
            {found.authors.length > 0 && <p>{found.authors.join(', ')}</p>}
            <dl className="release-facts" aria-label="Details">
              {facts.filter(([, value]) => value).map(([label, value]) => (
                <div key={label}>
                  <dt>{label}</dt>
                  <dd>{value}</dd>
                </div>
              ))}
            </dl>
          </div>
        </div>
      )}
    >
      {shown.description && <p className="release-description outside-book__about">{shown.description}</p>}
      <div ref={foot} className="outside-book__foot">
        {copy && (
          <p className="outside-book__known">
            <span role="status">
              {added
                ? `✓ Added to ${STATUS_LABELS[added.status]}`
                : stays
                  ? KEPT_SINCE_CHANGED
                  : otherEdition
                    ? 'You have this book in another edition'
                    : `✓ In your library · ${STATUS_LABELS[copy.status]}`}
            </span>
            {!added && otherEdition && <button type="button" className="club-link" onClick={() => onOpen(copy.id)}>Open</button>}
          </p>
        )}
        <div className="outside-book__actions">
          {copy && !added && !otherEdition ? (
            <button type="button" onClick={() => onOpen(copy.id)}>Open</button>
          ) : added ? (
            <>
              <button type="button" onClick={takeOut}>Undo</button>
              <button type="button" onClick={() => onOpen(added.id)}>Open</button>
            </>
          ) : (
            <>
              <button type="button" className="primary" onClick={() => add('TO_READ')}>Add to To read</button>
              <button type="button" onClick={() => add('WISHLIST')}>Add to To buy</button>
            </>
          )}
        </div>
      </div>
    </Dialog>
  )
}
