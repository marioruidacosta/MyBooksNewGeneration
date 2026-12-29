import { useEffect, useMemo, useRef, useState, useSyncExternalStore, type ReactNode } from 'react'
import { authorsText } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { coverLink } from '../community/coverLink'
import type { FeedBook } from '../community/model'
import { suggestedBook } from '../community/suggestedBook'
import { CommunityCover } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import { matchesQuery, STATUS_LABELS } from '../library/filters'
import { inOrder, type BookOrder } from '../library/order'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'

/** How many of my books show at first, and how many each "Show more" adds. */
const PAGE_SIZE = 30
const ORDERS: { id: BookOrder; label: string }[] = [
  { id: 'title', label: 'Title' },
  { id: 'author', label: 'Author' },
  { id: 'publisher', label: 'Publisher' },
]

/** "Read · Vintage · 2012": what tells two copies of a book apart. */
const copyDetails = (book: Book) => [STATUS_LABELS[book.status], book.publisher, book.publishedYear].filter(Boolean).join(' · ')

function BookRow({ book, cover, details, disabled, onPick }: { book: FeedBook; cover: ReactNode; details?: string | null; disabled: boolean; onPick: () => void }) {
  return (
    <li>
      <button type="button" className="club-pick" disabled={disabled} onClick={onPick}>
        {cover}
        <span className="club-pick__text">
          <span className="club-pick__title">{book.title}</span>
          <span className="club-pick__detail">{book.authors}</span>
          {details && <span className="club-pick__detail">{details}</span>}
        </span>
      </button>
    </li>
  )
}

/**
 * Chooses a book: my own, in the order I like and with my library's covers, as I type and, with a [lookup], any other when I ask for it. [onPick] gets it as the community
 * sees it (no private cover photo), with my book's id when it is mine. With [details], my books also say their status,
 * publisher and year. [only] narrows my books, and [none] says there are none of those.
 */
export function BookPicker({
  store, lookup = null, details = false, disabled = false, only, none = 'Your library is empty.', onPick,
}: {
  store: LibraryStore
  lookup?: Lookup | null
  details?: boolean
  disabled?: boolean
  only?: (book: Book) => boolean
  none?: string
  onPick: (book: FeedBook, id: string | null) => void
}) {
  const all = useSyncExternalStore(store.subscribe, () => store.books())
  const books = only ? all.filter(only) : all
  const [query, setQuery] = useState('')
  const [found, setFound] = useState<{ query: string; books: Found[] } | null>(null)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const text = query.trim()
  const [order, setOrder] = useState<BookOrder>('title')
  const [limit, setLimit] = useState(PAGE_SIZE)
  const list = useRef<HTMLUListElement>(null)
  const sorted = useMemo(() => inOrder(books, order, (b) => ({ title: b.title, authors: [b.authors], publisher: b.publisher })), [books, order])
  const mine = useMemo(() => sorted.filter((b) => matchesQuery(b, query)), [sorted, query])

  /** Another list: from its top, 30 books again. */
  const startOver = () => {
    setLimit(PAGE_SIZE)
    if (list.current) list.current.scrollTop = 0
  }
  // The last Show more goes with its press: the focus moves on to the books it brought.
  const from = useRef<number | null>(null)
  useEffect(() => {
    if (from.current === null) return
    if (document.activeElement === document.body) list.current?.querySelectorAll<HTMLElement>('.club-pick')[from.current]?.focus()
    from.current = null
  }, [limit])

  const search = async () => {
    if (lookup === null || searching) return
    setSearching(true)
    setError(null)
    try {
      setFound({ query: text, books: await lookup.searchTitle(text) })
    } catch {
      setError("The book databases couldn't be reached. Try again.")
    }
    setSearching(false)
  }
  const other = (b: Found): FeedBook => ({
    shareId: '', isbn: b.isbn, title: b.title.slice(0, 300), authors: authorsText(b, books).slice(0, 300), coverUrl: b.coverUrl,
    blurb: b.description, pages: b.pages, currentPage: null,
  })

  return (
    <>
      <label className="dialog__field">
        Title, author or ISBN
        <input type="search" value={query} onChange={(e) => {
          setQuery(e.target.value)
          startOver()
        }} />
      </label>
      {books.length > 0 && (
        <div className="club-steps club-order" role="group" aria-label="Order by">
          <span aria-hidden="true">Order by</span>
          {ORDERS.map((o) => (
            <button key={o.id} type="button" className="chip" aria-pressed={o.id === order} onClick={() => {
              setOrder(o.id)
              startOver()
            }}>{o.label}</button>
          ))}
        </div>
      )}
      {mine.length === 0 && <p className="field-hint">{books.length === 0 ? none : only ? 'No book matches.' : 'Nothing in your library.'}</p>}
      {mine.length > 0 && (
        <ul className="club-picks" aria-label="Your books" ref={list}>
          {mine.slice(0, limit).map((b) => {
            const book = suggestedBook(b)
            return <BookRow key={b.id} book={book} cover={<CoverImage book={b} className="community-cover" />} details={details ? copyDetails(b) : order === 'publisher' ? b.publisher : null} disabled={disabled} onPick={() => onPick(book, b.id)} />
          })}
        </ul>
      )}
      {mine.length > limit && (
        <button type="button" className="club-more" onClick={() => {
          from.current = limit
          setLimit((n) => n + PAGE_SIZE)
        }}>Show more</button>
      )}
      {lookup && text.length > 1 && found?.query !== text && (
        <button type="button" disabled={searching} onClick={() => void search()}>{searching ? 'Searching…' : 'Search for other books'}</button>
      )}
      {error && <p className="error" role="alert">{error}</p>}
      {lookup && found?.query === text && (
        <>
          <h3 className="club-picks__head">Other books</h3>
          {found.books.length === 0 && <p className="field-hint">No other books found.</p>}
          <ul className="club-picks" aria-label="Other books">
            {found.books.map((b, i) => {
              const book = other(b)
              return <BookRow key={`${b.isbn ?? b.title}:${i}`} book={book} cover={<CommunityCover title={book.title} authors={book.authors} url={coverLink(book.coverUrl)} />} disabled={disabled} onPick={() => onPick(book, null)} />
            })}
          </ul>
        </>
      )}
    </>
  )
}
