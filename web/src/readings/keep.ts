import type { Book, Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { latestFirst, parseReadings, READINGS_PREFIX, sameReading, storedReadings, withReadings, type Reading } from './readings'

type Prefs = Pick<LibraryStore, 'pref' | 'setPref'>
type Library = Prefs & Pick<LibraryStore, 'book' | 'edit'>

const own = (book: Book): Reading => ({ started: book.dateStarted, finished: book.dateRead })

const without = (readings: Reading[], gone: Reading): Reading[] => {
  const at = readings.findIndex((r) => sameReading(r, gone))
  return readings.filter((_, i) => i !== at)
}

/** The readings of a book before the one it holds itself (its latest, or the one going on), latest first. */
export const readingsOf = (store: Pick<Prefs, 'pref'>, id: string): Reading[] => latestFirst(parseReadings(store.pref(READINGS_PREFIX + id)))

export function setReadings(store: Prefs, id: string, readings: Reading[]): void {
  const next = storedReadings(latestFirst(readings))
  if (next !== storedReadings(readingsOf(store, id))) store.setPref(READINGS_PREFIX + id, next)
}

/** Every book, and a Read copy of it for each earlier reading with a date: what challenges and statistics count. */
export const everyReading = (store: Pick<LibraryStore, 'books' | 'pref'>): Book[] =>
  withReadings(store.books(), (id) => readingsOf(store, id))

/** [before] is about to get [status]: no longer Read, the reading it holds goes to its earlier ones, so its dates aren't lost. */
export function keepReading(store: Prefs, before: Book, status: Status): void {
  if (before.status === 'READ' && status !== 'READ') setReadings(store, before.id, [...readingsOf(store, before.id), own(before)])
}

/** [book] is Read again, as it was (Undo, a backup): the reading it holds is not one of its earlier ones too. */
export function takeBack(store: Prefs, book: Book): void {
  if (book.status === 'READ') setReadings(store, book.id, without(readingsOf(store, book.id), own(book)))
}

/** Stops reading a book again: it is Read, as its latest reading left it. Nothing for one read for the first time. */
export function stopReadingAgain(store: Library, id: string): void {
  const book = store.book(id)
  const [latest, ...rest] = readingsOf(store, id)
  if (book?.status !== 'READING' || latest === undefined) return
  setReadings(store, id, rest)
  store.edit('books', id, {
    status: 'READ', date_started: latest.started, date_read: latest.finished,
    current_page: book.pageCount !== null && book.pageCount > 0 ? book.pageCount : book.currentPage, progress_percent: 100,
  })
}

/** Started and finished on one day, but with the later time first: finished when it was started. */
const inOrder = (r: Reading): Reading => (r.started !== null && r.finished !== null && r.started > r.finished ? { ...r, started: r.finished } : r)

/** Changes the readings of a book as one list; a Read book itself holds the latest of them, whichever that is now. */
function changeReadings(store: Library, id: string, next: (readings: Reading[]) => Reading[]): void {
  const book = store.book(id)
  if (!book) return
  const earlier = readingsOf(store, id)
  const read = book.status === 'READ'
  const all = latestFirst(next(read ? [own(book), ...earlier] : earlier).map(inOrder))
  if (!read) return setReadings(store, id, all)
  const [latest, ...rest] = all
  if (latest === undefined) return
  setReadings(store, id, rest)
  if (!sameReading(latest, own(book))) store.edit('books', id, { date_started: latest.started, date_read: latest.finished })
}

export const addReading = (store: Library, id: string, reading: Reading): void => changeReadings(store, id, (all) => [...all, reading])

/** [old], one of the book's readings, becomes [next], or goes (null). A Read book keeps at least one. */
export const changeReading = (store: Library, id: string, old: Reading, next: Reading | null): void =>
  changeReadings(store, id, (all) => (all.some((r) => sameReading(r, old)) ? [...without(all, old), ...(next === null ? [] : [next])] : all))
