import { STATUS_LABELS } from '../library/filters'
import type { Book } from '../sync/model'
import { gapsText, seriesBooks, seriesGaps } from './series'

/** What Enter manually starts with, for a series' missing book; no number when several are missing. */
export type SeriesStart = { series: string; seriesNumber?: string; authors: string }

/**
 * The series in order, as far as the library has it, as in the app; this book in bold, the others open on a click. Under
 * them the numbers missing in between, with a way to add them.
 */
export function SeriesSection({ book, books, onOpenBook, onAdd }: {
  book: Book; books: Book[]; onOpenBook?: (id: string) => void; onAdd?: (start: SeriesStart) => void
}) {
  const { series } = book
  if (series === null) return null
  const all = seriesBooks(books, series)
  const gaps = seriesGaps(all.map((b) => b.seriesNumber))
  return (
    <section className="book-section series" aria-label="Series">
      <h2>Series</h2>
      <p>{book.seriesNumber !== null ? `Book ${book.seriesNumber} of ${series}` : series}</p>
      {all.length > 1 && (
        <ul className="series__books">
          {all.map((b) => {
            const row = (
              <>
                <span className="series__number">{b.seriesNumber !== null ? `#${b.seriesNumber}` : '–'}</span>
                <span className="series__title">{b.title}</span>
                <span className="series__status">{STATUS_LABELS[b.status]}</span>
              </>
            )
            return (
              <li key={b.id}>
                {b.id === book.id || !onOpenBook
                  ? <span className="series__row" aria-current={b.id === book.id ? 'true' : undefined}>{row}</span>
                  : <button type="button" className="series__row" onClick={() => onOpenBook(b.id)}>{row}</button>}
              </li>
            )
          })}
        </ul>
      )}
      {gaps.length > 0 && (
        <div className="series__missing">
          <p>Missing: {gapsText(gaps)}</p>
          {onAdd && (
            <button
              type="button"
              onClick={() => onAdd({ series, authors: book.authors, ...(gaps.length === 1 ? { seriesNumber: String(gaps[0]) } : {}) })}
            >
              {gaps.length === 1 ? 'Add it' : 'Add one'}
            </button>
          )}
        </div>
      )}
    </section>
  )
}
