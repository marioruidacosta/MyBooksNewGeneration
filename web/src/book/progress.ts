import type { Book } from '../sync/model'

/** What the person typed to say how far along they are: a page, or a percentage when the page count isn't known. */
export type ProgressInput = { page: number } | { percent: number }

/**
 * Reads typed progress as the app's `parseProgress`: whole numbers only, a page or a percentage from 0 up (past 100%
 * is 100%: the book is finished). Null when it isn't one of those.
 */
export function parseProgress(text: string, byPages: boolean): number | null {
  const t = text.trim()
  if (!/^\d+$/.test(t)) return null
  const n = Number(t)
  return byPages ? n : Math.min(100, n)
}

/**
 * The fields quick progress sets, as the app's `setProgressPages` / `setProgressPercent`: a page also sets the
 * percentage that follows from the page count (rounded down, at most 100; none when the count is unknown), and a
 * percentage forgets the page. The status is never changed here, as in the app: at 100 it asks "Finished?" ([atTheEnd]).
 */
export function progressChange(book: Pick<Book, 'pageCount'>, input: ProgressInput): Record<string, unknown> {
  if ('page' in input) {
    const count = book.pageCount !== null && book.pageCount > 0 ? book.pageCount : null
    return {
      current_page: input.page,
      progress_percent: count === null ? null : Math.min(100, Math.floor((input.page * 100) / count)),
    }
  }
  return { current_page: null, progress_percent: Math.min(100, input.percent) }
}

/** Whether a progress [change] takes a book that isn't Read yet to its end, so the app asks "Finished?". */
export const atTheEnd = (book: Pick<Book, 'status'>, change: Record<string, unknown>): boolean =>
  book.status !== 'READ' && change.progress_percent === 100

/** How far into [book] the reader is, 0–100, or null when nothing says. */
export function progressOf(book: Book): number | null {
  if (book.progressPercent !== null) return Math.max(0, Math.min(100, book.progressPercent))
  if (book.currentPage !== null && book.pageCount !== null && book.pageCount > 0) {
    return Math.max(0, Math.min(100, Math.round((book.currentPage / book.pageCount) * 100)))
  }
  return null
}
