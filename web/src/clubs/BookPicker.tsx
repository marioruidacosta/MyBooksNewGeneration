import { useMemo, useState, useSyncExternalStore } from 'react'
import { authorsText } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { coverLink } from '../community/coverLink'
import type { FeedBook } from '../community/model'
import { suggestedBook } from '../community/suggestedBook'
import { CommunityCover } from '../community/ui'
import { matchesQuery } from '../library/filters'
import type { LibraryStore } from '../sync/store'

const MAX_SHOWN = 30

function BookRow({ book, disabled, onPick }: { book: FeedBook; disabled: boolean; onPick: () => void }) {
  return (
    <li>
      <button type="button" className="club-pick" disabled={disabled} onClick={onPick}>
        <CommunityCover title={book.title} authors={book.authors} url={coverLink(book.coverUrl)} />
        <span className="club-pick__text">
          <span className="club-pick__title">{book.title}</span>
          <span className="club-pick__detail">{book.authors}</span>
        </span>
      </button>
    </li>
  )
}

/**
 * Chooses a book: my own as I type and, with a [lookup], any other when I ask for it. [onPick] gets it as the community
 * sees it (no private cover photo), with my book's id when it is mine.
 */
export function BookPicker({
  store, lookup = null, disabled = false, onPick,
}: { store: LibraryStore; lookup?: Lookup | null; disabled?: boolean; onPick: (book: FeedBook, id: string | null) => void }) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const [query, setQuery] = useState('')
  const [found, setFound] = useState<{ query: string; books: Found[] } | null>(null)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const text = query.trim()
  const mine = useMemo(
    () => books.filter((b) => matchesQuery(b, query)).sort((a, b) => a.title.localeCompare(b.title)),
    [books, query],
  )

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
        <input type="search" value={query} onChange={(e) => setQuery(e.target.value)} />
      </label>
      {mine.length === 0 && <p className="field-hint">{books.length === 0 ? 'Your library is empty.' : 'Nothing in your library.'}</p>}
      {mine.length > 0 && (
        <ul className="club-picks" aria-label="Your books">
          {mine.slice(0, MAX_SHOWN).map((b) => {
            const book = suggestedBook(b)
            return <BookRow key={b.id} book={book} disabled={disabled} onPick={() => onPick(book, b.id)} />
          })}
        </ul>
      )}
      {mine.length > MAX_SHOWN && <p className="field-hint">Type to see the others.</p>}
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
              return <BookRow key={`${b.isbn ?? b.title}:${i}`} book={book} disabled={disabled} onPick={() => onPick(book, null)} />
            })}
          </ul>
        </>
      )}
    </>
  )
}
