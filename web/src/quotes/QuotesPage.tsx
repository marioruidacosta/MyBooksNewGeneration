import { useContext, useMemo, useState, useSyncExternalStore, type CSSProperties } from 'react'
import { coverColorCss } from '../covers/coverColor'
import { CoverContext } from '../covers/storage'
import type { LibraryStore } from '../sync/store'
import { matchQuotes, quoteItems, type QuoteItem } from './allQuotes'
import { quotePicture } from './drawPicture'
import { QuotePreview, type MakePicture } from './QuotePreview'
import { sendPicture, type Sent } from './sendPicture'

type Props = {
  store: LibraryStore
  /** Opens a book of the library. */
  onOpen: (id: string) => void
  /** Makes a quote's picture; the real one unless a test brings its own. */
  makePicture?: MakePicture
  send?: (file: File) => Promise<Sent>
}

/** How many quotes show at first, and how many each "Show more" adds. */
const PAGE_SIZE = 60

const n = (count: number) => count.toLocaleString('en')

/** Every quote of the library, newest first, each on its book's cloth: to reread, search, and share as a picture. */
export function QuotesPage({ store, onOpen, makePicture = quotePicture, send = sendPicture }: Props) {
  const quotes = useSyncExternalStore(store.subscribe, () => store.allQuotes())
  // Any change of the library (a book's title too) makes a new array of quotes.
  const items = useMemo(() => quoteItems(store, quotes), [store, quotes])
  const source = useContext(CoverContext)
  const [query, setQuery] = useState('')
  const [limit, setLimit] = useState(PAGE_SIZE)
  const [sharing, setSharing] = useState<QuoteItem | null>(null)
  const found = useMemo(() => matchQuotes(items, query), [items, query])
  const searching = query.trim() !== ''

  return (
    <main className="quotes-page">
      <h1>{items.length > 0 ? `Quotes · ${n(items.length)}` : 'Quotes'}</h1>
      {items.length === 0 ? (
        <p className="hint">No quotes yet. Add one from a book&apos;s page, or highlight a passage while reading.</p>
      ) : (
        <>
          <div className="toolbar">
            <input
              type="search"
              aria-label="Search words, book or author"
              placeholder="Search words, book or author"
              value={query}
              onChange={(e) => {
                setQuery(e.target.value)
                setLimit(PAGE_SIZE)
              }}
            />
          </div>
          <p className="hint quotes-status" role="status">
            {searching ? (found.length > 0 ? `${n(found.length)} of ${n(items.length)}` : 'No quotes match.') : ''}
          </p>
          <ul className="quote-cards">
            {found.slice(0, limit).map(({ quote, book }, i) => {
              const title = `quote-title-${String(i)}`
              const credit = [book.authors, quote.page === null ? '' : `p. ${String(quote.page)}`].filter(Boolean).join(' · ')
              return (
                <li key={quote.id} className="quote-card" style={{ '--cloth': coverColorCss(book.title) } as CSSProperties}>
                  <blockquote>{quote.text}</blockquote>
                  <div className="quote-card__credit">
                    <button type="button" id={title} className="quote-card__title" onClick={() => onOpen(book.id)}>
                      {book.title}
                    </button>
                    {credit !== '' && <span>{credit}</span>}
                    <button type="button" className="quote-card__share" aria-describedby={title} onClick={() => setSharing({ quote, book })}>
                      Share
                    </button>
                  </div>
                </li>
              )
            })}
          </ul>
          {found.length > limit && (
            <button type="button" onClick={() => setLimit((l) => l + PAGE_SIZE)}>
              Show more
            </button>
          )}
        </>
      )}
      {sharing && (
        <QuotePreview
          key={sharing.quote.id}
          item={sharing}
          source={source}
          stamp={store.bookTimes(sharing.book.id).cover_url ?? 0}
          makePicture={makePicture}
          send={send}
          onClose={() => setSharing(null)}
        />
      )}
    </main>
  )
}
