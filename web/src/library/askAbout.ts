import { AWAY_MS } from '../auth/idle'
import type { Book } from '../sync/model'

/**
 * The book home asks about after a break: the one last being read. None when any book being read was touched since (on
 * another device): that was no break from reading. [updatedAt] is when a book's place or status last changed (ms).
 */
export function bookToAskAbout(books: Book[], updatedAt: (id: string) => number, now: number): Book | null {
  const reading = books.filter((b) => b.status === 'READING' && !b.deleted)
  if (reading.length === 0) return null
  const last = reading.reduce((a, b) => (updatedAt(b.id) > updatedAt(a.id) ? b : a))
  return now - updatedAt(last.id) >= AWAY_MS ? last : null
}

/** "2 December", with the year when it isn't this one. */
function dayInWords(ms: number, now: number): string {
  const year = new Date(ms).getFullYear() === new Date(now).getFullYear() ? undefined : 'numeric'
  return new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'long', year }).format(ms)
}

/** "Page 412 of 780", "Page 412" or "40%"; null before the first page. */
export function placeText(book: Book): string | null {
  if (book.currentPage !== null) return `Page ${String(book.currentPage)}${book.pageCount ? ` of ${String(book.pageCount)}` : ''}`
  return book.progressPercent ? `${String(book.progressPercent)}%` : null
}

/** Where [book] stopped, last changed at [at]: "Page 412 of 780, last updated on 2 December." */
export function whereItStopped(book: Book, at: number, now: number): string {
  const place = placeText(book)
  if (place) return `${place}, last updated on ${dayInWords(at, now)}.`
  return book.dateStarted === null ? 'No progress yet.' : `No progress yet, started on ${dayInWords(book.dateStarted, now)}.`
}
