import { useEffect, useRef, useState, useSyncExternalStore, type PointerEvent } from 'react'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { findShelf, onShelf } from './model'
import { PickBooksDialog } from './PickBooksDialog'
import { moveOnShelf, placeAll, setPlace } from './places'
import { useBookcases } from './useBookcases'
import { shelfItems, type ShelfDivider } from './shelfGroups'
import { CoverFlow, CurvedShelf } from './ShelfViews'

type ShelfView = 'list' | 'flow' | 'curve'
const VIEWS: { id: ShelfView; label: string }[] = [
  { id: 'list', label: 'List' },
  { id: 'flow', label: 'Cover Flow' },
  { id: 'curve', label: 'Curved shelf' },
]
const DIVIDERS: { id: ShelfDivider; label: string }[] = [
  { id: 'none', label: 'Shelf order' },
  { id: 'letter', label: 'Author' },
  { id: 'year', label: 'Year read' },
  { id: 'month', label: 'Month added' },
]
const VIEW_KEY = 'mybooks.shelfView'
const DIVIDER_KEY = 'mybooks.shelfDividers'

/** A choice kept on this device for every shelf; the first of [choices] when none is kept (or storage is off). */
function useKept<T extends string>(key: string, choices: { id: T }[]): [T, (v: T) => void] {
  const [value, setValue] = useState<T>(() => {
    try {
      const kept = window.localStorage.getItem(key)
      return choices.find((c) => c.id === kept)?.id ?? choices[0].id
    } catch {
      return choices[0].id
    }
  })
  const choose = (v: T) => {
    setValue(v)
    try {
      window.localStorage.setItem(key, v)
    } catch {
      // Kept for this visit only.
    }
  }
  return [value, choose]
}

/** A row of buttons, one pressed. */
function Choice<T extends string>({ label, choices, value, onChoose }: { label: string; choices: { id: T; label: string }[]; value: T; onChoose: (v: T) => void }) {
  return (
    <div className="view-switch" role="group" aria-label={label}>
      {choices.map((c) => (
        <button key={c.id} type="button" aria-pressed={value === c.id} onClick={() => onChoose(c.id)}>{c.label}</button>
      ))}
    </div>
  )
}

/** One row of the shelf; its handle drags with a finger or a mouse (pointer events work on iPhone, HTML5 drag doesn't). */
function ShelfRow({
  book, index, count, onOpen, onTakeOff, onMove,
}: {
  book: Book
  index: number
  count: number
  onOpen: () => void
  onTakeOff: () => void
  onMove: (toIndex: number) => void
}) {
  const row = useRef<HTMLLIElement>(null)
  const drag = useRef<{ startY: number; height: number } | null>(null)
  const [offset, setOffset] = useState(0)
  const start = (e: PointerEvent<HTMLSpanElement>) => {
    e.currentTarget.setPointerCapture?.(e.pointerId)
    drag.current = { startY: e.clientY, height: row.current?.offsetHeight || 1 }
  }
  const move = (e: PointerEvent<HTMLSpanElement>) => {
    if (drag.current) setOffset(e.clientY - drag.current.startY)
  }
  const end = (e: PointerEvent<HTMLSpanElement>) => {
    if (!drag.current) return
    const steps = Math.round((e.clientY - drag.current.startY) / drag.current.height)
    drag.current = null
    setOffset(0)
    const target = Math.min(count - 1, Math.max(0, index + steps))
    if (target !== index) onMove(target)
  }
  const cancel = () => {
    drag.current = null
    setOffset(0)
  }
  return (
    <li ref={row} className={`place-row ${offset !== 0 ? 'place-row--dragging' : ''}`.trim()} style={offset !== 0 ? { transform: `translateY(${String(offset)}px)` } : undefined}>
      <span className="place-row__handle" aria-hidden="true" onPointerDown={start} onPointerMove={move} onPointerUp={end} onPointerCancel={cancel}>≡</span>
      <button type="button" className="quiet place-row__book" onClick={onOpen}>
        <strong>{book.title}</strong>
        <small>{[book.authors, book.lentTo !== null ? `Lent to ${book.lentTo}` : null].filter(Boolean).join(' · ')}</small>
      </button>
      <button type="button" className="quiet" aria-label={`Move ${book.title} up`} disabled={index === 0} onClick={() => onMove(index - 1)}>↑</button>
      <button type="button" className="quiet" aria-label={`Move ${book.title} down`} disabled={index === count - 1} onClick={() => onMove(index + 1)}>↓</button>
      <button type="button" className="quiet" aria-label={`Take ${book.title} off this shelf`} onClick={onTakeOff}>×</button>
    </li>
  )
}

