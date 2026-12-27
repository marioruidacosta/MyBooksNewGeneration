import type { Book, Status } from '../sync/model'

/**
 * The fields a status change sets, as the app's `withStatusDates`: Reading starts now unless it already has a start
 * (a Read book starts again: today, at 0%), Read finishes now unless it already has a finish (a start after the finish is dropped) and, newly Read, is read to the
 * end (its last page and 100%), Did not finish keeps the start and the place reached (none for a book that was Read:
 * where it stopped isn't known), and To read / To buy forget the dates and the progress. Only what differs from the book is returned, so nothing unchanged is stamped.
 */
export function statusChange(book: Book, status: Status, now: number): Record<string, unknown> {
  const before = book.status
  let dateRead: number | null = book.dateRead
  let dateStarted: number | null = book.dateStarted
  let currentPage = book.currentPage
  let progressPercent = book.progressPercent
  if (status === 'READING') {
    dateRead = null
    dateStarted = book.dateStarted ?? (before !== 'READING' ? now : null)
    if (before === 'READ') {
      dateStarted = now
      currentPage = null
      progressPercent = 0
    }
  } else if (status === 'READ') {
    dateRead = book.dateRead ?? (before !== 'READ' ? now : null)
    dateStarted = book.dateStarted !== null && (dateRead === null || book.dateStarted <= dateRead) ? book.dateStarted : null
    if (before !== 'READ') {
      if (book.pageCount !== null && book.pageCount > 0) currentPage = book.pageCount
      progressPercent = 100
    }
  } else if (status === 'DID_NOT_FINISH') {
    dateRead = null
    if (before === 'READ') {
      currentPage = null
      progressPercent = null
    }
  } else {
    dateRead = null
    dateStarted = null
    currentPage = null
    progressPercent = null
  }
  const next: Record<string, unknown> = {
    status, date_read: dateRead, date_started: dateStarted, current_page: currentPage, progress_percent: progressPercent,
  }
  const was: Record<string, unknown> = {
    status: before, date_read: book.dateRead, date_started: book.dateStarted, current_page: book.currentPage,
    progress_percent: book.progressPercent,
  }
  return Object.fromEntries(Object.entries(next).filter(([k, v]) => v !== was[k]))
}

/** The fields that finish a book on [day] (local midnight), or on a day that isn't known (null). */
export function finishedChange(book: Book, day: number | null, now: number): Record<string, unknown> {
  const change = statusChange(day === null ? book : { ...book, dateRead: day }, 'READ', now)
  if (day === null) delete change.date_read
  else change.date_read = day
  return change
}

/** The dates a status goes with (the app's `withStatusDates`); [previous] is the status the book had. */
export function statusDates(b: Book, previous: Status | null, now: number): Book {
  switch (b.status) {
    case 'READING':
      return { ...b, dateRead: null, dateStarted: b.dateStarted ?? (previous !== 'READING' ? now : null) }
    case 'READ': {
      const read = b.dateRead ?? (previous !== 'READ' ? now : null)
      return { ...b, dateRead: read, dateStarted: b.dateStarted !== null && (read === null || b.dateStarted <= read) ? b.dateStarted : null }
    }
    case 'DID_NOT_FINISH':
      return { ...b, dateRead: null, ...(previous === 'READ' ? { currentPage: null, progressPercent: null } : {}) }
    default:
      return { ...b, dateRead: null, dateStarted: null, currentPage: null, progressPercent: null }
  }
}
