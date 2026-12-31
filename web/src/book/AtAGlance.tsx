import type { ReactNode } from 'react'
import type { Book } from '../sync/model'
import { bookDetails } from './bookDetails'
import { lentText } from './lentText'

type Props = {
  book: Book
  /** "Read again", for a Read book. */
  onReadAgain?: () => void
  /** "Add to Up next", for a book in To read. */
  upNext?: ReactNode
  /** "Suggest to a friend". */
  suggest?: ReactNode
  /** Where the book is, on the real shelves or as an ebook, right after suggesting it. */
  whereItIs?: ReactNode
  /** Its publisher, pages and so on, where no cover slider shows them. */
  details?: boolean
}

/**
 * The summary beside the cover (under the hero on a small screen): what to do with the book, where it is at home (or its
 * ebook), who has it and its details. How far it was read, and when, is in the Reading section.
 */
export function AtAGlance({ book, onReadAgain, upNext, suggest, whereItIs, details = false }: Props) {
  const rows = details ? bookDetails(book) : []
  return (
    <aside className="glance" aria-labelledby="glance-title">
      <h2 id="glance-title">At a glance</h2>
      {book.status === 'READ' && onReadAgain && <button type="button" className="primary glance__again" onClick={onReadAgain}>Read again</button>}
      {upNext}
      {suggest}
      {whereItIs}
      {book.lentTo !== null && <p>{lentText(book.lentTo, book.lentOn)}</p>}
      {rows.length > 0 && (
        <>
          <h3>Details</h3>
          <dl className="glance__facts">
            {rows.map(([label, value]) => (
              <div key={label}>
                <dt>{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        </>
      )}
    </aside>
  )
}