/** A shelf's books, left to right as a list: open one, take it off, change the order, or add more. */
export function ShelfPage({
  store, shelfId, onBack, onOpenBook, onScan,
}: {
  store: LibraryStore
  shelfId: string
  onBack: () => void
  onOpenBook: (id: string) => void
  /** Scans books onto this shelf with the camera; left out, there is no Scan button. */
  onScan?: () => void
}) {
  const books = useSyncExternalStore(store.subscribe, () => store.paperBooks())
  const { bookcases } = useBookcases(store)
  const toast = useToast()
  const [picking, setPicking] = useState(false)
  const [view, setView] = useKept(VIEW_KEY, VIEWS)
  const [dividers, setDividers] = useKept(DIVIDER_KEY, DIVIDERS)
  const place = findShelf(bookcases, shelfId)
  const gone = place === null
  useEffect(() => {
    if (gone) onBack()
  }, [gone, onBack])
  if (!place) return null
  const shelf = onShelf(books, shelfId)
  return (
    <main className="physical-page">
      <button type="button" className="quiet physical-back" onClick={onBack}>Back</button>
      <h1>Shelf {place.label}</h1>
      <p className="physical-lead">{place.bookcase.room} › {place.bookcase.name}</p>
      <div className="physical-actions">
        <button type="button" className="primary physical-add" onClick={() => setPicking(true)}>Pick from library</button>
        {onScan && <button type="button" onClick={onScan}>Scan books</button>}
      </div>
      {shelf.length === 0 && <p className="empty">No books on this shelf yet.</p>}
      {shelf.length > 0 && (
        <div className="shelf-views">
          <Choice label="View" choices={VIEWS} value={view} onChoose={setView} />
          {view !== 'list' && <Choice label="Group by" choices={DIVIDERS} value={dividers} onChoose={setDividers} />}
        </div>
      )}
      {view === 'flow' && shelf.length > 0 && (
        <CoverFlow key={dividers} books={shelfItems(shelf, dividers).flatMap((i) => (i.kind === 'book' ? [i.book] : []))} place={shelfId} onOpen={onOpenBook} />
      )}
      {view === 'curve' && shelf.length > 0 && <CurvedShelf key={dividers} items={shelfItems(shelf, dividers)} place={shelfId} onOpen={onOpenBook} />}
      {view === 'list' && <ol className="place-list">
        {shelf.map((b, i) => (
          <ShelfRow
            key={b.id}
            book={b}
            index={i}
            count={shelf.length}
            onOpen={() => onOpenBook(b.id)}
            onMove={(to) => moveOnShelf(store, b.id, shelfId, to)}
            onTakeOff={() => {
              const { shelfId: was, shelfPosition } = b
              setPlace(store, b.id, null, null)
              toast.show('Taken off the shelf', { label: 'Undo', run: () => setPlace(store, b.id, was, shelfPosition) })
            }}
          />
        ))}
      </ol>}
      {picking && (
        <PickBooksDialog
          store={store}
          bookcases={bookcases}
          shelfId={shelfId}
          onClose={() => setPicking(false)}
          onPick={(ids) => {
            setPicking(false)
            const undo = placeAll(store, ids, shelfId)
            toast.show(`${ids.length === 1 ? 'Placed' : `${String(ids.length)} books placed`} on Shelf ${place.label}`, { label: 'Undo', run: undo })
          }}
        />
      )}
    </main>
  )
}
