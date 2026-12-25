import { useId, useState, useSyncExternalStore } from 'react'
import { createPortal } from 'react-dom'
import { chooseEbook, choosePaper } from '../book/chooseMedium'
import { isEbook } from '../book/medium'
import { EbookOptions } from '../ebooks/EbookOptions'
import { useEbookHere } from '../ebooks/ebookFiles'
import type { EbookShelf } from '../ebooks/shelf'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { BookcaseDrawing } from './BookcaseDrawing'
import { findShelf, onShelf, ordinal } from './model'
import { ShelfPicker } from './PickBooksDialog'
import { placeAll, setPlace } from './places'
import { useBookcases } from './useBookcases'
import { problemText } from '../ui/problemText'

const NO_SHELF: Promise<EbookShelf | null> = Promise.resolve(null)

const TO_PAPER =
  'Change to Paper? Any ebook file of this book is removed from all your devices, with your place and bookmarks. Quotes stay.'

/**
 * Where to go to find this book: a paper book's shelf, or an ebook's file, and the choice between the two. A To buy book
 * has no place; only an ebook file of it kept on this device shows.
 */
export function WhereItIs({
  store, book, onOpenShelf, onAddBookcase, installed = false, shelf = NO_SHELF, onRead = () => {},
}: {
  store: LibraryStore
  book: Book
  onOpenShelf?: (shelfId: string) => void
  onAddBookcase?: () => void
  /** The app installed on the Home Screen, where ebooks are kept ([shelf]) and read. */
  installed?: boolean
  shelf?: Promise<EbookShelf | null>
  onRead?: () => void
}) {
  const books = useSyncExternalStore(store.subscribe, () => store.paperBooks())
  const { bookcases } = useBookcases(store)
  const toast = useToast()
  const [choosing, setChoosing] = useState(false)
  const [problem, setProblem] = useState('')
  const [here, setHere] = useEbookHere(shelf, book.id, book.medium)
  const titleId = useId()
  const toBuy = book.status === 'WISHLIST'
  if (toBuy && !here) return null
  // Never chosen, a file kept here makes it an ebook too (the choice is written once the library has loaded).
  const ebook = isEbook(book, store.ebookIds()) || (book.medium === null && here !== null)

  const toEbook = () => {
    setProblem('')
    const undo = chooseEbook(store, book)
    if (findShelf(bookcases, book.shelfId)) toast.show('Taken off the shelf', { label: 'Undo', run: undo })
  }
  const toPaper = async () => {
    if (!window.confirm(TO_PAPER)) return
    setProblem('')
    try {
      // The file first: one that can't be removed leaves the book an ebook, its file still in reach.
      await (await shelf)?.remove(book.id)
    } catch (e) {
      setProblem(problemText(e, "Couldn't remove the ebook. Try again."))
      return
    }
    setHere(null)
    choosePaper(store, book)
  }
  const place = ebook ? null : findShelf(bookcases, book.shelfId)
  const index = place && book.shelfPosition !== null ? onShelf(books, place.shelfId).findIndex((b) => b.id === book.id) : -1
  return (
    <section className="where-it-is" aria-labelledby={titleId}>
      <h3 id={titleId}>Where it is</h3>
      {!toBuy && (
        <div className="medium-choice" role="radiogroup" aria-label="Paper or ebook">
          <label>
            <input type="radio" name={`medium-${titleId}`} checked={!ebook} onChange={() => void toPaper()} /> Paper
          </label>
          <label>
            <input type="radio" name={`medium-${titleId}`} checked={ebook} onChange={toEbook} /> Ebook
          </label>
        </div>
      )}
      {problem && <p className="error" role="alert">{problem}</p>}
      {ebook || toBuy ? (
        <EbookOptions store={store} bookId={book.id} installed={installed} shelf={shelf} here={here} onHere={setHere} onRead={onRead} />
      ) : place ? (
        <>
          <button type="button" className="quiet where-it-is__place" onClick={() => onOpenShelf?.(place.shelfId)}>
            {place.location}
          </button>
          {index >= 0 && <p>{ordinal(index + 1)} from the left</p>}
          <BookcaseDrawing bookcase={place.bookcase} books={books} size="card" highlightShelf={place.shelfId} highlightBook={book.id} />
          <div className="where-it-is__actions">
            <button type="button" onClick={() => setChoosing(true)}>Move</button>
            <button
              type="button"
              onClick={() => {
                const { shelfId, shelfPosition } = book
                setPlace(store, book.id, null, null)
                toast.show('Taken off the shelf', { label: 'Undo', run: () => setPlace(store, book.id, shelfId, shelfPosition) })
              }}
            >
              Take off the shelf
            </button>
          </div>
        </>
      ) : bookcases.length === 0 ? (
        <button type="button" onClick={() => onAddBookcase?.()}>Add a bookcase</button>
      ) : (
        <button type="button" onClick={() => setChoosing(true)}>Put on a shelf</button>
      )}
      {/* On the body: the summary panel scrolls and would clip a dialog. */}
      {choosing && createPortal(
        <ShelfPicker
          bookcases={bookcases}
          current={place?.shelfId ?? null}
          onClose={() => setChoosing(false)}
          onPick={(shelfId) => {
            setChoosing(false)
            const undo = placeAll(store, [book.id], shelfId)
            toast.show(`Placed on Shelf ${findShelf(bookcases, shelfId)?.label ?? ''}`, { label: 'Undo', run: undo })
          }}
        />,
        document.body,
      )}
    </section>
  )
}
