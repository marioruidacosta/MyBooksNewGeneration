import type { ReactNode } from 'react'
import type { Book } from '../sync/model'
import { formatDay } from '../text/dates'
import { lentText } from './lentText'
import { progressOf } from './progress'

type Props = {
  book: Book
  /** "Read again", for a Read book. */
  onReadAgain?: () => void
  /** "Add to Up next", for a book in To read. */
  upNext?: ReactNode
  /** "Suggest to a friend", after the dates. */
  suggest?: ReactNode
  /** Where the book is, on the real shelves or as an ebook, right after suggesting it. */
  whereItIs?: ReactNode
}

/** How far along a reading book is, in words: "Page 132 of 248", or the percentage when the pages aren't known. */
function progressText(book: Book, percent: number): string {
  if (book.currentPage !== null && book.pageCount !== null && book.pageCount > 0) {
    return `Page ${String(book.currentPage)} of ${String(book.pageCount)}`
  }
  return `${String(percent)}% read`
}

/** Where a book was left: "Stopped on page 132 of 248", or "Stopped at 53%". */
function stoppedText(book: Book, percent: number): string {
  return book.currentPage !== null && book.pageCount !== null && book.pageCount > 0
    ? `Stopped on page ${String(book.currentPage)} of ${String(book.pageCount)}`
    : `Stopped at ${String(percent)}%`
}

/**
 * The summary beside the cover (under the hero on a small screen): progress, dates, suggesting it to a friend, where it
 * is at home (or its ebook) and who has the book.
 */
export function AtAGlance({ book, onReadAgain, upNext, suggest, whereItIs }: Props) {
  const reading = book.status === 'READING'
  const stopped = book.status === 'DID_NOT_FINISH'
  const progress = reading || stopped ? progressOf(book) : null
  return (
    <aside className="glance" aria-labelledby="glance-title">
      <h2 id="glance-title">At a glance</h2>
      {progress !== null && (
        <div className="glance__progress">
          <span
            className="shelf-progress"
            role="progressbar"
            aria-label={`${book.title} progress`}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={progress}
          >
            <span style={{ width: `${String(progress)}%` }} />
          </span>
          <span>{stopped ? stoppedText(book, progress) : progressText(book, progress)}</span>
        </div>
      )}
      {/* A Read book's days are in its Reading section, one line for each time it was read. */}
      {book.status !== 'READ' && (book.dateStarted !== null || book.dateRead !== null) && (
        <dl className="glance__facts">
          {book.dateStarted !== null && (
            <div>
              <dt>Started</dt>
              <dd>{formatDay(book.dateStarted)}</dd>
            </div>
          )}
          {book.dateRead !== null && (
            <div>
              <dt>Finished</dt>
              <dd>{formatDay(book.dateRead)}</dd>
            </div>
          )}
        </dl>
      )}
      {/* A look can stamp the day it was started, as a library card is (Card Catalogue); the row above says it. */}
      {book.dateStarted !== null && <span className="stamp" aria-hidden="true"><span>Started</span><br /><span>{formatDay(book.dateStarted)}</span></span>}
      {book.status === 'READ' && onReadAgain && <button type="button" className="primary glance__again" onClick={onReadAgain}>Read again</button>}
      {upNext}
      {suggest}
      {whereItIs}
      {book.lentTo !== null && <p>{lentText(book.lentTo, book.lentOn)}</p>}
    </aside>
  )
}
